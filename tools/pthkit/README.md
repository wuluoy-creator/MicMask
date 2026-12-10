# pthkit：手机导入 .pth 的模板包

从仓库根目录运行生成流程。准备 RVC 源码 `rvc/` 和人声校准数据 `tools/calib.npz`，并安装 torch、onnx、onnxruntime、numpy。

```sh
python tools/pthkit/gen_all.py kit
python tools/pthkit/pack.py kit
(cd kit && zip -9 ../app/src/main/assets/pthkit.zip *.onnx *.plan cal.bin)
```

`gen_all.py` 导出 12 种结构的 FP32 / QDQ 模板和配方，合并重复的常量及形状计算节点。`pack.py` 写出文本配方和 8 段校准特征。已有模板包也可以直接精简：

```sh
python tools/pthkit/optimize.py app/src/main/assets/pthkit.zip
```

手机端实现见 `core/src/main/kotlin/micmask/core/PthImport.kt` 和 `app/src/main/kotlin/com/taocrypt/micmask/PthConvert.kt`。两档配方相同时复用 FP32 权重，各自校准激活量化参数，成品通过 ORT 试跑（输出长度、有限数检查）后安装。

PC 验证命令为 `cli` 模块的 `micmask.cli.PthTestKt <pth> <kit目录> <v2_40k_L35> <out.onnx>`，`phone_sim.py` 提供同一量化算法的 Python 参考实现。
