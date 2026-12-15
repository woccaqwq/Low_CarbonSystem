# 成员二迭代四系统测试报告

> 保留原迭代四的 333 项常规和 1 项性能基线。2026-12-14 的[交付复测](../final/testing.md)统计 348 项常规和 3 项独立性能用例，使用另一次构建、独立数据库及新测量口径。

编写人：刘高杰（成员 2，业务逻辑与测试负责人）
测试日期：2026-12-06；2026-12-07 合并成员三界面代码后复测
被测版本：`0.4.0-SNAPSHOT`（分支 `feature/iteration4-refactor`，产物 `target/low-carbon-system.jar`）

## 1. 测试目标

验证迭代三补齐的业务接口、迭代四的重构结果在**真实数据库、真实事务、真实并发**下仍然满足业务规则，重点回答四个问题：

1. 完整业务流程能否从注册一路跑到统计导出，且各层数据一致？
2. 权限边界是否**没有遗漏入口**（不是抽查几个接口）？
3. 同一业务动作被并发触发时，状态、信用分、审计日志会不会重复？
4. 重构是否引入性能退化，数据量增长到五千条后是否仍在可接受区间？

## 2. 测试环境

| 项 | 配置 |
| --- | --- |
| 操作系统 | Windows 10.0.26300（64 位） |
| JDK | Oracle JDK 25.0.1（`maven.compiler.release=17`，产物按 Java 17 编译） |
| 构建工具 | Apache Maven 3.9.4 |
| 数据库 | SQLite，`org.xerial:sqlite-jdbc:3.47.1.0`，每用例独立临时库文件 |
| 测试框架 | JUnit 5.11.4 + Maven Surefire 3.2.5 |
| 测试数据 | 每用例 `@TempDir` 独立库，`@BeforeEach` 清空业务表，保留表结构与系统配置 |

不使用内存桩：所有用例经 `ServiceBundle.forDatabase(DBUtil)` 装配真实 DAO、Service 与 `ApplicationFacade`，按界面调用姿势驱动。

## 3. 测试分层与规模

| 层级 | 包 | 用例数 | 说明 |
| --- | --- | --- | --- |
| 数据层单元测试 | `dao.impl` | 151 | 成员一交付，九 DAO 增删改查、事务与约束 |
| 公共工具单元测试 | `util` | 72 | 连接、初始化、口令、CSV、日志 |
| 实体与枚举测试 | `entity` | 39 | 建造者、校验、分页对象 |
| 异常与错误码 | `exception` | 12 | 错误码唯一性与异常分类 |
| 数据层验收 | `acceptance` | 3 | 跨 DAO 提交、回滚、万条检索 |
| 业务层单元测试 | `service` | 24 | 成员二迭代二交付，六大 Service 规则 |
| 跨层集成测试 | `integration` | 15 | 成员二迭代三交付，闭环、隔离、事务原子性 |
| 桌面交互测试 | `ui` | 3 | 成员三交付，窗口流程与日期解析 |
| **系统测试（本轮新增）** | **`system`** | **14 + 1** | 端到端场景、权限矩阵、并发不变量；1 项性能基线按标签单独执行 |
| 合计（默认测试集） | — | **333** | 性能用例默认排除 |

## 4. 本轮新增用例明细

### 4.1 端到端业务场景（`EndToEndScenarioTest`，6 项）

| 用例 | 验证点 |
| --- | --- |
| `completeStudentJourneyKeepsReportsConsistent` | 注册→发布→关键词检索→收藏→意向→成交→双向评价→个人报表→平台报表→活跃排行→CSV 导出，逐环节核对数量与信用分（成交 +1、5 星评价 +2 后为 103） |
| `adminOfflineKeepsReasonVisibleOnlyToOwner` | 管理员违规下架后原因只对所有者可见，他人查询为空，审计日志含原因原文 |
| `categoryMaintenanceProtectsReferencedCategory` | 同级重名拒绝（`CATEGORY_NAME_DUPLICATED`）、空分类可删、被物品引用拒绝（`CATEGORY_IN_USE`）、停用后不出现在可选列表 |
| `disabledAccountLosesSessionOnRefresh` | 账号被禁用后刷新会话即清空，后续用例以 `PERMISSION_DENIED` 拒绝 |
| `cancelFlowKeepsTerminalStateAndAuditTrail` | 取消意向后双方均见 `CANCELLED`、物品回到在架、写入 `FLOW_CANCEL` 审计 |
| `reportSnapshotStaysStableAfterExport` | 已获取的报表快照不随后续写入变化（快照不可变） |

### 4.2 权限矩阵（`AccessControlMatrixTest`，5 项）

以"未登录 / 学生 / 管理员"三种身份遍历**同一张 11 条管理员用例表**（分类全量、新增、改名、启停、删除、用户分页、违规下架、账号启停、操作日志、活跃排行、平台报表）：

- 未登录：11/11 拒绝；
- 学生：11/11 拒绝，错误码统一为 `PERMISSION_DENIED`；
- 管理员：11/11 可执行；
- 额外两项：管理员被降级后、管理员账号被禁用后，即使会话快照仍是管理员，事务内复核也立即拒绝。

用例表新增管理员用例时同步补一行即可，避免"新加了管理员功能却忘了测越权"。

