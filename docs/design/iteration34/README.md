# 迭代三、四设计图与接口说明

> 交付版的[系统架构与成交事件时序](desktop-integration.md)包含应用门面、服务装配、授权复核和两个同步监听器。下方 01–11 保留原设计阶段的图示。

[迭代三系统设计说明书](../../../文本文档/05_迭代3_系统设计说明书.docx)说明系统分层、业务流程与验证路径。[桌面交互与应用集成](desktop-integration.md)补充页面调用关系、成交时序和报表口径。

图 01 至 10 记录数据层提交 `5bc47d3` 的模型与接口，图 11 说明 V2 迁移。原时序图中的黄色虚线框标识当时预留的业务和界面组件。集成版通过 `ApplicationFacade` 调用七类服务，统计模块增加了活跃排行查询。

## 图册

| 图 | 内容 | 预览 | 可编辑源 |
| --- | --- | --- | --- |
| 01 | 领域实体、类型与多重性 | [SVG](01-domain.svg) / [PNG](01-domain.png) | [Mermaid](01-domain.mmd) / [DOT](01-domain.dot) |
| 02 | 九个基础 DAO、连接工厂、查询与排序 | [SVG](02-data-access.svg) / [PNG](02-data-access.png) | [Mermaid](02-data-access.mmd) / [DOT](02-data-access.dot) |
| 03 | 会话、配置、统计值、异常与文件工具 | [SVG](03-shared.svg) / [PNG](03-shared.png) | [Mermaid](03-shared.mmd) / [DOT](03-shared.dot) |
| 04 | 登录校验与登录时间/业务日志事务 | [SVG](04-login.svg) / [PNG](04-login.png) | [Mermaid](04-login.mmd) / [时序模型](04-login.sequence.json) |
| 05 | 组合检索、排序、计数与分页 | [SVG](05-search.svg) / [PNG](05-search.png) | [Mermaid](05-search.mmd) / [时序模型](05-search.sequence.json) |
| 06 | 成交、取消其他意向、双方信用与双日志 | [SVG](06-deal.svg) / [PNG](06-deal.png) | [Mermaid](06-deal.mmd) / [时序模型](06-deal.sequence.json) |
| 07 | 评价资格、唯一约束与接收人信用 | [SVG](07-review.svg) / [PNG](07-review.png) | [Mermaid](07-review.mmd) / [时序模型](07-review.sequence.json) |
| 08 | 同快照统计/配置与独立 CSV 文件导出 | [SVG](08-stat-export.svg) / [PNG](08-stat-export.png) | [Mermaid](08-stat-export.mmd) / [时序模型](08-stat-export.sequence.json) |
| 09 | 管理员下架、事务日志与运行日志边界 | [SVG](09-admin-offline.svg) / [PNG](09-admin-offline.png) | [Mermaid](09-admin-offline.mmd) / [时序模型](09-admin-offline.sequence.json) |
| 10 | ItemStatus 与 FlowStatus 状态方向 | [SVG](10-state.svg) / [PNG](10-state.png) | [Mermaid](10-state.mmd) / [DOT](10-state.dot) |
| 11 | 版本 2 数据字段与所有者查询范围 | [SVG](11-schema-v2.svg) / [PNG](11-schema-v2.png) | [Mermaid](11-schema-v2.mmd) / [DOT](11-schema-v2.dot) |

![领域实体类图](01-domain.png)

![确认成交接入时序](06-deal.png)

## 接口与实现

- 图 02 展示由 `DaoFactory` 提供的九个基础接口。统计服务另行装配 `ActivityRankDao`。十个接口共 125 个方法，完整签名见 [DAO 清单](dao-api.md)。
- [实体字段清单](entity-fields.md)列出物品、流转、会话、表单、统计快照和排行等对象。[接口变更记录](interface-changes.md)说明分类启停、下架原因和应用层调用的变化。
- 图 06 和图 07 分别描述成交和评价。成交给双方各加 1 分，评价只影响接收人。事务由 `TxSupport` 管理，多个 DAO 共享同一连接。
- 图 08 的月度查询按年执行。交付版按筛选范围内的年份汇总，支持跨年与单边日期。排行单独查询，沿用平台日期条件。

## 数据库版本 2

停用父分类会同时隐藏其下的发布选项，已有关联仍然保留。管理员下架时，物品状态与原因一起写入。发布人从“我的物品”查看详情时，系统按当前身份单独读取原因。升级过程见[数据层交接说明](../../development/iteration34-data-handoff.md)。

## 图册维护

[图模型](diagram-model.mjs)和[生成清单](manifest.json)记录原图的源版本。图 11 的 DOT、Mermaid 和预览文件单独维护。修改业务流程时，同步核对相关时序图、[桌面集成说明](desktop-integration.md)和接口清单。
