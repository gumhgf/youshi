# 有事 · 第三方代码与许可说明

本工程主体（qingdan-nexio / nexioui / softglass）沿用原项目的 AGPL-3.0（见各源码目录许可声明）。

自 v0.6.3 起，`androidApp/src/main/java/com/haooz/chedule/shower/` 下的趣智校园（洗澡）协议与蓝牙水控实现，移植自以下 MIT 许可项目，感谢原作者：

## 有梧 / youwu

- 仓库：https://github.com/f3ngka0/youwu
- 用途：趣智校园登录、短信签名、设备解析、余额与用水状态查询、云端开关水、蓝牙水控帧与结算协议的**逐字移植**（本工程只改包名与少量本机存储/UI 适配）。

```
MIT License

Copyright (c) 2026 Youwu contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## LinYu

- 仓库：https://github.com/yehu-imei/linyu
- 用途：趣智校园蓝牙水控协议（`BleFrame` / `BleSignBuilder` / `KlcxkjSigner` / `KlcxkjCrypto` / `BleController` 的 GATT 控制与 AES 写回）。youwu 的这些文件即改编自该项目，本工程经 youwu 二次移植。

```
MIT License

Copyright (c) 2026 LinYu Contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 其它

- AndroidX / Jetpack Compose / OkHttp / Okio / SQLDelight 等：Apache-2.0，随依赖分发。
- 本工程未引入 youwu 的 `school_sdk` 第三方 wheel（其许可与用途与本工程无关）。