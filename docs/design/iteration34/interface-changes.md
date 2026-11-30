# 迭代三四接口变更与交接

本轮保留原签名，新增八个方法（四个普通方法与四个 Connection 重载），九 DAO 共 120 个方法。原普通调用继续使用；启停状态和下架原因需由业务层明确接入。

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

统计业务继续由成员二负责，GUI 和可执行发布由成员三负责。本轮记录实际变更及本机验证，不伪造小组三方会议、权限接入或 GUI 验收。
