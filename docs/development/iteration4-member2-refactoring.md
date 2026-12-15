# 成员二迭代四交付说明（代码走查、重构与设计模式落地）

> 以下为重构阶段历史记录。合并桌面及交付修改后的实测文件数、方法长度、覆盖率及接口数量见[交付复测](../final/testing.md)。

交付日期：2026-12-06。实现人：刘高杰（成员 2，业务逻辑与测试负责人）。
基线：`main` 分支 `80dbbe3`（PR #2 已合并，含迭代三业务层与应用层）。
本轮分支：`feature/iteration4-refactor`。

## 1. 交付范围

迭代四的组内任务是"重构、优化、打包交付、报告"。成员二承担与业务层相关、且不侵入成员三 GUI 与成员一数据层的部分：

1. 代码走查：逐类通读业务层与应用层，结合指标脚本形成坏味道清单（第 2 节）。
2. 函数级与类级重构：消除重复骨架、魔法值、内联全限定名、未使用字段、损坏格式与重复查询（第 3、4 节）。
3. 设计模式落地与复用优化：新增观察者（领域事件）解耦成交结算，统一装配点消除散弹式修改（第 5 节）。
4. 系统测试：端到端场景、权限矩阵、并发不变量、性能基线四类新增用例，形成测试报告（另见 `iteration4-system-test-report.md`）。
5. 回归验证与指标复核：全量 333 项测试通过，打包成功（第 6 节）。

未在本轮承担：GUI 本体、可执行 Jar 的 Main-Class 与部署说明（成员三）、DAO 与表结构变更（成员一）。

## 2. 代码走查与坏味道清单

走查方法：先按包通读（application → service.impl → service.support → service.event），再用指标脚本量化方法长度、重复模式与内联全限定名，避免"凭印象重构"。脚本仅本地保留，不随仓库分发。

| 编号 | 坏味道 | 位置（重构前） | 影响 | 处理 |
| --- | --- | --- | --- | --- |
| S1 | 散弹式修改 Shotgun Surgery | `ServiceBundle.forDatabase` 手写 9 个 DAO + 7 个 Service 构造；`ServiceFactory` 另有一套单例装配 | 新增一个 Service 要同时改两处，漏改即装配不一致 | 新增 `service/factory/ServiceComposition` 作为唯一装配点，两者只做转发 |
| S2 | 重复代码 Duplicated Code | "`requireAdmin` → 开事务 → `AdminVerifier.verify`" 在 4 个类共 9 处重复 | 权限口径与事务边界容易一处改、多处漏 | 新增 `service/impl/AdminGuard`（模板方法），9 处收敛为 1 处定义 |
| S3 | 依恋情结 Feature Envy | `DealSettlement` 直接调用 `UserDao.updateCreditScore` 与 `OperationLogDao.insert` | 结算逻辑与信用、审计耦合，加一项联动就要改结算代码 | 改为发布 `DealConfirmedEvent`，由 `CreditScoreListener`、`DealAuditListener` 响应（观察者） |
| S4 | 魔法值与基本类型偏执 | `200`/`500`/`20`/`1–5`/`1–50`/`1–1000`/`0–9999` 分散在 `FlowServiceImpl`、`ReviewServiceImpl`、`AdminServiceImpl`、`CategoryServiceImpl`、`StatServiceImpl` | 同一业务边界多处维护，改一处不改另一处即行为漂移 | 集中到 `service/support/Limits`，9 个常量统一命名 |
| S5 | 重复的条件判断 | 4 处形状相同的 `if (x < min \|\| x > max) throw new ValidationException` | 校验异常字段名与错误码容易写错 | 新增 `Guards.requireRange(value, min, max, field)` |
| S6 | 可读性坏味道（内联全限定名） | 9 处 `com.campus.recycle.exception.ValidationException`、`com.campus.recycle.entity.PageSpec`、`java.util.List.of()` 直接写在方法体里 | 行宽被撑爆，阅读时要在包名里找类名 | 统一改为 import；剩余 2 处为 javadoc `{@link}` 引用，保留可接受 |
| S7 | 死代码（未使用字段） | `UserServiceImpl.database` 只赋值从不读取 | 误导读者以为该类需要连接工厂 | 删除字段，构造参数仍保留给 `TxSupport` |
| S8 | 格式损坏 | `FlowServiceImpl` 的 `return null;        });`、`StatServiceImpl.readCoefficient` 签名与首行粘连 | 阅读时误判方法边界 | 修正缩进与换行 |
| S9 | 数据泥团 Data Clumps | 装配方法连续传递 8–9 个 DAO 参数 | 参数顺序错位编译器无法发现（同类型） | `ServiceComposition` 内用 `DaoSet` record 收拢为一组 |
| S10 | 重复查询 | `CategoryServiceImpl.update` 两次调用 `categories.findAll(connection)` 分别做子级判定与重名判定 | 一次更新读两遍全表 | 读取一次后作为参数传入两个判定 |
| S11 | 事务模式缺陷（并发） | `TxSupport` 依赖 JDBC 默认延迟事务，业务普遍"先读后写"，多连接同时升级写锁会直接 `SQLITE_BUSY` | 并发成交/评价下出现随机"数据库被占用" | 改为显式 `BEGIN IMMEDIATE` 开启写事务（系统测试发现，见测试报告缺陷 D2） |

