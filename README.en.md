# MicMask

**Truly native real-time AI voice changer for Android**

[中文](README.md) | English

![MicMask](site/og.png)

[![Release](https://img.shields.io/github/v/release/Taocrypt/MicMask?label=release)](https://github.com/Taocrypt/MicMask/releases/latest)
[![License](https://img.shields.io/github/license/Taocrypt/MicMask)](LICENSE)
[![Stars](https://img.shields.io/github/stars/Taocrypt/MicMask?style=flat)](https://github.com/Taocrypt/MicMask/stargazers)

MicMask converts your voice into another voice in real time, right on your phone, and feeds it straight into the microphone of QQ, WeChat, games and other apps. What the other side hears is the converted voice.

> This is the English version of the README. The Chinese [README.md](README.md) is the primary version; if the two differ, the Chinese one is authoritative. The [user manual](docs/manual.md) is in Chinese (the app's built-in guide follows the app language where a translation is available).

## Why MicMask

- **No root required**: injects into the microphone as the shell user via [Shizuku](https://shizuku.rikka.app/), so ordinary phones work.
- **No virtual machine, no app cloning**: the target app is installed and opened normally — no need to run it inside a VM or a dual-app container.
- **Real on-device AI inference**: RVC voice conversion running on the phone CPU with ONNX Runtime; your recordings never leave the device.
- **Low latency**: about 300 ms end to end (measured on Snapdragon 8 Gen 3, Standard tier).
- **Free and open source**: GPL-3.0, no subscription, no in-app purchases.

## Features

- **AI real-time voice changing**: Standard 0.3 s / Power-saving 0.5 s tiers, automatic tier selection by benchmark and automatic fallback when the phone can't keep up; adjustable pitch shift, output gain, index rate, silence gate, thread counts, pinning inference to big cores, and more; switch voices while running
- **Inference acceleration (from the 2.1 beta)**: vocoder on ORT / NEON fp16 / Snapdragon NPU, optional NPU for built-in FP16-weight and legacy INT8 HuBERT; the NPU runtime is downloaded from the official Maven repository with your consent on first use and is not bundled in the APK
- **One-tap benchmark**: measures your phone and automatically picks the fastest vocoder, HuBERT backend and feature / synthesis thread counts
- **Voice fine-tuning (experimental)**: loudness follow (volume follows your own voice), formant shift (thicker / thinner without changing pitch), phase lock (reduces faint clicks at block boundaries)
- **Import voices**: one-tap download from community model repositories; import RVC `.pth` + `.index` directly on the phone (converted and quantized on device); compatible with ONNX exported by w-okada
- **Scope**: automatically detects any app that is recording, or targets the apps you choose
- **File voice changing**: high-quality conversion of whole audio files, long audio split automatically, preview, export and share the result
- **Floating window**: start or stop AI voice changing, choose a voice and check performance from inside a game or chat
- **Normal Mode**: without Shizuku, falls back to record-and-play voice changing through the speaker
- **In-app updates**: update from GitHub Releases, with automatic download mirrors in mainland China
- **User guide**: in the app under "Settings → User guide", fetched online so it is always current

## Download

Get `MicMask-<version>-android-arm64-v8a.apk` from [GitHub Releases](https://github.com/Taocrypt/MicMask/releases/latest). If MicMask is already installed, upgrade in the app via "Settings → About MicMask → Check for updates".

## Quick start

1. **Install MicMask**, read and accept the usage notice on first launch, and allow the microphone permission.
2. **Install and start Shizuku** (on Android 11+ it can be started with Wireless debugging — no computer or root needed), then in MicMask choose "Settings → Run mode → Shizuku Mode" and grant access.
3. **Get a voice**: add a repository you trust under "Live → Model repository → Manage repositories" and download a voice, or tap "Import model" under "Live → Local voices" to import a `.pth` + `.index`.
4. **Start**: select a voice, then open Live, pick a pitch preset (such as "Male→Female") or set the semitone shift manually, and tap "Start".
5. **Open QQ / WeChat / your game** and talk as usual. Wear headphones and turn on "Live Monitor" to hear your converted voice.

Detailed steps, parameter explanations and troubleshooting are in the **[user manual](docs/manual.md)** (Chinese).

## Requirements

| Item | Requirement |
| --- | --- |
| Android | 8.0 or later; Shizuku injection mode needs Android 10 or later |
| Architecture | arm64-v8a only |
| Processor | Tested on Snapdragon 8 Gen 3; on mid-range chips use the 0.5 s power-saving tier; NPU acceleration is available on Snapdragon |
| Other | Real-time injection needs Shizuku; headphones are recommended |

## Known limitations

- The ~300 ms end-to-end figure was measured on Snapdragon 8 Gen 3 in the Standard tier; other phones may have higher latency, and the app drops to the power-saving tier automatically when performance is insufficient.
- Quantized models lose some quality compared with the desktop versions.
- Using the speaker may cause howling; please wear headphones.
- On some phones the system audio policy does not allow injection, so real-time voice changing is unavailable (use Normal Mode record-and-play instead).
- Normal Mode plays through the speaker, so the other side may also hear your original voice.
- Shizuku started via Wireless debugging must be started again after the phone reboots.

More in the manual's [FAQ and troubleshooting](docs/manual.md#常见问题与排查) section.

## Models

MicMask **does not ship any voice models**. Enter a repository address under "Live → Model repository → Manage repositories" (a models.json link, or a GitHub or CNB repository), or import a local model under Live → Local voices. Only use your own voice or models you are authorized to use.

The standard APK includes a roughly 360 MiB RVC HuBERT for v1 and v2 voices and a 94 MiB INT8 RMVPE for pitch extraction. HuBERT stores its weights and runs CPU inference in FP32. First launch extracts the base models. Live injection keeps another copy of the selected models in its working directory.

Under **Live → Inference backend**, import a custom ONNX for HuBERT or RMVPE, or switch each back to the bundled model. An installed legacy INT8 HuBERT can also be selected. Live, record-and-play, and file voice changing use the selected models the next time they load.

## NPU and inference acceleration

From the 2.1 beta, AI real-time voice changing can offload part of the inference to the Snapdragon NPU (QNN HTP):

- **Vocoder**: Auto / ORT / NEON fp16 / NPU. Auto measures the options and takes the fastest; NEON fp16 needs ARMv8.2 half-precision instructions.
- **HuBERT on NPU** is available for the built-in FP16-weight model and legacy INT8. The model compiles on the device on first use. The NPU is used once it passes output validation and beats the CPU benchmark.
- **NPU components**: the Qualcomm QNN runtime is released under Qualcomm's own license, is not part of MicMask's open-source code and is not distributed in the APK or repository; on first enable, with your consent, the official packages are downloaded from Maven Central or its mirror in mainland China and verified one by one.
- Supported Snapdragon platforms are matched to their HTP version (V68–V81) by SoC. MediaTek and other non-Snapdragon chips use the CPU only: on the Dimensity 9300 family both NNAPI and WebGPU measured slower than the CPU, so they are not used.
- On errors or failed verification the app falls back to the CPU path automatically, so audio keeps playing.

Per-device measurements, logs and conversion scripts are in [qnntest/results](qnntest/results/README.md). The headline latency is still "about 300 ms on Snapdragon 8 Gen 3, Standard tier"; for other phones, trust your own benchmark.

## Building from source

Use Python 3.12 to export HuBERT and fetch the verified RMVPE file before building the APK.

```sh
python -m pip install torch==2.7.1 --index-url https://download.pytorch.org/whl/cpu
python -m pip install transformers==4.49.0 onnx==1.20.1 onnxruntime==1.24.4
python tools/export_hubert.py
python tools/fetch_rmvpe.py
./gradlew :app:assembleDebug
```

The scripts prepare `model_assets/hubert_fp32.onnx` and `model_assets/rmvpe_q8.onnx`. GitHub Actions runs the same scripts. `-PbundleModels=true` also packages models from `model_assets/models/`.

Requires JDK 17 and the Android SDK (compileSdk 37). Release signing is passed in with `-PsigningProps=signing.properties` (storeFile / storePassword / keyAlias / keyPassword); never commit signing files.

Pushing a `v<version>` tag makes GitHub Actions build and publish a Release, with notes taken from [CHANGELOG.md](CHANGELOG.md). The in-app user guide is generated from `docs/manual.md` at build time, so that is the only file to maintain.

## Support and community

- **Sponsor**: MicMask is completely free and open source. If you like it, you can support it on [Afdian](https://afdian.com/a/taocrypt); sponsors appear on the in-app sponsor wall, and the app shows no promotions during the sponsorship period.
- **QQ group**: 780988679
- **Feedback**: [GitHub Issues](https://github.com/Taocrypt/MicMask/issues), or in the app under "About MicMask → Community & feedback → Report a problem" (logs can be attached)

## Acknowledgements

- [atri-vc](https://github.com/spider996/atri-vc): where this project started — a real-time RVC implementation for Android
- [mobile-rvc](https://github.com/nasuiyile/mobile-rvc): reference for real-time voice changing on phones; the native NEON fp16 vocoder kernel is ported from this project, and the loudness follow, formant shift and phase lock parameters also follow its implementation (MIT, see NOTICE.md)
- [RVC-Android](https://github.com/ouor/RVC-Android): reference for RVC inference on Android
- [RVC WebUI](https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI): Retrieval-based Voice Conversion
- [FCPE](https://github.com/CNChTu/FCPE): optional fast pitch extraction model (MIT), converted to ONNX and quantized by MicMask, downloaded on demand
- [ONNX Runtime](https://github.com/microsoft/onnxruntime): on-device inference engine
- [Shizuku](https://github.com/RikkaApps/Shizuku): shell permissions without root
- [Miuix](https://github.com/compose-miuix-ui/miuix): UI component library

Upstream and third-party notices are in [NOTICE.md](NOTICE.md).

## Disclaimer

- This project is for learning and entertainment only. Using it to impersonate others, defraud, harass, or for any illegal purpose is prohibited; users bear full responsibility.
- Obtain the rights holder's permission before using someone else's voice model; using the voice of a real person or character may affect other people's rights. Label synthetic content where the law requires it.
- The above is a usage reminder, not legal advice.

## License

[GPL-3.0](LICENSE). Upstream and third-party notices are in [NOTICE.md](NOTICE.md).

Announcements, recommendation slots, feedback and optional anonymous statistics use the Beacon SDK (MIT, see [beacon/LICENSE](beacon/LICENSE)); it is turned off automatically in source or local builds where no backend address is injected.
