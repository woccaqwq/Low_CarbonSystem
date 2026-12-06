# 成员二迭代三交付说明（业务接口补齐、应用层集成与集成测试）

交付日期：2026-12-06。实现人：刘高杰（成员 2，业务逻辑与测试负责人）。
基线：成员一 `feature/iteration3-4-data` 已合入 `main`（数据层 301 项测试通过）。
本轮分支：`feature/iteration3-service`。

## 1. 交付范围

迭代三的组内任务是"GUI 交互、系统集成"。成员二承担其中与业务层相关的部分：

1. 补齐成员三反馈中阻塞界面开发的 11 个业务接口缺口（见第 2 节逐项对照）。
2. 新增应用层 `application` 包：`ServiceBundle` 装配 + `ApplicationFacade` 用例门面，界面只依赖门面即可完成全部用例。
3. 编写跨层集成测试：完整业务闭环、会话隔离与越权拦截、事务原子性与幂等守卫、新增接口行为。
4. 同步交付文档与 README，说明界面接入方式与遗留事项。

未在本轮交付（属迭代四）：重构说明、系统测试报告、可执行 Jar 与部署说明。GUI 界面本体属成员三范围。

## 2. 成员三反馈逐项处理

| 功能 | 反馈情况 | 本次处理 | 接口位置 | 验证 |
| --- | --- | --- | --- | --- |
| 分类选择 | DAO 支持查询可用分类，Service 无接口 | 新增 `CategoryService.listEnabled()` | `service/CategoryService` | `Iteration3ServiceApiIntegrationTest#categorySelectionFollowsAvailability` |
| 我的收藏 | DAO 支持分页查询，Service 只有增删 | 新增 `ItemService.listFavorites(userId, pageNo, pageSize)` | `service/ItemService` | `#favoriteListAndStateAreQueryable` |
| 收藏状态 | DAO 可判断，Service 未暴露 | 新增 `ItemService.isFavorite(itemId, userId)` | `service/ItemService` | 同上 |
| 违规下架 | 仍用旧版状态更新 | `AdminService.offlineIllegalItem` 改为 `ItemDao.offlineWithReason`，状态与原因同事务写入 | `service/impl/AdminServiceImpl` | `ResourceCirculationIntegrationTest#adminOfflineWritesReasonVisibleOnlyToOwner` |
| 查看下架原因 | DAO 有所有者限定查询，Service 未接入 | 新增 `ItemService.offlineReason(itemId, ownerId)` | `service/ItemService` | 同上 |
| 分类维护 | DAO 支持增改删启停，AdminService 无业务 | 新增 `CategoryService`（`listAll/create/update/setEnabled/delete`），管理员角色事务内复核，维护动作写操作日志 | `service/CategoryService` | `#categoryMaintenanceCoversCrudRules` |
| 个人统计 | DAO 支持个人范围，StatService 只有平台报表 | 新增 `StatService.buildPersonalReport(userId, from, to)`，与平台报表共用组装逻辑 | `service/StatService` | `#personalReportIsScopedToOwner` |
| 活跃用户排行 | 无 Service 也无专用 DAO | 新增 `ActivityRankDao` + `ActiveUserStat` + `StatService.topActiveUsers(limit, admin)` | `dao/ActivityRankDao`、`service/StatService` | `#activeUserRankingWeightsDeals` |
| 日志查询权限 | `recentLogs()` 无管理员复核 | 新增 `recentLogs(int, SessionUser)`，事务内复核角色；旧签名标记废弃 | `service/AdminService` | `SessionIsolationIntegrationTest#deniesStudentAdminEndpoints` |
| 用户查询权限 | `pageUsers()` 无管理员复核 | 新增 `pageUsers(keyword, pageNo, pageSize, SessionUser)`，事务内复核角色；旧签名标记废弃 | `service/UserService` | 同上 |
| 信用分快照刷新 | `SessionUser` 不可变 | 新增 `ApplicationFacade.refreshCurrentUser()`，重读账号并替换会话；账号禁用时自动登出 | `application/ApplicationFacade` | `SessionIsolationIntegrationTest#refreshClearsSessionWhenAccountDisabled`、`ResourceCirculationIntegrationTest` |

