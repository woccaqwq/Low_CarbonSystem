# 小组协作与 Git 记录

**统计到主分支 `865b0e424ee78b71d28b1aea4e6e7e3da89c4abc`**。按 Git 作者显示名归并，同名的两个邮箱合计。日期采用作者提交日期。以下只统计可达的真实提交，本轮交付分支的提交不计入上述基线。关联身份依据分工文件及提交主题，最终归属由本人确认。

| 作者显示名 | 提交数 | 其中合并 | 涉及 Java 的非合并提交 | 新增行 | 删除行 | 占 Java 新增行 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 夜羽酱qwq | 8 | 1 | 1 | 1432 | 0 | 8.97% |
| xu-chaohao | 10 | 0 | 4 | 8755 | 131 | 54.84% |
| iamlgj | 10 | 3 | 4 | 5779 | 543 | 36.20% |
| 合计 | 28 | 4 | 9 | 15966 | 674 | 100% |

`git log --no-merges --numstat -- src/main/java src/test/java` 统计两个源目录的历史增删行，含注释、空行和重构重复计数，排除合并提交、文档、SQL、打包脚本和生成产物。提交数也包含文档与合并。两种统计各有用途，不能推导实际工时或最终代码所有权。

分工文档要求每人实际代码量至少占 25%。按上述历史 Java 新增行口径，夜羽酱qwq 的比例低于要求。请结合实际分工、共同编写的证据及教师认可的计算方式判断。当前记录不足以确认三人均达标，未人为增补提交或拆分代码。

## 合作与交接

- 数据和工具层的基础工作可追溯到 `1b3ae6f`，分类状态、迁移及数据交接可见 `03f56af`、`5bc47d3` 和 `2859803`。
- 服务、应用门面与集成测试见 `706fcb2`、`6d45e41`。`4c7fa1a` 补充事务、观察者和系统测试，随后通过第 4 个合并请求进入主线。
- 桌面、构建、设计与交付见 `fdc14e7`、`69728f6`、`7a62c31`，由 `7776749` 合入。交付复测的新增内容见[本次评审记录](review.md)。
- 记录只反映 Git 中能查证的交接。没有补写会议、签字、额外贡献或已经通过的组内评审。

## 全部提交

