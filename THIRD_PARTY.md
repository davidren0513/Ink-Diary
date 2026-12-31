# 第三方资源与署名

以下路径均相对于 `app/src/main/assets/`。各项许可仅覆盖相应资源。

* [Long Cang](https://github.com/google/fonts/tree/main/ofl/longcang) 手写字体，Copyright 2018 The Long Cang Project Authors。保留原字体及 [SIL Open Font License 1.1](app/src/main/assets/fonts/OFL.txt)。
* [Hanzi Writer Data 2.0.1](https://github.com/chanind/hanzi-writer-data) 源自 Make Me a Hanzi 与文鼎字型，Copyright (C) 1999 Arphic Technology Co., Ltd.。9,574 个 JSON 文件的内容未改动，文件名改为小写 Unicode 十六进制。保留 [打包说明](app/src/main/assets/hanzi/NOTICE.txt)、[上游说明](app/src/main/assets/hanzi/README.md)、[文鼎公众授权书](app/src/main/assets/hanzi/ARPHICPL.TXT) 和 [上游英文原件](app/src/main/assets/hanzi/en/ARPHICPL.TXT)。
* [PaddlePaddle PP-OCRv5_server_rec_onnx](https://huggingface.co/PaddlePaddle/PP-OCRv5_server_rec_onnx) 采用 [Apache License 2.0](app/src/main/assets/recognition/LICENSE-PaddleOCR.txt)。权重仅重命名为 ppocr-v5.onnx。characters.json 将该版本 inference.yml 的字符表转换为 JSON，在首尾添加 CTC 空白标记与空格。见 [来源、版本与摘要](app/src/main/assets/recognition/MODEL.txt)。
* ONNX Runtime 由 Microsoft Corporation 发布，保留 [MIT 许可](app/src/main/assets/recognition/LICENSE-ONNXRuntime.txt)。运行库、AndroidX、ML Kit 及测试依赖按 Gradle 声明单独获取，各自适用上游条款。此仓库不分发 Google 手写模型缓存或 SDK 二进制包。
