# 文档索引

本目录放**项目级**文档（应用自身的设计与实现被记在 `qingdan-nexio/docs/` 与 `qingdan-nexio/BUILD-NOTES.md`）。

| 文档 | 用途 |
|---|---|
| [电脑联动方案.md](电脑联动方案.md) | 手机与电脑协同的设计方案（同步/接力方向），仍是草案，未实现 |
| [信息架构设计规范.md](信息架构设计规范.md) | 全应用 IA 与视觉规范：页面层级、卡片/列表规则、颜色与排版口径 |
| [edu-menu-inventory.md](edu-menu-inventory.md) | 教务系统菜单与页面清单（抓取结果），用于把教务功能逐个本机化 |
| [internal/AGENTS.md](internal/AGENTS.md) | 内部协作约定（AI/开发者接手时的工程规则），非产品文档 |
| [internal/HANDOFF.md](internal/HANDOFF.md) | 内部交接记录：某阶段做了什么、留了什么坑 |
| [internal/MOVE-IN-ASSESSMENT.md](internal/MOVE-IN-ASSESSMENT.md) | 「清单搬进课表仓」的迁移评估（历史决策背景） |
| [internal/NAVIGATION_MIGRATION_HANDOFF.md](internal/NAVIGATION_MIGRATION_HANDOFF.md) | 导航与页序迁移的交接说明（页序契约、迁移映射） |
| [internal/build-baseline.log](internal/build-baseline.log) | 早期一次完整构建的基线日志（排障参考，非文档） |

## 相关文档（不在此目录）

| 位置 | 内容 |
|---|---|
| [`../qingdan-nexio/BUILD-NOTES.md`](../qingdan-nexio/BUILD-NOTES.md) | 逐版本构建记录、改动与实测结论（最详细的开发日志） |
| [`../qingdan-nexio/README.md`](../qingdan-nexio/README.md) | 上游 NexioSchedule 的原始说明（保留署名与上游功能描述） |
| [`../qingdan-nexio/docs/`](../qingdan-nexio/docs/) | 构建产物站点：隐私政策、许可证、Harmony 移植与玻璃 token 等设计稿 |
| [`../README.md`](../README.md) | 仓库总说明（功能、构建、结构、致谢、许可证） |

## 约定

- 本文档目录只放**长期有效**的设计与规范；一次性排障过程写进 `BUILD-NOTES.md` 对应版本下。
- 内部协作/交接类文档统一放 `internal/`，不要散落在仓库根目录。
- 截图统一放 `docs/picture/screenshots/`，只收应用内截图或已脱敏示意，不收手机相册原图。