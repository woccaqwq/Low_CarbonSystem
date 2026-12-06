# 桌面交互与应用集成

学生和管理员使用同一个窗口。登录后先进入物品大厅，左侧菜单按角色生成。页面通过 [ApplicationFacade](../../../src/main/java/com/campus/recycle/application/ApplicationFacade.java) 提交操作，当前操作人的身份来自会话。每次切换账号，窗口重新创建导航、页面和报表。

## 页面如何调用业务

```mermaid
flowchart TD
    Main["Main 启动与数据库初始化"] --> Win["Desktop 登录、导航与任务调度"]
    Win --> Items["ItemsPage 物品与收藏"]
    Win --> Flow["FlowPage 流转与评价"]
    Win --> Report["ReportPage 个人统计"]
    Win --> Admin["AdminPage 后台管理"]
    Admin --> Items
    Admin --> Report
    Win --> Facade["ApplicationFacade"]
    Items --> Facade
    Flow --> Facade
    Report --> Facade
    Admin --> Facade
    Facade --> Session["SessionManager 会话"]
    Facade --> Svc["用户、物品、流转、评价、统计、管理和分类服务"]
    Svc --> Dao["DAO 与 SQLite"]
    Facade -->|刷新账号| Dao
```

[Desktop](../../../src/main/java/com/campus/recycle/ui/Desktop.java) 在事件分派线程读取输入，通过 `SwingWorker` 执行查询或写入。窗口一次处理一个后台任务。任务完成后，页面更新表格、恢复按钮并显示结果。F5 刷新当前页面，在大厅按 Ctrl+F 可直接输入关键词。

| 页面 | 读取与操作 | 刷新规则 |
| --- | --- | --- |
| [物品与收藏](../../../src/main/java/com/campus/recycle/ui/ItemsPage.java) | 大厅和违规处理共用检索条件，个人物品与收藏各自分页。 | 应用新条件时从第一页开始。取消收藏后若当前页为空，则返回最后一个有效页。 |
| [流转与评价](../../../src/main/java/com/campus/recycle/ui/FlowPage.java) | 按状态查询本人记录，再按“我发起的”或“我收到的”筛选。 | 成交或评价后刷新当前身份、流转记录和收到的评价。 |
| [统计](../../../src/main/java/com/campus/recycle/ui/ReportPage.java) | 个人与平台报表共享概览、分类明细、月表和月度成交图。 | 重新查询期间暂停导出，生成成功后保存本次报表。 |
| [后台管理](../../../src/main/java/com/campus/recycle/ui/AdminPage.java) | 用户管理、违规下架、分类维护、平台统计、操作日志。 | 切换标签时读取对应数据。违规下架与平台统计复用物品页和统计页。 |

## 组件复用与规则调整

[Ui](../../../src/main/java/com/campus/recycle/ui/Ui.java) 将表格、翻页和表单布局集中在一起。物品列表和用户列表只需提供各自的列名、行数据和查询方法。两处的上一页、下一页以及空结果提示都由同一个分页组件控制。

| 变化 | 复用位置 | 修改时需要核对的行为 |
| --- | --- | --- |
| 调整列表字段 | `Ui.Grid<T>` 通过列映射显示行对象。 | 选择一行后仍能取到对应的业务对象，双击物品仍打开该条详情。 |
| 增加检索排序 | `ItemQuery.Builder` 组合筛选条件，`SortStrategy` 提供排序规则。 | 大厅与违规处理页共用选项，切换排序后从第一页查询。 |
| 调整评价加分 | `ReviewServiceImpl` 通过 `CreditPolicy` 取得分值变化，默认实现为 `StarCreditPolicy`。 | 只调整接收人的分数，成交时双方各加 1 分的规则由结算模块管理。 |
| 增加报表明细 | `StatReportCsv` 负责行内容，`CsvExporter` 负责编码、转义和写入文件。 | 个人与平台报表使用同一列顺序，导出时使用页面已经生成的报表。 |

## 一笔成交如何写入数据库

```mermaid
sequenceDiagram
    actor Seller as 发布人
    participant UI as FlowPage
    participant App as ApplicationFacade
    participant S as FlowServiceImpl
    participant Settle as DealSettlement
    participant DB as SQLite
    Seller->>UI: 选择待确认意向并确认
    UI->>App: confirmDeal(flowId)
    App->>S: 传入流转编号与当前用户编号
    S->>DB: 开启事务，读取流转记录
    S->>Settle: 使用同一连接结算
    Settle->>DB: 核对发布人、意向状态及物品状态
    alt 校验和写入均成功
        Settle->>DB: 意向成交，物品已流转，取消其余待确认意向
        Settle->>DB: 更新双方信用，分别写入成交日志
        S->>DB: 提交事务
        S-->>App: 成交完成
        App-->>UI: 返回成功
        UI->>App: 刷新信用、流转记录与评价
    else 校验或任一步写入失败
        S->>DB: 回滚本次事务
        S-->>App: 返回异常
        App-->>UI: 显示失败原因
    end
```

[成交结算](../../../src/main/java/com/campus/recycle/service/impl/DealSettlement.java)要求选中的意向、物品和双方信用各更新一行。若只有一位同学发起意向，其他待确认记录为零，仍可正常成交。[一致性测试](../../../src/test/java/com/campus/recycle/integration/DealConsistencyIntegrationTest.java)通过模拟日志写入失败，检查流转状态、物品状态、信用分和日志是否一起回滚。

取消意向时，弹窗把原因标为“选填”，[流转服务](../../../src/main/java/com/campus/recycle/service/impl/FlowServiceImpl.java)要求非空。实际操作时请填写 1 至 200 字的取消原因。发起意向的留言可以留空，桌面端限制为 200 字，服务接口上限为 500 字。

## 报表与导出

个人报表按发布人统计物品，按买卖双方统计流转。一本 11 月发布、12 月成交的教材，计入发布人 11 月的已流转物品和双方 12 月的成交记录。减排量使用已流转物品数乘以配置系数，默认每件 2.4 千克。

| 日期输入 | 概览与分类 | 月度明细 |
| --- | --- | --- |
| 两端留空 | 全部记录 | 当前年份的 12 个月 |
| 只填一端 | 从起始日算起，或截至结束日 | 已填日期所在年份的 12 个月 |
| 两端都填 | 包含起止两天 | 按起止年份逐年列出，范围外月份计数为零 |

平台页的“活跃用户”展示累计前 20 名，只统计启用的学生账号。活跃度等于成交参与次数乘以 2 加发布数。日期筛选作用于报表，排行保持累计口径。

[CSV 行映射](../../../src/main/java/com/campus/recycle/service/impl/StatReportCsv.java)沿用“统计项、数值、说明”三列。概览后按分类和月份分别追加在架、下架、已流转、待确认、成交和取消六项计数。分析月度成交时，筛选“统计项”为“成交记录数”且“说明”以“月份：”开头的行。累计排行由另一次查询生成，导出文件只包含报表数据。

## 版本对应关系

2026 年 12 月 7 日比对的 [GitHub 主线提交](https://github.com/woccaqwq/Low_CarbonSystem/commit/80dbbe306b8b78423c2a4f58e396260852dbf318)包含数据库 V2、七类业务服务、应用门面和跨层集成测试。成员三在这一版本上接入桌面页面与窗口测试，扩展 CSV 明细，并补充可执行 JAR 配置与 Windows 启动脚本。

[系统设计说明书](../../../文本文档/05_迭代3_系统设计说明书.docx)按需求编号列出操作结果。[运行与演示说明](../../development/iteration34-member3-delivery.md)提供独立数据库和示例账号。