> 说明：成员一的分类启停、下架原因、版本化升级已在数据层完成；本次把这些能力真正接入业务层，并对"界面直接传 userId / SessionUser"的旧用法统一改为会话取值。

## 3. 新增与变更的 Service 接口

```java
// 分类业务（新增）
public interface CategoryService {
    List<Category> listEnabled();
    List<Category> listAll(SessionUser admin) throws BusinessException;
    int create(String name, Integer parentId, int sortNo, SessionUser admin) throws BusinessException;
    void update(int categoryId, String name, Integer parentId, int sortNo, SessionUser admin) throws BusinessException;
    void setEnabled(int categoryId, boolean enabled, SessionUser admin) throws BusinessException;
    void delete(int categoryId, SessionUser admin) throws BusinessException;
}

// 物品业务（追加，保持已有方法不变）
PageResult<Favorite> listFavorites(int userId, int pageNo, int pageSize);
boolean isFavorite(int itemId, int userId);
Optional<String> offlineReason(int itemId, int ownerId);

// 统计业务（追加）
StatReport buildPersonalReport(int userId, LocalDate from, LocalDate to) throws BusinessException;
List<ActiveUserStat> topActiveUsers(int limit, SessionUser admin) throws BusinessException;

// 权限补齐（追加，旧签名 @Deprecated(forRemoval = true)，行为不变）
PageResult<User> pageUsers(String keyword, int pageNo, int pageSize, SessionUser admin);
List<OperationLog> recentLogs(int limit, SessionUser admin);
```

新增错误码：`CATEGORY_NAME_DUPLICATED`（同级重名）、`CATEGORY_IN_USE`（分类仍被物品引用）。
新增日志动作：`CATEGORY_CREATE`、`CATEGORY_UPDATE`、`CATEGORY_TOGGLE`、`CATEGORY_DELETE`。
均为追加，不改变已有常量名称与顺序。

## 4. 应用层与界面接入

```java
// 组装（进程内一次）
ApplicationFacade facade = ApplicationFacade.createDefault();

// 登录与快照
SessionUser me = facade.login("student01", "abc12345");
facade.refreshCurrentUser();          // 成交/评价后刷新信用分
facade.logout();

// 分类与发布
List<Category> categories = facade.enabledCategories();
int itemId = facade.publishItem(ItemForm.builder().title("软件构造教材")
        .categoryId(categories.get(0).getCategoryId()).price(25)
        .tradeType(TradeType.SALE).build());

// 检索、收藏与状态
PageResult<Item> page = facade.searchItems(ItemQuery.builder().keyword("教材").build());
facade.favorite(itemId);
boolean favorited = facade.isFavorite(itemId);
PageResult<Favorite> myFavorites = facade.myFavorites(1, 20);

// 流转与评价
int flowId = facade.requestFlow(itemId, "想要");
facade.confirmDeal(flowId);               // 卖家
facade.submitReview(flowId, 5, "很好");    // 买家

// 统计与管理
StatReport mine = facade.myReport(null, null);
StatReport platform = facade.platformReport(null, null);   // 管理员
Path csv = facade.exportReport(mine, Path.of("reports/mine.csv"));
List<ActiveUserStat> ranking = facade.topActiveUsers(10);  // 管理员
facade.offlineIllegalItem(itemId, "违规信息");              // 管理员
```

要点：

