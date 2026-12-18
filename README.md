# 低碳校园资源循环流转桌面系统

> `0.4.0-SNAPSHOT` · [新版 Swing 界面与复测](docs/final/swing.md) · [图文操作指南](文本文档/07_桌面界面设计与操作指南.docx) · [运行与部署](docs/final/README.md) · [35 项验收清单](docs/final/acceptance.md) · [测试与覆盖率](docs/final/testing.md) · [截图](docs/final/screens.md) · [成员三总结与跨模块评审](docs/final/review.md) · [提交记录](docs/final/history.md)。原[迭代四测试报告](文本文档/06_迭代4_系统测试报告.docx)保留当时基线。

学生可以发布闲置物品，按分类、价格和交易方式查找物品，发起意向并在成交后互相评价。管理员可以维护分类和账号，处理违规物品，查看平台统计与操作日志。系统使用 Swing 和本地 SQLite 数据库。

![物品大厅实机截图](docs/final/screens/1366x768/03-物品大厅.png)

物品大厅默认以卡片展示。点插画或标题进入详情，点心形图标收藏。需要逐列比较时，可切换到紧凑列表。账号菜单在左下角，管理员通过“后台管理”切换工作区。

## 启动桌面应用

构建需要 JDK 17 或更高版本和 Maven 3.6.3 或更高版本。先用 `mvn -version` 检查 Maven 使用的 JDK，再在项目根目录执行以下命令。

```powershell
mvn package
java -jar target/low-carbon-system.jar
```

Windows 用户构建后也可双击 [run-desktop.cmd](run-desktop.cmd)。程序首次运行时在工作目录创建 `data/campus.db`。已有 V1 数据库会升级至 V2，升级前请先备份。独立演示库、示例账号和操作步骤见[运行与演示说明](docs/development/iteration34-member3-delivery.md)。

## 迭代三系统设计

[系统设计说明书](文本文档/05_迭代3_系统设计说明书.docx)按业务流程介绍界面、应用接口、事务与数据规则。附录 A 对照本轮 13 项需求列出操作路径和预期结果。

| 阅读主题 | 对应资料 |
| --- | --- |
| 页面导航、成交时序、会话切换与报表导出 | [桌面交互与应用集成](docs/design/iteration34/desktop-integration.md) |
| 领域关系、数据库升级与状态变化 | [设计图册](docs/design/iteration34/README.md)、[数据层交接](docs/development/iteration34-data-handoff.md) |
| 七类服务、应用门面与跨层测试 | [成员二迭代三交付说明](docs/development/iteration3-member2-completion.md) |
| 十个数据访问接口与实体字段 | [DAO 方法清单](docs/design/iteration34/dao-api.md)、[实体字段](docs/design/iteration34/entity-fields.md) |
| 可执行 JAR、演示步骤与测试记录 | [成员三交付说明](docs/development/iteration34-member3-delivery.md) |

## 迭代四 重构、系统测试与交付（成员二）

- 代码走查形成坏味道清单 11 条并逐条处理：散弹式修改、重复的管理员用例骨架、依恋情结、魔法值、重复区间校验、内联全限定名、未使用字段、格式损坏、数据泥团、重复查询、事务并发缺陷。见 [重构说明](docs/development/iteration4-member2-refactoring.md)。
- 新增 `service/support/Limits`（边界常量集中）与 `Guards.requireRange`（区间校验统一）。
- 新增 `service/impl/AdminGuard`：把“门面守卫 → 事务 → 事务内复核”收敛为模板方法，9 处重复骨架降为 1 处。
- 新增 `service/factory/ServiceComposition` 作为唯一装配点，`ServiceFactory` 与 `ServiceBundle` 只做转发，消除两套装配。
- 新增 `service/event` 事件包（观察者）：成交结算只发布 `DealConfirmedEvent`，信用分与审计改为 `CreditScoreListener`、`DealAuditListener` 响应，新增联动不必改结算代码。
- `TxSupport` 改用 `BEGIN IMMEDIATE` 开启写事务，修复并发成交/评价时的锁升级失败（系统测试发现）。
- 新增系统测试 15 项：端到端场景 6、角色权限矩阵 5（覆盖 11 条管理员用例 × 3 角色）、并发不变量 3、性能基线 1。见 [系统测试报告](docs/development/iteration4-system-test-report.md)。
- 原迭代四基线共 333 项常规测试。2026-12-14 交付复测共 348 项，另有 3 项独立性能测试。接口增量见[变更记录](docs/design/iteration34/interface-changes.md)。
- `maven-shade-plugin` 在打包阶段合入 SQLite JDBC、FlatLaf 和界面资源，写入 `Main-Class: com.campus.recycle.Main`，产物为 `target/low-carbon-system.jar`。

## 测试

在项目根目录运行 `mvn test`。若使用项目内的依赖缓存，可运行 `mvn "-Dmaven.repo.local=.mvn-cache" test`。首次构建由 Maven 下载依赖。

`DesktopWorkflowTest` 的六项窗口测试需要图形桌面，另有两项输入校验测试。测试报告保存在 `target/surefire-reports/`，可按测试类查看执行和跳过情况。

性能基线用例默认不进入常规测试集，需要出数据时单独执行：

