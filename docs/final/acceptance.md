# 最终需求验收清单

**第 20 组 · 2026-12-14 · 0.4.0-SNAPSHOT**

以迭代一需求规格说明书第 4、5 章和 BR-01 至 BR-06 为准。“通过”指列出的主路径已由本轮测试或代码走查支持。“待确认”涉及参数或环境，“部分”表示仍有条件未证明。测试类均位于 `src/test/java/com/campus/recycle`，详见[实测报告](testing.md)。窗口操作由 JUnit 驱动真实 Swing 组件，另行检查渲染结果。

## 功能需求

| 编号 | 优先级与需求 | 判定 | 主要证据与边界 |
| --- | --- | --- | --- |
| FR-01 | P0 注册 | 通过 | UserServiceTest 校验重复用户名和弱口令，DesktopWorkflowTest 注册两个学生后登录 |
| FR-02 | P0 登录 | 通过 | UserServiceTest、FinalDeliveryTest 验证错误口令、未知及停用账号的统一提示。事务中复查状态及口令，写登录时间 |
| FR-03 | P0 角色权限 | 通过 | AccessControlMatrixTest 检查三类身份和 11 条后台用例。旧管理员降级后平台统计和旧报表导出被拒。历史内部入口另列评审 |
| FR-04 | P0 输入校验 | 通过 | ItemForm 与表单双重校验，ItemQueryTest 检查非法区间与排序输入。窗口拒绝售卖零价后保留输入。文本查询使用绑定参数 |
| FR-05 | P0 发布物品 | 通过 | ItemServiceTest 验证标题 1–60、描述 1000、标签 200、金额精度、二级分类与同标题限制。ConcurrencyInvariantTest 核对并发只写一项物品和一条发布日志 |
| FR-06 | P0 编辑及下架 | 通过 | 只允许持有人修改，已流转禁止编辑。允许保留停用原分类。下架后大厅不展示，个人记录保留 |
| FR-07 | P0 检索筛选 | 通过 | ItemQueryTest、ItemDaoImplTest、PerformanceBaselineTest 覆盖关键词、组合条件、分页和排序。大厅提供在架和已流转筛选 |
| FR-08 | P1 收藏 | 通过 | ItemServiceTest、ConcurrencyInvariantTest 检查取消和并发幂等，桌面核验收藏列表 |
| FR-09 | P0 发起意向 | 通过 | FlowServiceTest 和窗口路径核对非本人、在架、无重复待确认记录。留言选填 |
| FR-10 | P0 流转管理 | 通过 | FlowRecordTest、FlowServiceTest、DesktopWorkflowTest 核对状态转换，取消原因必填、空白拦截、上限 200 码点 |
| FR-11 | P0 成交事务 | 通过 | DealConsistencyIntegrationTest、ConcurrencyInvariantTest 核对唯一成交、取消其余、监听器写入和事务回滚 |
| FR-12 | P1 历史查询 | 通过 | FlowRecordDaoImplTest 和 FlowPage 提供方向与状态筛选。SQLite 持久化，重启抽查使用昵称标记，未单独重放每种历史记录 |
| FR-13 | P0 互评 | 通过 | ReviewServiceTest、FinalDeliveryTest 核对双方各一次、星级和内容、禁用与成交后 7 天截止，桌面完成双向评价 |
| FR-14 | P1 信用分 | 通过 | ReviewServiceTest、UserDaoImplTest、EndToEndScenarioTest 检查分值、上下界与成交联动。桌面核对 100 → 103，详情显示信用 |
| FR-15 | P0 流转统计 | 通过 | StatDaoImplTest、FinalDeliveryTest 覆盖分类、月份、平台用户、个人范围及跨年总数。发布月与成交月分别统计 |
| FR-16 | P1 减排及节约金额 | 待确认 | 支持两个可配置系数。测试中修改为 3.5 kg 和 8.25 元后，单件报表与 CSV 符合预期。默认减排 2.4 kg，金额未设，须全组确认用途和数值 |
| FR-17 | P0 CSV | 待实机 | 已实际从文件选择器导出，验证 UTF-8 BOM、三列、中文、月份和可求和数值。Excel 启动失败，尚未证明双击显示和表格公式效果 |
| FR-18 | P0 用户管理 | 通过 | StatAndAdminServiceTest、AccessControlMatrixTest、DesktopWorkflowTest 验证分页、启停和管理员自保护 |
| FR-19 | P0 违规下架 | 通过 | ItemModerationDaoTest、管理员窗口、系统测试核对原因保存、下架后状态、发布人可见和 ADMIN_OFFLINE 日志 |
| FR-20 | P1 分类 | 通过 | CategoryDaoImplTest、StatAndAdminServiceTest 与窗口流程覆盖新增、排序、重命名、停用、引用保护、父子联动 |
| FR-21 | P1 平台统计 | 通过 | FinalDeliveryTest 验证授权、日期边界、单边日期、累计排行、零活动学生。排行与报表分别查询，使用相同日期 |
| FR-22 | P0 Swing | 通过 | 两种窗口尺寸的真实页面、后台任务、表格、表单、滚动、快捷键、提示与导出。见[截图](screens.md)，未更改显示器物理模式 |
| FR-23 | P2 备份恢复 | 本轮不做 | 可离线复制数据目录，未实现程序内备份恢复 |
| FR-24 | P2 关键日志 | 通过 | 业务审计与业务写入共用事务，后台管理员查询。文件运行日志单独记录技术异常 |
| FR-25 | P2 图片 | 本轮不做 | 未提供图片存储和缩略图 |
| FR-26 | P2 交互改进 | 部分 | Ctrl+F、F5、空列表和后台处理提示已保留。未记住用户名，未新增百分比进度条 |
| FR-27 | P2 推荐 | 本轮不做 | 未实现历史共现推荐 |

