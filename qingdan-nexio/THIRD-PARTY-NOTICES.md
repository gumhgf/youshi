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

## 码上取 / mashangqu

- 仓库：https://github.com/njpemo/mashangqu
- 用途：快递模块的四平台适配器（顺丰 / 淘宝菜鸟 / 京东 / 拼多多）按协议实现**照搬移植**，
  含登录链路、签名、身份码与包裹查询；`androidApp/.../express/platform/` 下文件即其改编本。
  移植改动：包名、去掉 DI 注解、去掉如意邻里（RYLL）枚举与实现。
- 许可实际情况（**两处口径矛盾，如实记录**）：
  - `LICENSE` 为 **MIT**（允许 use/copy/modify/merge/publish/distribute/sublicense/sell，只要求保留版权与许可声明）；
  - `README.md` 的「许可与免责声明」写「欢迎个人学习、下载、修改与自用；**禁止商用**」。
  - 本项目按**用户明确授权**（2026-12）移植，并保留以下 MIT 声明；若将来商用需另行评估该条款。
- 另：拼多多 anti-content 资产（`assets/pdd/module_fbeZ.js`、`module_8oxB.js`）是其逆向产物，
  不在 MIT 授权范围内，风险与来源见 `androidApp/src/main/assets/pdd/README.md`。

```
MIT License

Copyright (c) 2026 njpemo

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