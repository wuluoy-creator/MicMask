#!/usr/bin/env python3
"""Export the RVC WebUI HuBERT checkpoint as the Android dual-output ONNX asset."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import urllib.request

import onnx
import torch
from onnx import TensorProto, helper, numpy_helper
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


def convert_fp16(reference):
    # Store the weights in FP16 and let ORT fold these Casts once at load.
    # FP32 compute avoids per-frame casts and drift in the feature extractor.
    model = onnx.load(reference)
    weights = []
    casts = []
    for initializer in model.graph.initializer:
        if initializer.data_type != TensorProto.FLOAT:
            weights.append(initializer)
            continue
        name = initializer.name + "_stored_fp16"
        weights.append(numpy_helper.from_array(numpy_helper.to_array(initializer).astype("float16"), name))
        casts.append(helper.make_node("Cast", [name], [initializer.name], to=TensorProto.FLOAT))
    del model.graph.initializer[:]
    model.graph.initializer.extend(weights)
    nodes = casts + list(model.graph.node)
    del model.graph.node[:]
    model.graph.node.extend(nodes)
    return model


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("model_assets/hubert_fp16.onnx"))
    parser.add_argument("--work", type=Path, default=Path("build/hubert-export"))
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    config = HubertConfig.from_dict(json.loads(fetch_verified(args.work, "config.json", CONFIG).read_text()))
    config._attn_implementation = "eager"
    checkpoint = fetch_verified(args.work, "pytorch_model.bin", CHECKPOINT)
    torch.set_num_threads(2)
    model = RvcHubert(config).eval()
    model.load_state_dict(torch.load(checkpoint, map_location="cpu", weights_only=True))
    reference = args.work / "hubert_fp32.onnx"
    with torch.inference_mode():
        torch.onnx.export(model, (torch.zeros(1, 16320),), reference, dynamo=False, opset_version=17,
                          input_names=["source"], output_names=["feat", "feat9"],
                          dynamic_axes={"source": {1: "T"}, "feat": {1: "frames"}, "feat9": {1: "frames"}})
    del model
    model16 = convert_fp16(reference)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    temporary = args.output.with_suffix(".part")
    try:
        onnx.save(model16, temporary)
        onnx.checker.check_model(temporary, full_check=True)
        temporary.replace(args.output)
    finally:
        temporary.unlink(missing_ok=True)
    print(f"{args.output} ({args.output.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()