- 门面所有需要身份的用例都从 `SessionManager` 取当前会话，**界面不再需要也不应该传 userId / SessionUser**；越权在结构上不可能发生。
- 分类维护、平台报表、用户分页、日志、排行榜、违规下架、账号启停都会在门面快速失败 + 事务内二次复核。
- `ServiceBundle` 同时暴露只读 DAO（`users()`、`categories()`、`favorites()`），供界面需要直接查询列表的场景使用；默认装配与 `ServiceFactory` 单例一致。
- 集成测试通过 `ServiceBundle.forDatabase(DBUtil)` 装配同一套服务到临时库，界面无需为测试改造。

## 5. 集成测试

新增 `src/test/java/com/campus/recycle/integration/`，全部使用真实 SQLite 文件、真实 DAO 与 Service，不使用内存桩：

| 测试类 | 用例数 | 覆盖内容 |
| --- | --- | --- |
| `ResourceCirculationIntegrationTest` | 2 | 注册→发布→检索→收藏→意向→成交→评价→个人/平台统计→CSV 导出→排行榜→审计日志；管理员违规下架与原因可见范围 |
| `SessionIsolationIntegrationTest` | 5 | 未登录调用全部拒绝；学生调用管理员用例拒绝；收藏/意向/统计身份取自会话；管理员快照过期即失效；账号禁用后刷新清空会话 |
| `Iteration3ServiceApiIntegrationTest` | 5 | 分类可选列表与父级停用级联、分类增改删启停与重名/引用保护、收藏列表与状态、个人统计口径、活跃排行权重与管理员限定 |
| `DealConsistencyIntegrationTest` | 3 | 重复确认成交不二次加分、重复评价与超期评价拒绝、成交末端写入失败时四张表整体回滚 |

## 6. 验证结果

| 检查 | 结果 |
| --- | --- |
| `mvn -B test` | 316 项测试，失败 0、错误 0、跳过 0（成员一 301 + 成员二新增 15） |
| `mvn -B package` | BUILD SUCCESS |
| 新增生产类 | `application/ApplicationFacade`、`application/ServiceBundle`、`service/CategoryService(+Impl)`、`dao/ActivityRankDao(+Impl)`、`entity/ActiveUserStat`、`service/impl/AdminVerifier`、`service/support/{Guards,AuditLog,LogAction}`、`entity/PageSpec`、`strategy/{CreditPolicy,StarCreditPolicy}` |
| 变更范围 | 六个既有 Service 实现内部整理与接口追加；未修改表结构、SQL 脚本、成员一 DAO 签名 |

## 7. 遗留与协作事项

1. **活跃用户排行口径**：本实现按"成交参与数 × 2 + 发布物品数"排序，只统计已启用学生账号。若课程报告需要另一种口径（如仅按成交数或信用分），只需替换 `ActivityRankDaoImpl` 的排序表达式。
2. **`offlineWithReason` 的语义**：管理员重复下架同一物品会覆盖原因；已成交物品由业务层先判 `FLOW_STATUS_ILLEGAL`，不会进入 SQL。
3. **分页夹取**：`PageSpec` 统一把页码夹到 ≥1、每页条数夹到 10–100，界面传越界值不会抛异常，但也不会按传入值生效。
4. **旧重载**：`UserService.pageUsers(String,int,int)` 与 `AdminService.recentLogs(int)` 保留兼容但已标记 `@Deprecated(forRemoval = true)`，界面请改用带 `SessionUser` 的重载。
5. **GUI 本体**：界面、启动入口、可执行 Jar 与双击运行仍属成员三；本轮只保证业务接口齐备、可被直接调用。
6. **集成阶段修复的稳定性缺陷**：全量测试时 `DBUtilTest#initializesOnlyOnceWhenThreadsOpenSameFile` 偶发 `SQLITE_CANTOPEN unable to open database file`（Windows 下文件句柄/病毒扫描瞬时占用）。已为 `DBUtil` 的打开步骤增加"仅对瞬时 CANTOPEN 重试 2 次、每次 50ms"的防御性处理，确定性错误仍立即上抛；`DBUtilTest` 24 项保持通过。该改动位于成员一的数据层工具类，请成员一在下次合并时确认。
