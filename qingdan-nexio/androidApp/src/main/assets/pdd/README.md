# 拼多多 anti-content 资产（来源与风险说明）

这两个文件不是本项目原创，是**逆向产物**，来源与授权情况必须看清楚：

| 文件 | 来源 | 性质 |
|---|---|---|
| `module_fbeZ.js` | `njpemo/mashangqu`（MIT）移植 | 拼多多小程序 JS 包的逆向提取（含 webpack 模块壳） |
| `module_8oxB.js` | 同上 | 同上（辅助模块） |

## 授权口径

- `mashangqu` 的 LICENSE 是 MIT，允许复制与分发（保留版权声明）；
- 但 `mashangqu` 的 README 另有「**禁止商用**」条款，与本项目 AGPL-3.0 公开分发存在口径冲突；
- 这两个文件**是逆向自拼多多官方客户端的资产**，本身不属于 mashangqu 的原创代码，不落在 MIT 授权范围内。
- 本项目按用户明确授权（2026-12 「直接移植码上取」）纳入，**仅作学习用途**，版权与来源见工程根 `THIRD-PARTY-NOTICES.md`。

## 风险

- 平台一改版即失效（`PddAntiContent` 靠 `window.__ac` 轮询，超时/报错都是常见结果）；
- 若拼多多测出异常调用，**可能触发账号风控**（`mashangqu` 的免责声明也写明了这一点）；
- 对普通用户而言，拼多多的**身份码扫码登录**是主要价值，anti-content 只服务于包裹列表；出问题时应降级为「仅身份码」。

## 谁在用它

- `platform/pdd/PddAdapter.kt`、`platform/pdd/PddQrClient.kt` —— 生成 `anti-content` 请求头；
- 若资产缺失，`PddAntiContent` 会抛异常，**只影响拼多多业务接口，不影响其它平台**。