## 3. 重构前后量化对比

指标由同一脚本在重构前后各跑一次，统计口径：生产代码（`src/main/java`）、方法长度按花括号配平计算、内联全限定名排除 import 与 package 行。

| 指标 | 重构前 | 重构后 | 变化 |
| --- | --- | --- | --- |
| 生产代码文件数 | 92 | 101 | +9（新增事件包 6 个、Limits、AdminGuard、ServiceComposition） |
| 生产代码行数 | 7125 | 7384 | +259（新增 3 个支撑类，删除重复代码净增） |
| `service/impl` 行数 | 1447 | 1460 | +13（扣掉移出的信用/审计逻辑后基本持平） |
| 方法总数 | 1173 | 1201 | +28 |
| 平均方法行数 | 5.14 | 5.02 | −0.12，长方法更少 |
| 超过 30 行的方法 | 1 | 1 | 持平（剩余 1 个为成员一 `DatabaseInitializer`，不在本轮范围） |
| 内联全限定名（代码内） | 9 | 0 | 全部改为 import |
| 重复的 `ValidationException` 抛出点 | 16 | 12 | 4 处区间校验改为 `Guards.requireRange` |
| 重复的 `*_MAX` 常量定义 | 11 | 9 | 2 处并入 `Limits` |
| 测试文件 / 行数 | 39 / 5864 | 44 / 6621 | 新增 5 个系统测试类 |

行数增加不是重构失败：新增的 `Limits`、`AdminGuard`、`ServiceComposition` 与事件包替换掉的是分散在 5 个类里的重复骨架，衡量标准是"同一规则只有一处定义"，不是总行数下降。

## 4. 关键重构详解

### 4.1 管理员用例模板（`AdminGuard`）

重构前每个管理员用例都重复同一骨架，且顺序不一致（有的先校验参数、有的先查角色）：

```java
Guards.requireAdmin(admin);
tx.run(connection -> {
    verifier.verify(connection, admin.getUserId());
    // ... 业务步骤
    return null;
});
```

重构后骨架只在 `AdminGuard` 出现一次，用例只写业务步骤：

```java
adminGuard.run(admin, connection -> {
    requireExisting(connection, categoryId);
    Guards.requireUpdated(categories.updateEnabled(connection, categoryId, enabled), "分类启停");
    logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.CATEGORY_TOGGLE, ...));
    return null;
});
```

`AdminGuard` 内部仍保留"门面快速失败 + 事务内实时复核"两层判定，因此界面回传的过期快照、被降级的账号依然会被数据库层拦下（`AccessControlMatrixTest#revokedAdminSnapshotIsRejectedInsideTransaction` 验证）。

### 4.2 唯一装配点（`ServiceComposition`）

```java
public static ServiceBundle defaults() {
    return new ServiceBundle(ServiceFactory.composition(), SessionManager.getInstance());
}

public static ServiceBundle forDatabase(DBUtil database) {
    return new ServiceBundle(ServiceComposition.forDatabase(database), SessionManager.getInstance());
}
```

`ServiceFactory` 退化为静态转发入口，`ServiceBundle` 退化为会话 + 装配外壳。DAO 集合用私有 `DaoSet` record 表达，新增一个 Service 只需改 `ServiceComposition` 一处。

