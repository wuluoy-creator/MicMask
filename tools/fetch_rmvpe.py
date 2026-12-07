#!/usr/bin/env python3
"""Fetch the INT8 RMVPE used by MicMask's model repository for APK builds."""
from pathlib import Path
import hashlib
import shutil
import urllib.request


ROOT = "https://cnb.build/taocrypt/MicMask/-/lfs/"
PARTS = (
    "8b65c8b06f536213eccd58108ae64ef19953b7ffb86ef0705f585fa0ac9f6424",
    "a3317e919cd36b3b7a392054e32ed900bf38aded6a5c43f307160c88f02e6305",
    "23688b6a15eed0528383d73fb75c468fc62a4f2276fb73a99c0abc14de84bb94",
    "4e69873a04075487b9eda721e23e94468eea67c150eb574d46b6a5a7840d2d4a",
    "935dc312abf98d76977d7c3293354cf4839b57fb132bd45c0a531224a4ab40d1",
    "fe43342d7bc9eadd05d3470f897079a31f8ffbe5d1178467a28d60fa6ea15ef7",
)
SHA256 = "ef3d4ffedb4da891b5535c055211d39918fd45839159191e7588c847bbb84129"


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def main():
    target = Path(__file__).resolve().parent.parent / "model_assets/rmvpe_q8.onnx"
    if target.is_file() and sha256(target) == SHA256:
        print(f"Using verified {target.name}")
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    partial = target.with_suffix(".onnx.part")
    try:
        with partial.open("wb") as out:
            for index, part in enumerate(PARTS):
                url = f"{ROOT}{part}?name=base__rmvpe_q8.onnx.p{index:02d}"
                with urllib.request.urlopen(url, timeout=60) as response:
                    shutil.copyfileobj(response, out, 1 << 20)
        if sha256(partial) != SHA256:
            raise ValueError("RMVPE SHA-256 mismatch")
        partial.replace(target)
        print(f"{target.name} ({target.stat().st_size:,} bytes)")
    finally:
        partial.unlink(missing_ok=True)


if __name__ == "__main__":
    main()
