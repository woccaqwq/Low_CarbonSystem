# 迭代三四接口变更与交接

## 数据库 V2 与基础接口

V2 为九个基础 DAO 增加四对方法，分别用于可选分类、分类启停、违规下架和所有者查询。基础接口共 120 个方法。业务层集成后，活跃排行另增一对查询方法。

| 变更 | 当前契约 | 接入影响 |
| --- | --- | --- |
| 分类字段 | Category.enabled 默认 true | 维护界面显示启停，普通字段更新保留标志 |
| 可选分类 | findEnabled() / findEnabled(conn) | 发布选项排除停用分类和停用父类下的子类 |
| 分类启停 | updateEnabled(id,boolean) / updateEnabled(conn,id,boolean) | Service 校验管理员、检查行数、同事务写日志 |
| 分类删除 | 原 deleteById 签名保留，引用物品时拒绝 | 改变旧版 ON DELETE SET NULL 的可观察行为，旧用例已按 FR-20 调整 |
| 原因写入 | offlineWithReason(itemId,reason) 及连接重载 | 替换管理员下架路径的普通 updateStatus；原子写状态与原因 |
| 所有者查询 | findOfflineReasonForOwner(itemId,ownerId) 及连接重载 | 身份取自可信会话，不公开日志或公共 Item 的新字段 |
| 版本升级 | user_version 1 -> 2 | 原 SQL 冻结，新增升级资源；旧数据不清空，失败回滚 |

完整方法见 [DAO 清单](dao-api.md)，字段见 [实体清单](entity-fields.md)，迁移、授权、兼容性边界见 [成员一交接](../../development/iteration34-data-handoff.md)。

Connection 重载不管理外部连接生命周期；技术错误保留 DataAccessException。updateStatus 离开 OFF_SHELF 清理当前原因；日志保留历史审计。insert 仍返回主键而不回填对象，Optional 与 PageResult 等原约定不变。

## 应用层与桌面端

| 用途 | 应用接口 | 数据与权限 |
| --- | --- | --- |
| 发布与维护分类 | `enabledCategories`、`allCategories` | 发布表单选用可用的二级分类，后台保留停用项。 |
| 收藏与下架原因 | `myFavorites`、`isFavorite`、`myOfflineReason` | 门面从当前会话读取用户编号。 |
| 个人与平台统计 | `myReport`、`platformReport` | 个人范围按发布人和流转参与人限定，平台范围供管理员使用。 |
| 活跃排行 | `topActiveUsers` | 管理员查询启用的学生，使用 `ActivityRankDao.findTopActive` 的连接重载。 |
| 账号与日志 | `pageUsers`、`recentLogs` | 门面调用带会话的服务方法，服务重新核对管理员身份。 |
| 导出明细 | `exportReport` | 复用已生成的报表，三列表头沿用原格式，概览后追加分类和月度数据。 |

服务签名与集成测试见[业务层交付说明](../../development/iteration3-member2-completion.md)。调用先后顺序与界面刷新方式见[桌面交互与应用集成](desktop-integration.md)。

## 2026-12-14 本地交付增量

保留已有调用签名。10 个 DAO 共 125 个声明，7 个服务接口共 39 个声明，计入重载及兼容入口。外部实现这些接口的项目或测试替身须同步实现新增方法。

| 层次 | 新入口或增量 | 目的 |
| --- | --- | --- |
| ItemDao | `publishedRecently(Connection, int, String)` | 持有写事务后核对同一发布人近 60 秒的同名物品 |
| StatDao | `activityYears(Connection, StatQuery)` | 汇总匹配物品和流转年份，补齐跨年月份 |
| ActivityRankDao | `findTopActive(Connection, int, LocalDate, LocalDate)` | 在同一授权连接中查询日期范围排行 |
| StatService | `buildPlatformReport(from, to, admin)`、`topActiveUsers(limit, from, to, admin)` | 事务中用 AdminGuard 复核权限。原无身份的 buildReport 仅供内部兼容 |
| ApplicationFacade | `topActiveUsers(limit, from, to)` | 按当前账号执行，空日期保留累计排行。旧报表授权在登出、换号和角色变动时清空 |
| StatReport | 新构造重载、`getSavingsPerItem()`、`getEstimatedSavings()` | 保留旧构造，未设折算系数时显式缺省 |
