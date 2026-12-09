#!/usr/bin/env python3
"""Export the RVC WebUI HuBERT checkpoint as the Android dual-output ONNX asset."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import urllib.request
import wave

import numpy as np
import onnx
import onnxruntime as ort
import torch
from transformers import HubertConfig, HubertModel

REVISION = "1be9d36ece685661920e1a7cb36eb0437c1e5581"
SOURCE = f"https://huggingface.co/lj1995/VoiceConversionWebUI/resolve/{REVISION}/hubert_base/"
CHECKPOINT = "cc8c20f4b90a520757260197a3ff2505705a7adbd20ad9eeaa4e1a9b38442ef5"
CONFIG = "0346950779dfb7f9316fa74ed846e2b8a22a08eedfdc5387b73f327cb1a4a7cf"


def fetch_verified(directory, name, expected):
    path = directory / name

    def sha256(file):
        with file.open("rb") as stream:
            return hashlib.file_digest(stream, "sha256").hexdigest()

    if not path.is_file() or sha256(path) != expected:
        partial = path.with_suffix(".part")
        try:
            with urllib.request.urlopen(SOURCE + name, timeout=60) as response, partial.open("wb") as out:
                shutil.copyfileobj(response, out)
            if sha256(partial) != expected:
                raise ValueError(f"SHA-256 mismatch for {name}")
            partial.replace(path)
        finally:
            partial.unlink(missing_ok=True)
    return path


class RvcHubert(HubertModel):
    def __init__(self, config):
        super().__init__(config)
        self.final_proj = torch.nn.Linear(config.hidden_size, config.classifier_proj_size)

    def forward(self, source):
        out = super().forward(source, output_hidden_states=True, return_dict=True)
        return out.last_hidden_state, self.final_proj(out.hidden_states[9])


def verify_export(model, candidate):
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    session = ort.InferenceSession(str(candidate), options, providers=["CPUExecutionProvider"])
    outputs = {"feat": 768, "feat9": 256}
    speech_path = Path(__file__).resolve().parents[1] / "core/src/main/resources/micmask/bench-speech.wav"
    with wave.open(str(speech_path), "rb") as speech:
        if (speech.getnchannels(), speech.getsampwidth(), speech.getframerate()) != (1, 2, 48000):
            raise ValueError("Expected mono 48 kHz PCM16 benchmark speech")
        samples = np.frombuffer(speech.readframes(speech.getnframes()), dtype="<i2")
    waveform = samples.reshape(-1, 3).mean(axis=1).astype(np.float32) / 32768
    for length in (8000, 16320, 32000):
        start = (waveform.size - length) // 2
        source = waveform[None, start:start + length].copy()
        with torch.inference_mode():
            expected = model(torch.from_numpy(source))
        actual = session.run(list(outputs), {"source": source})
        for (name, width), ref, out in zip(outputs.items(), expected, actual):
            shape = (1, (length - 400) // 320 + 1, width)
            if out.shape != shape or out.dtype != np.float32 or not np.isfinite(out).all():
                raise ValueError(f"Invalid {name} output for {length} samples, expected FP32 {shape}")
            ref = ref.numpy()
            relative_error = np.linalg.norm(out - ref) / max(np.linalg.norm(ref), 1e-6)
            if not np.isfinite(relative_error) or relative_error > 0.001:
                raise ValueError(f"{name} drift for {length} samples: {relative_error:.3%}, limit 0.1%")
            print(f"{name} @ {length} samples: relative L2 error {relative_error:.3%}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("model_assets/hubert_fp32.onnx"))
    parser.add_argument("--work", type=Path, default=Path("build/hubert-export"))
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    config = HubertConfig.from_dict(json.loads(fetch_verified(args.work, "config.json", CONFIG).read_text()))
    config._attn_implementation = "eager"
    checkpoint = fetch_verified(args.work, "pytorch_model.bin", CHECKPOINT)
    torch.set_num_threads(2)
    model = RvcHubert(config).eval()
    model.load_state_dict(torch.load(checkpoint, map_location="cpu", weights_only=True))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    temporary = args.output.with_suffix(".part")
    try:
        with torch.inference_mode():
            torch.onnx.export(model, (torch.zeros(1, 16320),), temporary, dynamo=False, opset_version=17,
                              input_names=["source"], output_names=["feat", "feat9"],
                              dynamic_axes={"source": {1: "T"}, "feat": {1: "frames"}, "feat9": {1: "frames"}})
        onnx.checker.check_model(temporary, full_check=True)
        verify_export(model, temporary)
        temporary.replace(args.output)
    finally:
        temporary.unlink(missing_ok=True)
    print(f"{args.output} ({args.output.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()