## 非功能需求

| 编号 | 需求 | 判定 | 验证依据与边界 |
| --- | --- | --- | --- |
| NFR-01 | 性能 | 通过 | 万条检索加深分页、平台报表、新 JVM 到可操作登录页均低于 1、2、5 秒。启动不包含用户输入口令和进入大厅的时间 |
| NFR-02 | 易部署 | 部分 | 单 JAR 包含驱动与脚本。Java 17 命令行、Windows 脚本、首次 V2 建库和重启通过。未在一台全新的无数据库机器上检查扩展名关联双击 |
| NFR-03 | 安全 | 通过 | PBKDF2 加盐，数据值参数绑定，动态排序按允许字段检查。权限矩阵、禁用与降级、日志脱敏、导出隔离均有证据。结论限正式桌面调用路径 |
| NFR-04 | 可维护性 | 部分 | 分层走查和 Java 语法树长度检查通过。未对重复块上限和全部关键 JavaDoc 做 IDEA 全项目检查 |
| NFR-05 | 可靠性 | 部分 | 成交回滚、并发、非法输入、数据库路径不可用、日志目录不可用和导出目标已存在均已检查。未模拟整个磁盘只读或写满 |
| NFR-06 | 兼容性 | 部分 | Windows 11、Java 17 运行与 JDK 26 按 release 17 编译，两种窗口尺寸均已检查。Windows 10、物理分辨率切换及不同系统缩放未复验 |
| NFR-07 | 可测试性 | 通过 | 业务服务和 DAO 可独立注入临时库，测试与用户数据隔离，数据库路径可配置，核心业务单测行覆盖率超过 60% |
| NFR-08 | 可扩展性 | 部分 | ItemQuery 接受 SortStrategy，排序策略可注入且校验字段。交易方式仍受枚举和数据库约束，新增统计维度仍需更新查询、报表和展示，尚未证明仅增加配置即可完成 |

## 送审前的具体检查

- 在目标电脑解压并双击启动，用两名学生完成一轮交易。记录系统版本、显示缩放、导出目录和实际结果。
- 用 Excel 或 WPS 双击新导出的 CSV，核对中文列头。用 `=SUMIFS(B:B,A:A,"成交记录数",C:C,"月份：*")` 对月度成交求和，与概览成交记录数比较。未执行前保留 FR-17 待验标记。
- 全组核对金额口径、对外接口和代码贡献认定，按课程要求补充评审结果。历史资料里没有的签字和会议结论未代填。
