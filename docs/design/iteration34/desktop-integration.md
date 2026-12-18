# 桌面交互与应用集成

学生和管理员使用同一个窗口。登录后先进入物品大厅，左侧菜单按角色生成。页面通过 [ApplicationFacade](../../../src/main/java/com/campus/recycle/application/ApplicationFacade.java) 提交操作，当前操作人的身份来自会话。每次切换账号，窗口重新创建导航、页面和报表。

## 桌面版面与组件

[Theme](../../../src/main/java/com/campus/recycle/ui/Theme.java) 统一 FlatLaf 主题、字体、颜色和插画资源。[AccessPanel](../../../src/main/java/com/campus/recycle/ui/AccessPanel.java) 按可用宽度布局登录与注册。桌面程序从类路径加载插画和图标，运行时不依赖 HTML、浏览器或网络。

[ItemsPage](../../../src/main/java/com/campus/recycle/ui/ItemsPage.java) 在后台查询后，把同一页数据交给卡片与表格。卡片操作以当前页的对应行为准。绘制卡片不调用 `itemDetail`，避免浏览量随翻页增加。物品分类由数据库提供，插画只作类别示意。启用的一级分类可快捷筛选，下拉框保留完整的一级与二级分类。

[FlowPage](../../../src/main/java/com/campus/recycle/ui/FlowPage.java) 沿用发布人、意向方和流转状态控制操作，成交后的可评价性仍由门面检查。统计概览按成交记录绘制趋势和分类分布，减排估算仍以已流转物品为基数。详见[操作与截图](../../final/swing.md)。

## 页面如何调用业务

```mermaid
flowchart TD
    Main["Main"] --> Win["Desktop 与 Swing 页面"]
    Main --> Log["RuntimeLog 与 AppLogger"]
    Main --> Factory["ServiceComposition 装配服务"]
    Win -->|SwingWorker| Facade["ApplicationFacade"]
    Factory --> Bundle["ServiceBundle"]
    Facade --> Bundle
    Bundle --> Session["SessionManager"]
    Bundle --> Svc["七类业务服务"]
    Svc --> Guard["AdminGuard 与 AdminVerifier"]
    Svc --> Tx["TxSupport"]
    Guard --> Tx
    Tx --> DAO["DAO 与 SQLite"]
    Svc --> Settle["DealSettlement"]
    Settle --> Publisher["SyncDealEventPublisher"]
    Publisher --> Credit["CreditScoreListener"]
    Publisher --> Audit["DealAuditListener"]
    Credit --> DAO
    Audit --> DAO
```

上图同时展示装配关系与调用关系。启动时通过门面的默认工厂装配服务，窗口只访问门面。门面根据当前用户编号更新账号快照，管理操作在业务事务中再次核验身份。成交监听器与原结算共用连接，业务审计写入 SQLite，运行故障另写文件。

[Desktop](../../../src/main/java/com/campus/recycle/ui/Desktop.java) 在事件分派线程读取输入，通过 `SwingWorker` 执行查询或写入。窗口一次处理一个后台任务。任务完成后，页面更新卡片、表格和图表、恢复按钮并显示结果。F5 刷新当前页面，在大厅按 Ctrl+F 可直接输入关键词。

| 页面 | 读取与操作 | 刷新规则 |
| --- | --- | --- |
| [物品与收藏](../../../src/main/java/com/campus/recycle/ui/ItemsPage.java) | 大厅和违规处理共用检索条件，个人物品与收藏各自分页。 | 应用新条件时从第一页开始。取消收藏后若当前页为空，则返回最后一个有效页。 |
| [流转与评价](../../../src/main/java/com/campus/recycle/ui/FlowPage.java) | 按状态查询本人记录，再按“我发起的”或“我收到的”筛选。 | 成交或评价后刷新当前身份、流转记录和收到的评价。 |
| [统计](../../../src/main/java/com/campus/recycle/ui/ReportPage.java) | 个人与平台报表共享概览、分类明细、月表和月度成交图。 | 重新查询期间暂停导出，生成成功后保存本次报表。 |
| [后台管理](../../../src/main/java/com/campus/recycle/ui/AdminPage.java) | 用户管理、违规下架、分类维护、平台统计、操作日志。 | 切换后台侧栏菜单时读取对应数据。违规下架与平台统计复用物品页和统计页。 |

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
    participant UI as FlowPage
    participant App as ApplicationFacade
    participant S as FlowServiceImpl
    participant D as DealSettlement
    participant DB as SQLite
    UI->>App: 发布人确认意向
    App->>S: confirmDeal 流转编号与当前账号
    S->>DB: 开启写事务并检查账号和流转
    S->>D: settle 传入同一连接
    D->>DB: 核对持有人和状态，更新物品与意向
    D->>DB: 取消其他待确认意向
    D->>D: 同步发布成交事件，详见下图
    alt 结算与监听全部成功
        D-->>S: 完成
        S->>DB: 提交
        S-->>App: 成功
        App-->>UI: 刷新信用和记录
    else 任一步骤失败
        S->>DB: 回滚
        S-->>App: 异常
        App-->>UI: 显示错误提示
    end