### 4.3 事务边界（`TxSupport`）

```java
try (Connection connection = database.getConnection()) {
    beginImmediate(connection);          // BEGIN IMMEDIATE
    try {
        T result = work.run(connection);
        commit(connection);              // 显式 COMMIT
        return result;
    } catch (RuntimeException | SQLException failure) {
        rollback(connection, failure);   // 回滚失败作为 suppressed 保留
        ...
    }
}
```

选择理由与代价写在类注释里：桌面单库场景下写事务串行化可接受，换来并发下不再出现锁升级失败。该改动对上层完全透明，所有 Service 与测试无需修改。

## 5. 设计模式应用

| 模式 | 落地位置 | 解决的问题 |
| --- | --- | --- |
| 单例 Singleton | `SessionManager`、`ServiceComposition.DefaultsHolder`、`StarCreditPolicy`、`DaoFactory` | 全局会话、默认装配与信用规则只保留一个实例 |
| 工厂 Factory | `DaoFactory`、`ServiceFactory` | 调用方依赖接口，不感知实现类构造细节 |
| 策略 Strategy | `SortStrategy`（时间/价格/信用）、`CreditPolicy` / `StarCreditPolicy` | 排序与信用规则可替换，新增规则不改调用方 |
| 模板方法 Template Method | `TxSupport.call`、`AdminGuard.call`、`DealSettlement.settle` | 固定"事务骨架/权限骨架/结算顺序"，变化点留给回调 |
| 观察者 Observer（本轮新增） | `DealEventPublisher`、`SyncDealEventPublisher`、`DealEventListener`、`CreditScoreListener`、`DealAuditListener` | 成交结算与信用、审计解耦；新增"减碳积分"等联动只需注册监听器 |
| 门面 Facade | `ApplicationFacade` | 界面只依赖一个入口，身份从会话取，越权在结构上不可达 |
| 建造者 Builder | `ItemForm.Builder`、`ItemQuery.Builder`、`StatQuery.Builder` | 多可选字段的构造可读且不易错位 |
| 值对象 Value Object | `SessionUser`、`PageSpec`、`DealConfirmedEvent`（record） | 不可变快照，跨层传递不被篡改 |

观察者的边界取舍：采用**同步**发布，监听器使用调用方事务连接，任一监听器抛异常则整笔成交回滚。这样"信用分、审计日志、成交状态"仍是同一原子边界；如果改成异步，就必须额外处理消息丢失与补偿，对桌面单机系统是过度设计。

## 6. 兼容性与回归

- **公共接口**：`service` 包下 7 个接口未删除任何方法；`pageUsers(String,int,int)` 与 `recentLogs(int)` 仍保留并标注 `@Deprecated(forRemoval = true)`。
- **数据层**：未修改任何 DAO 接口签名、SQL 脚本与表结构；`DBUtil` 仅保留迭代三的瞬时占用重试。
- **GUI 接入**：`ApplicationFacade` 方法签名未变，成员三现有调用无需调整。
- **测试**：`mvn -B package` → **333 项测试全部通过**（成员一数据层与公共工具 277 + 迭代二业务层 24 + 迭代三集成 15 + 成员三界面 3 + 迭代四系统测试 14），产出 `target/low-carbon-system.jar`。
- **性能用例**：默认不进入常规测试集（`excludedGroups=performance`），需要出数据时执行
  `mvn test -Dtest=PerformanceBaselineTest -Dexcluded.groups=none`。

## 7. 遗留与协作事项

1. **可执行 Jar**：已由成员三在迭代三交付中解决——`maven-shade-plugin` 指定 `Main-Class: com.campus.recycle.Main`，`finalName` 为 `low-carbon-system`，产物 `target/low-carbon-system.jar` 可直接 `java -jar` 运行。合并时与本轮版本号变更一并保留。
2. **`TxSupport` 写事务串行化**：极端并发下读请求会等待写事务提交。桌面单机使用无感；若后续改为多用户服务端，应换 WAL + 读写分离而不是继续加大串行范围。
3. **性能基线环境**：5000 条物品、单机冷启动，数据见测试报告第 5 节；不作为跨机器比较依据，只用于回归时识别数量级退化。
4. **`DatabaseInitializer` 的 32 行长方法**：属成员一数据层，本轮按约定未改动，已记录在坏味道清单中供其参考。