```powershell
mvn test -Dtest=PerformanceBaselineTest -Dexcluded.groups=none
```

## 项目目录

| 目录 | 内容 |
| --- | --- |
| [Main.java](src/main/java/com/campus/recycle/Main.java)、[ui](src/main/java/com/campus/recycle/ui) | 启动入口、窗口、页面和通用组件 |
| [application](src/main/java/com/campus/recycle/application)、[service](src/main/java/com/campus/recycle/service) | 用例入口、服务装配、会话与业务规则 |
| [entity](src/main/java/com/campus/recycle/entity)、[strategy](src/main/java/com/campus/recycle/strategy) | 表单、查询条件、实体、排序与信用策略 |
| [dao](src/main/java/com/campus/recycle/dao)、[util](src/main/java/com/campus/recycle/util)、[exception](src/main/java/com/campus/recycle/exception) | 数据访问、数据库初始化、文件工具与异常 |
| [初始化脚本](初始化脚本)、[升级脚本](src/main/resources/sql) | 建表、初始数据和 V2 迁移 |
| [测试源码](src/test/java/com/campus/recycle) | 单元测试、SQLite 集成测试与桌面交互测试 |
| [文本文档](文本文档)、[设计图](设计图)、[设计资料](docs/design)、[开发记录](docs/development) | 需求、分工、历版说明书、图册与交接记录 |

## 迭代二进度与历史交付

- 已完成模块一：Maven 数据层工程骨架、SQLite 连接与安全初始化、数据访问异常和 12 项 JUnit 测试。
- 已完成模块二：用户实体与角色、分页结果、公共 DAO、用户 DAO 与工厂、口令工具。
- 已完成模块三：分类与物品实体、DAO、分页组合筛选、排序策略和事务支持。
- 已完成模块四：收藏实体、幂等添加/取消、是否收藏、分页列表及事务支持。
- 已完成模块五：流转实体、状态条件更新、取消原因、双方历史与分页、成交数据事务支持。
- 已完成模块六：评价实体、唯一约束防重复、收到评价列表/分页/平均分及信用更新事务支持。
- 已完成模块七：分类/月度/状态统计、个人与日期范围、平台概览。
- 已完成模块八：操作日志追加、最近记录、编号查询、用户/动作筛选分页及事务支持。
- 已完成数据层本机验收：跨 DAO 提交、回滚与一万条物品检索验证，当时共 182 项测试。
- 已完成模块九：无凭据的不可变 SessionUser、业务错误码与异常、字段校验异常；新增 18 项测试。
- 已完成模块十：系统配置按键与全部读取、不可变快照、外部事务支持；新增 20 项测试。
- 已完成模块十一：通用 UTF-8 BOM CSV 导出、文本转义、数字列、流式输出与失败清理；新增 16 项测试。
- 已完成模块十二：JDK 运行日志、按天追加、七天清理、DEBUG 开关与安全异常栈；新增 17 项，该阶段共 253 项测试，package 通过。
- 已完成模块十三：同步迭代二类图、六张接入时序图、状态图及九 DAO 的完整接口清单，入口见 [迭代二设计图册](docs/design/iteration2/README.md)。
- 已完成模块十四：整理独立的 [迭代二系统设计说明书](文本文档/04_迭代2_系统设计说明书.docx)，涵盖当前实现、事务与接入边界及全部 DAO 签名。
- 成员一范围已完成本机验收：数据层、公共工具与配套设计交接，见 [成员一交付与验收清单](docs/development/iteration2-member1-completion.md)。2026年11月21日重新执行 253 项测试及 package，全部通过。
- 已完成成员二迭代二业务层：UserService、ItemService、FlowService、ReviewService、StatService、AdminService 六个服务及工厂、会话快照与统一事务模板；新增 24 项业务层测试，全量共 277 项测试通过，package 成功。见 [成员二业务层交付说明](docs/development/iteration2-member2-completion.md)。随后由成员三负责界面集成。

完整核对结果、事务模板更正及成员交接清单见 [数据层验收与交接记录](docs/development/iteration2-data-acceptance.md)。

详细接口和验收说明见 [数据库基础模块说明](docs/development/iteration2-module1.md)、
[用户数据模块说明](docs/development/iteration2-module2.md)、
[分类与物品模块说明](docs/development/iteration2-module3.md)、
[收藏模块说明](docs/development/iteration2-module4.md)、
[流转模块说明](docs/development/iteration2-module5.md)、
[评价模块说明](docs/development/iteration2-module6.md)、
[统计模块说明](docs/development/iteration2-module7.md) 和
[操作日志模块说明](docs/development/iteration2-module8.md)。

公共业务对象见 [会话快照与业务异常说明](docs/development/iteration2-module9.md)。
配置读取见 [系统配置模块说明](docs/development/iteration2-module10.md)。
文件导出见 [CSV 导出工具说明](docs/development/iteration2-module11.md)。
运行日志见 [运行日志模块说明](docs/development/iteration2-module12.md)。
设计同步见 [模块十三说明](docs/development/iteration2-module13.md)。
Word 设计说明书及验证见 [模块十四说明](docs/development/iteration2-module14.md)。
Git 按每两个模块一次本地提交管理，见 [Git 检查点记录](docs/development/git-checkpoints.md)。