```

### 同一事务中的成交事件

```mermaid
sequenceDiagram
    participant D as DealSettlement
    participant E as SyncDealEventPublisher
    participant C as CreditScoreListener
    participant A as DealAuditListener
    participant DB as SQLite
    D->>E: 发布 DealConfirmedEvent 和当前连接
    E->>C: 通知双方成交
    C->>DB: 双方信用各加一分，检查更新行数
    C-->>E: 返回
    E->>A: 通知写入业务审计
    A->>DB: 写入双方成交记录
    A-->>E: 返回
    E-->>D: 返回或向上抛出异常
```

[成交结算](../../../src/main/java/com/campus/recycle/service/impl/DealSettlement.java)要求选中的意向、物品和双方信用各更新一行。若只有一位同学发起意向，其他待确认记录为零，仍可正常成交。[一致性测试](../../../src/test/java/com/campus/recycle/integration/DealConsistencyIntegrationTest.java)通过模拟日志写入失败，检查流转状态、物品状态、信用分和日志是否一起回滚。

取消原因必填。界面和业务层共用 `Limits.TEXT_MAX_CODE_POINTS`，要求非空白且最多 200 个 Unicode 码点。校验失败保留输入，记录仍为待确认。发起意向的留言可以留空，桌面端限制为 200 字，服务接口上限为 500 字。

## 报表与导出

个人报表按发布人统计物品，按买卖双方统计流转。一本 11 月发布、12 月成交的教材，计入发布人 11 月的已流转物品和双方 12 月的成交记录。减排量使用已流转物品数乘以配置系数，默认每件 2.4 千克。

| 日期输入 | 概览与分类 | 月度明细 |
| --- | --- | --- |
| 两端留空 | 全部记录 | 每个有数据年份的 12 个月，无数据时展示当年 |
| 只填一端 | 从起始日算起，或截至结束日 | 范围内有数据的年份，无数据时展示边界所在年 |
| 两端都填 | 包含起止两天 | 年份相差不超过 100 时逐年补齐，范围外月份计零。跨度更大时只取有数据年份，空结果回退起始年 |

平台页的“活跃用户”展示所选时段前 20 名，只统计启用的学生账号。活跃度等于成交参与次数乘以 2 加发布数。成交按完成时间，缺失时取创建时间，发布按创建时间。排行与报表分两次授权查询，共用日期条件，未填日期时保留累计排行。

[CSV 行映射](../../../src/main/java/com/campus/recycle/service/impl/StatReportCsv.java)沿用“统计项、数值、说明”三列。概览后按分类和月份分别追加在架、下架、已流转、待确认、成交和取消六项计数。分析月度成交时，筛选“统计项”为“成交记录数”且“说明”以“月份：”开头的行。排行由另一次查询生成，导出文件只包含报表数据。

金额按已流转物品数乘以 `stat.savings.per_item_yuan` 估算。未配置时界面提示待确认，CSV 金额留空。折算仅用于课程演示，未经经济或碳核算验证。修改日期需重新生成，导出绑定当前会话与报表对象。重新登录即使使用原账号也须重建报表。

## 版本对应关系

2026-12-14 本地交付修改基于 `865b0e4`。详见[交付复测](../../final/testing.md)和[接口清单](interface-changes.md)。

2026 年 12 月 7 日比对的 [GitHub 主线提交](https://github.com/woccaqwq/Low_CarbonSystem/commit/80dbbe306b8b78423c2a4f58e396260852dbf318)包含数据库 V2、七类业务服务、应用门面和跨层集成测试。成员三在这一版本上接入桌面页面与窗口测试，扩展 CSV 明细，并补充可执行 JAR 配置与 Windows 启动脚本。

[系统设计说明书](../../../文本文档/05_迭代3_系统设计说明书.docx)按需求编号列出操作结果。[运行与演示说明](../../development/iteration34-member3-delivery.md)提供独立数据库和示例账号。
