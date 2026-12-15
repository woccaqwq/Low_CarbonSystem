# 成员三个人工作与跨模块评审说明

**姜澔宸 · GUI 交互、软件复用、系统集成与交付 · 第 20 组**

## 已有工作与本地补充

分工文档中，徐超豪负责系统设计与数据层，刘高杰负责业务与测试，姜澔宸负责 GUI、复用和交付。可从 `fdc14e7` 追溯桌面流程、CSV 明细和窗口测试，`69728f6` 追溯可执行 JAR 与启动脚本，`7a62c31` 追溯迭代三设计与说明。作者统计及范围见[提交记录](history.md)。

本轮在主线 `865b0e4` 上继续整理交付候选版。下表列出交付分支的修改，完整路径见[文件清单](changes.md)，便于按职责审查。本轮使用了编程助手，表中工作没有自动归入任何人的历史提交，也没有假定其他成员已评审。

| 范围 | 文件与改动 | 可以复现的结果 |
| --- | --- | --- |
| 交互 | ui 下 Desktop、Ui、FlowPage、ItemsPage、AdminPage、ReportPage | 取消必填，错误后保留物品表单，旧分类可保留，长文本可查，账号切换后清理页面和导出状态 |
| 应用集成 | application/ApplicationFacade | 重新读取当前账号，按会话记录生成过的报表，导出前复查归属和权限。日期同步传给排行 |
| 构建与日志 | Main、util/RuntimeLog、pom.xml、run-desktop.cmd | 按日写启动、登录页就绪、错误和退出记录，技术故障与业务日志分离。脚本检查版本和 JAR 位置。Shade 打包，JaCoCo 生成报告 |
| 桌面与系统验证 | DesktopWorkflowTest、SwingTestSupport、FinalDeliveryTest、ConcurrencyInvariantTest、ColdStartTest、PerformanceBaselineTest | 真实窗口、跨账号、撤权、报表、并发、万条性能、启动时长。保留原 5000 条性能场景 |
| 测试协作 | ItemServiceTest、StatAndAdminServiceTest、IntegrationFixture、Iteration3ServiceApiIntegrationTest、EndToEndScenarioTest、SystemTestFixture | 追加规则断言，发布夹具使用有效二级分类。未删除原测试或放宽旧断言 |
| 设计和材料 | README、docs/design/iteration34、docs/development、docs/final、文本文档 | 更新架构与成交时序，分开历史基线与最终复测，纠正 Word 编号，整理部署、操作、截图和证据 |

## 需成员一复核的数据层变化

| 文件 | 变动与边界 |
| --- | --- |
| dao/ItemDao、impl/ItemDaoImpl | `publishedRecently` 按账号、去首尾空白后的标题和数据库本地时间查询。使用当前物品标题和原发布时间，边界为最近 60 秒内。与写入共用既有立即写事务，不新增表。重命名后的历史标题未另建索引或发布历史 |
| dao/ActivityRankDao、impl/ActivityRankDaoImpl | 日期连接重载按发布和成交的各自时间过滤。保留原累计调用、启用学生范围及相同分数时的排序。空活动仍允许零分 |
| dao/StatDao、impl/StatDaoImpl、impl/StatSql | 新增活动年份查询，按与报表相同的身份及日期过滤，支持单边和跨年月份。日期共享，排行另查，存在并发更新时两个查询可能看到不同快照 |
| entity/ItemForm、StatReport、exception/ErrorCode | 价格与字符边界、可选节约系数和重复发布错误。原构造入口保留。运行日志沿用 AppLogger、DailyLogHandler、SafeLogFormatter |
| 数据库 | 沿用 V2 和 sys_config。审核现有库是否存在历史零价售卖记录。此类记录编辑时需先更正价格，未批量修改任何旧数据 |

## 需成员二复核的业务变化

| 文件 | 变动与边界 |
| --- | --- |
| service/impl/ItemServiceImpl、CategoryServiceImpl | 发新物品或换类检查二级和父类状态，原分类未变时允许保留。发布去重置于写事务内，父分类仍有子类时禁止直接删除 |
| service/support/Guards、impl/UserServiceImpl、FlowServiceImpl、ReviewServiceImpl、ReviewEligibility | 复查操作者是否启用，登录与改密检查并发凭据变化。成交、取消和评价拒绝停用账号。评价按准确的 7 天计算 |
| service/StatService、impl/StatServiceImpl、StatReportCsv | 平台统计经 AdminGuard 在事务内核对管理员。增加区间排行和可选金额，保持三列 BOM CSV。原构造和累计排行仍可调用 |
| 兼容入口 | 无身份参数的 UserService.pageUsers、AdminService.recentLogs 已废弃但仍能查询。StatService.buildReport 不校验管理员，exportCsv 只序列化输入对象。ApplicationFacade.services 与 ServiceBundle.users、categories、favorites 仍可访问底层对象。正式窗口只调用带授权的门面。对外提供 SDK 或开放新调用方前，需全组决定收窄可见性或移除旧路径 |
| 输入输出边界 | pageUsers 的 User 实体仍含凭据字段。AdminPage 只映射所需公开字段。建议评审是否把公开返回值迁移为专用视图对象，现阶段保留兼容性 |

**需要全组决定的事项**包括节约金额折算标准、旧接口的弃用时间、第三方 DAO 与 StatService 实现如何补齐新方法，以及分工文档的贡献比例认定。原调用签名保留，新增抽象方法会影响自行实现这些接口的代码。没有新增远程提交、标签或 Release。

## 设计模式和复用证据

| 做法 | 实际位置 | 对本项目的作用 |
| --- | --- | --- |
| 单例 | DBUtil.getInstance 与内部 DefaultInstance | 延迟建立默认连接工厂，连接按需打开。测试用 forPath 注入独立库 |
| 工厂与装配 | DaoFactory、ServiceFactory、ServiceComposition、ServiceBundle | 集中创建 DAO 和服务，桌面与测试共用服务装配方式 |
| 策略 | SortStrategy、TimeDescStrategy、PriceAscStrategy、CreditDescStrategy、CreditPolicy | 将排序或信用变化与流程分开。新增排序样本按价格降序、编号升序注入，独立库实查 45、25、0，排序字段仍须符合允许清单 |
| 门面 | ApplicationFacade | GUI 提交用例，当前账号由应用层提供，避免页面自行访问数据库 |
| 建造者 | ItemForm.Builder、ItemQuery.Builder、StatQuery.Builder | 组合可选筛选条件和表单参数，构造时集中校验 |
| 观察者 | DealConfirmedEvent、SyncDealEventPublisher、CreditScoreListener、DealAuditListener | 通过同一连接依次更新信用与业务审计。监听器失败抛回原事务并触发回滚 |
| 公共组件 | Ui.Grid、Ui.Pager、Ui.form、Desktop.run、ReportPage、StatReportCsv、CsvExporter | 大厅与后台共用列表，个人与平台共用报表，统一事件调度和 CSV 转义 |

架构与成交事件时序见源码中的 `docs/design/iteration34/desktop-integration.md`。旧图册按原始阶段保留。