### 4.3 并发不变量（`ConcurrencyInvariantTest`，3 项）

8 线程同一时刻起跑（`CountDownLatch` 对齐）：

| 用例 | 不变量 |
| --- | --- |
| `concurrentConfirmDealSettlesExactlyOnce` | 仅 1 次确认成功；流转 `DEAL`、物品 `FLOWED`；双方信用各 +1；`FLOW_CONFIRM` 日志恰好 2 条 |
| `concurrentReviewWritesSingleRow` | 同一人同一流转只落 1 条评价；接收人信用只调整一次 |
| `concurrentFavoriteStaysIdempotent` | 8 次并发收藏全部成功且最终只有 1 行（幂等而非报错） |

### 4.4 性能基线（`PerformanceBaselineTest`，1 项，`@Tag("performance")`）

数据集：5000 条物品（其中 10% 属于另一分类），单机冷启动，取一次运行结果。

| 场景 | 耗时 |
| --- | --- |
| 标题关键词检索（第 1 页） | 21 ms |
| 无条件首页 | 12 ms |
| 深分页（第 100 页） | 16 ms |
| 分类筛选 | 10 ms |
| 平台报表（全量聚合） | 28 ms |
| 活跃用户排行 | 8 ms |

阈值断言：检索与深分页 < 3000 ms、报表 < 5000 ms、排行 < 3000 ms，用于识别数量级退化而非精确回归。原始数据由用例追加写入 `target/performance-baseline.txt`。

## 5. 执行结果

```
mvn -B package
Tests run: 333, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
jar: target/low-carbon-system.jar
```

性能用例单独执行：`mvn test -Dtest=PerformanceBaselineTest -Dexcluded.groups=none` → 1 项通过。

| 检查项 | 结果 |
| --- | --- |
| 默认测试集 | 333 项通过，失败 0、错误 0、跳过 0 |
| 性能基线 | 1 项通过，全部指标低于阈值一个数量级以上 |
| 打包 | BUILD SUCCESS，产出 0.4.0-SNAPSHOT jar |
| 回归 | 迭代三的 316 项与成员三的 3 项界面用例在重构后全部保持通过，无行为变化 |

## 6. 缺陷记录

| 编号 | 阶段 | 现象 | 根因 | 处理与验证 |
| --- | --- | --- | --- | --- |
| D1 | 迭代三 | `DBUtilTest#initializesOnlyOnceWhenThreadsOpenSameFile` 偶发 `SQLITE_CANTOPEN` | Windows 下文件句柄/杀毒瞬时占用 | `DBUtil` 打开步骤仅对该错误重试 2 次，确定性错误仍立即上抛；迭代三已修复并保持通过 |
| D2 | 迭代四 | 并发确认成交/评价时随机抛 `DataAccessException`（数据库被占用） | `TxSupport` 使用 JDBC 默认延迟事务，业务"先读后写"时多连接同时升级写锁，SQLite 直接返回 `SQLITE_BUSY` 且不进入 `busy_timeout` 等待 | 改为显式 `BEGIN IMMEDIATE` 取得写锁；并发三例由失败转为稳定通过，全量 333 项无回归 |

D2 是本轮系统测试**发现并修复**的真实缺陷：单元测试与串行集成测试都不会触发，只有并发用例才能暴露。

## 7. 需求覆盖情况

| 迭代要求 | 覆盖用例 |
| --- | --- |
| 用户注册、登录、口令与账号状态 | `service/UserServiceTest`、`EndToEndScenarioTest#disabledAccountLosesSessionOnRefresh` |
| 物品发布、检索、收藏、下架 | `EndToEndScenarioTest`（场景 1、2）、`Iteration3ServiceApiIntegrationTest` |
| 流转意向、成交、取消 | `EndToEndScenarioTest#cancelFlowKeepsTerminalStateAndAuditTrail`、`ConcurrencyInvariantTest` |
| 评价与信用分 | `EndToEndScenarioTest`（场景 1）、`DealConsistencyIntegrationTest` |
| 统计报表、排行与导出 | `EndToEndScenarioTest`（场景 1、6）、`PerformanceBaselineTest` |
| 管理员维护与权限 | `AccessControlMatrixTest`（11 用例 × 3 角色 + 2 失效场景） |
| 事务原子性与并发一致性 | `DealConsistencyIntegrationTest`、`ConcurrencyInvariantTest` |
| 数据层与表结构 | 成员一 151 项 DAO 测试 + 3 项验收 |

## 8. 未覆盖项与风险

1. **桌面覆盖勘误**。原 333 项包含 `DesktopWorkflowTest` 的两项真实窗口流程与一项日期校验。交付复测扩至 7 项，涉及两种窗口尺寸、表单纠错、会话切换、分页和 CSV。仍需实机办公软件验证和人工演示。
2. **并发模型**：并发用例模拟的是同进程多线程；多进程同时打开同一 SQLite 文件（同一台机器双击两次）未覆盖，当前设计假设单实例运行。
3. **性能数据**：单机冷启动、无磁盘缓存预热，数值只用于本项目回归对比，不能与其他机器或数据库横向比较。
4. **异常路径**：磁盘写满、数据库文件损坏等系统级故障未构造，相关分支以代码走查确认。
