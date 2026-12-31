# Ink Diary · 墨契

用手指或触控笔在单页纸面上写字。停笔后，墨迹散开，书中精灵逐笔写出回答。双指左滑开新页，右滑查阅往页。默认在右下角画三角形进入设置，螺旋查看历史，五角星重读指引。

## 本地开发

这是独立的 Android 源码示例，应用 ID 为 `com.inkbound.diary.community`。使用 JDK 17、Gradle 8.11.1、Android SDK 35 和 Android Gradle Plugin 8.9.1。最低 Android 7.0。请使用本机 Gradle 或在 Android Studio 中指定本机 Gradle 目录。本仓库不带 Wrapper 二进制文件。

```sh
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

Gradle 首次解析依赖需要网络。项目使用 Canvas 绘制，内置 Paddle 中文识别。轨迹识别通过 ML Kit 在设备上首次联网准备。可以在设置里选择只用内置识别。无音频文件时静音，封面和纸面由代码绘制。

## 对话及数据

源码没有预设聊天服务。请在设备上通过设置导入自己的 JSON，必填字段为 `baseUrl`（HTTPS 基础地址）和 `apiKey`。可另提供 `model`，留空时读取服务的模型列表。不要将配置文件放入仓库。接口需支持兼容的聊天补全协议。每个北京时间自然日有 100 次本机成功回复额度。

手写识别在本机完成。文字历史保存在本机 SQLite，连接密钥通过 Android Keystore 加密保存。联网对话会将本页文字、可选的相识资料及系统提示发送给自行配置的服务。建议使用虚构昵称，资料可以跳过。换页后不传上一页消息。

## 阅读源码

从 MainActivity 的交互协调和 DiaryView 的触摸、显字、分页开始。识别入口为 AutoHandwriting，储存与对话分别见 DiaryStore 和 LinkClient。测试使用合成样例。此副本不含原发行版的授权、签名、媒体和私人连接配置。

## 署名与许可

Copyright (c) 2026 David Ren ([davidren0513](https://github.com/davidren0513))。

作者有权独立授权的原创代码及文档适用 [MIT + NO CLAUDE 1.0](LICENSE)（`LicenseRef-MITNC-1.0`）。许可文本取自 [The Shop 的 1.0 版本](https://github.com/the-shop/mitnc/blob/c60939f0d38bcd3368c16680de33d2cf96adb87a/LICENSE)。第三方代码、字体、字形数据、模型、字典及其上游文档均按各自条款提供，详见 [第三方声明](THIRD_PARTY.md)。