| 日期 | 提交 | 作者 | 主题 |
| --- | --- | --- | --- |
| 2026-11-05 | [7d2d830](https://github.com/woccaqwq/Low_CarbonSystem/commit/7d2d830966254bf8ae9f070060b0275ec6685205) | 夜羽酱qwq | Initial commit |
| 2026-11-09 | [12a4c5d](https://github.com/woccaqwq/Low_CarbonSystem/commit/12a4c5dfd1c4d377991d43248cb287148156ff50) | 夜羽酱qwq | 初版迭代1的文本文档 |
| 2026-11-09 | [7ae67e1](https://github.com/woccaqwq/Low_CarbonSystem/commit/7ae67e1710dea6cac4ee6933e9c5006702967b05) | 夜羽酱qwq | 迭代1数据库与数据脚本 |
| 2026-11-09 | [6b62786](https://github.com/woccaqwq/Low_CarbonSystem/commit/6b62786c2f92e7c2e5c8964fe0b4df6d9357911d) | 夜羽酱qwq | 迭代1相关设计图 |
| 2026-11-16 | [1b3ae6f](https://github.com/woccaqwq/Low_CarbonSystem/commit/1b3ae6f521543c0248152cc041a4cf0d111b1bd1) | xu-chaohao | feat: complete iteration-two data layer and shared utilities |
| 2026-11-21 | [f789576](https://github.com/woccaqwq/Low_CarbonSystem/commit/f7895762ddaabbb9762fac4f8dbe03b8e0618a6a) | xu-chaohao | docs: synchronize iteration-two design diagrams and specification |
| 2026-11-21 | [740add6](https://github.com/woccaqwq/Low_CarbonSystem/commit/740add6e8ffbb03e601bf76d7b1bed1a244daa0c) | xu-chaohao | docs: finalize member-one iteration-two acceptance and handoff |
| 2026-11-21 | [60a70cc](https://github.com/woccaqwq/Low_CarbonSystem/commit/60a70cc83bddbf8d9eb01909cf1b1981c1d28302) | xu-chaohao | fix(docs): keep diagram checks stable across Windows checkouts |
| 2026-11-21 | [99f3a48](https://github.com/woccaqwq/Low_CarbonSystem/commit/99f3a48d043df7b02d7c22f7570d302da5f3d757) | xu-chaohao | chore: stop tracking local development planning documents |
| 2026-11-21 | [ea63e77](https://github.com/woccaqwq/Low_CarbonSystem/commit/ea63e77a1c822406d43df70bcbcec57896d97856) | xu-chaohao | chore: remove document tooling from repository distribution |
| 2026-11-22 | [706fcb2](https://github.com/woccaqwq/Low_CarbonSystem/commit/706fcb2e9da0c065124bfabba8f625b73f6a874d) | iamlgj | feat(service): 完成迭代二成员二业务层与单元测试 |
| 2026-11-30 | [03f56af](https://github.com/woccaqwq/Low_CarbonSystem/commit/03f56afd9c5f8011b8456f3b87fda727992b43f0) | xu-chaohao | feat(data): add versioned category and offline-reason support |
| 2026-11-30 | [824a424](https://github.com/woccaqwq/Low_CarbonSystem/commit/824a424e4738920cdf4d05930e18368d0a05b12c) | xu-chaohao | fix(data): lock bootstrap decisions and verify schema guards |
| 2026-11-30 | [5bc47d3](https://github.com/woccaqwq/Low_CarbonSystem/commit/5bc47d35f2046acee8755a1a142580baa855793e) | xu-chaohao | fix(data): validate all required schema definitions before upgrades |
| 2026-11-30 | [2859803](https://github.com/woccaqwq/Low_CarbonSystem/commit/28598031d52af04b4277391f1c9af168c7fc3317) | xu-chaohao | docs: publish shared data-layer design and integration guide |
| 2026-12-03 | [466ab9a](https://github.com/woccaqwq/Low_CarbonSystem/commit/466ab9a7da69c3fe71b9b4f98f1dd360ad4486d4) | iamlgj | Merge pull request #1 from woccaqwq/feature/iteration2-service |
| 2026-12-06 | [6d45e41](https://github.com/woccaqwq/Low_CarbonSystem/commit/6d45e41ff1284b3a396ad8403984c7001f9b0003) | iamlgj | feat(service): 迭代三补齐界面接口并接入应用层集成 |
| 2026-12-06 | [147b673](https://github.com/woccaqwq/Low_CarbonSystem/commit/147b673d6b57614bbc0d8011d039481c57ca7635) | iamlgj | docs: 补充成员二迭代三交付说明与界面接入指引 |
| 2026-12-06 | [5e05240](https://github.com/woccaqwq/Low_CarbonSystem/commit/5e0524087501dde377ac9f47b231c2ee8c80866d) | iamlgj | fix(util): 数据库打开增加瞬时占用重试并同步交付说明 |
| 2026-12-06 | [80dbbe3](https://github.com/woccaqwq/Low_CarbonSystem/commit/80dbbe306b8b78423c2a4f58e396260852dbf318) | iamlgj | Merge pull request #2 from woccaqwq/feature/iteration3-service |
| 2026-12-07 | [fdc14e7](https://github.com/woccaqwq/Low_CarbonSystem/commit/fdc14e71560aec8790e3e04ac518df1c08dc3a6d) | 夜羽酱qwq | feat(ui): 接入成员三 Swing 桌面流程、报表明细与窗口测试 |
| 2026-12-07 | [69728f6](https://github.com/woccaqwq/Low_CarbonSystem/commit/69728f6d3d058655953b948a3341d299dddf8c03) | 夜羽酱qwq | build: 打包可执行 JAR 并增加 Windows 启动脚本 |
| 2026-12-07 | [7a62c31](https://github.com/woccaqwq/Low_CarbonSystem/commit/7a62c316e0eab2f68f1db0e75f2c7e4a189798ac) | 夜羽酱qwq | docs: 补充迭代三系统设计说明书、接口清单与桌面交付说明 |
| 2026-12-07 | [7776749](https://github.com/woccaqwq/Low_CarbonSystem/commit/7776749dfd1ff4e975fe4ff5feb9b1cc9079c724) | 夜羽酱qwq | Merge pull request #3 from woccaqwq/feature/iteration3-member3-gui |
| 2026-12-06 | [4c7fa1a](https://github.com/woccaqwq/Low_CarbonSystem/commit/4c7fa1a1c2266e58f3355c3291e0a19e3c5029a0) | iamlgj | refactor(service): 迭代四消除坏味道并落地观察者模式与系统测试 |
| 2026-12-06 | [4e49b16](https://github.com/woccaqwq/Low_CarbonSystem/commit/4e49b16af0c4d4f3ce16ce54d2a992432685484f) | iamlgj | docs: 补充迭代四系统测试报告 Word 交付稿 |
| 2026-12-07 | [525e006](https://github.com/woccaqwq/Low_CarbonSystem/commit/525e006f93d06f91d826c1302aa29c59184bf99f) | iamlgj | docs: 合并成员三界面后同步迭代四测试数据 |
| 2026-12-07 | [865b0e4](https://github.com/woccaqwq/Low_CarbonSystem/commit/865b0e424ee78b71d28b1aea4e6e7e3da89c4abc) | iamlgj | Merge pull request #4 from woccaqwq/feature/iteration4-refactor |
