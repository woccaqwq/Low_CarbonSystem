package com.campus.recycle.dao;

import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.DataAccessException;
import java.sql.Connection;
import java.util.Optional;

/** 物品持久化；Connection 重载仅参与调用方事务，不管理其生命周期。 */
public interface ItemDao {
    /** @param itemId 编号 @return 完整物品及列表投影，查不到为空 */
    Optional<Item> findById(int itemId) throws DataAccessException;
    /** @param item 待保存物品 @return 新主键，不修改输入对象 */
    int insert(Item item) throws DataAccessException;
    /** @param item 修改数据，只更新标题、描述、价格、交易方式、分类和标签 @return 行数 */
    int update(Item item) throws DataAccessException;
    /** @param itemId 编号 @param status 目标状态，改为非下架状态时清除原因 @return 行数 */
    int updateStatus(int itemId, ItemStatus status) throws DataAccessException;
    /**
     * 原子地将物品下架并保存原因。调用方负责核验操作权限。
     * @param itemId 正整数物品编号
     * @param reason 非空白、无 NUL 字符且不超过 200 个 Unicode 码点
     * @return 更新行数，物品不存在或已流转时为 0
     * @throws IllegalArgumentException 编号或原因不合法
     */
    int offlineWithReason(int itemId, String reason) throws DataAccessException;
    /**
     * 读取指定所有者的下架原因。调用方负责验证当前会话对应 ownerId。
     * @param itemId 物品编号
     * @param ownerId 所有者编号
     * @return 匹配所有者且已下架的物品原因，原因不存在时为空
     */
    Optional<String> findOfflineReasonForOwner(int itemId, int ownerId) throws DataAccessException;
    /** @param itemId 编号 @return 浏览量加一的行数 */
    int increaseViewCount(int itemId) throws DataAccessException;
    /** @param itemId 编号 @return 是否存在且在架 */
    boolean existsOnSale(int itemId) throws DataAccessException;
    /** @param query 非空检索条件 @return 分页结果 */
    PageResult<Item> search(ItemQuery query) throws DataAccessException;
    /** @param connection 外部连接 @param itemId 编号 @return 物品或空 */
    Optional<Item> findById(Connection connection, int itemId) throws DataAccessException;
    /** @param connection 外部连接 @param item 物品 @return 新主键 */
    int insert(Connection connection, Item item) throws DataAccessException;
    /** @param connection 外部连接 @param item 物品 @return 行数 */
    int update(Connection connection, Item item) throws DataAccessException;
    /** @param connection 外部连接 @param itemId 编号 @param status 目标状态，改为非下架状态时清除原因 @return 行数 */
    int updateStatus(Connection connection, int itemId, ItemStatus status) throws DataAccessException;
    /**
     * 在调用方事务中将物品下架并保存原因。调用方负责核验操作权限。
     * @param connection 外部事务连接
     * @param itemId 正整数物品编号
     * @param reason 非空白、无 NUL 字符且不超过 200 个 Unicode 码点
     * @return 更新行数，物品不存在或已流转时为 0
     * @throws IllegalArgumentException 编号或原因不合法
     */
    int offlineWithReason(Connection connection, int itemId, String reason) throws DataAccessException;
    /**
     * 在调用方事务中读取原因。调用方负责验证当前会话对应 ownerId。
     * @param connection 外部事务连接
     * @param itemId 物品编号
     * @param ownerId 所有者编号
     * @return 匹配所有者且已下架的物品原因，原因不存在时为空
     */
    Optional<String> findOfflineReasonForOwner(Connection connection, int itemId, int ownerId)
            throws DataAccessException;
    /** @param connection 外部连接 @param itemId 编号 @return 行数 */
    int increaseViewCount(Connection connection, int itemId) throws DataAccessException;
    /** @param connection 外部连接 @param itemId 编号 @return 是否在架 */
    boolean existsOnSale(Connection connection, int itemId) throws DataAccessException;
    /** @param connection 外部连接 @param query 检索条件 @return 分页结果 */
    PageResult<Item> search(Connection connection, ItemQuery query) throws DataAccessException;

    /** 在发布事务中检查同一用户近一分钟内的同名记录，含已下架、已流转物品。 */
    boolean publishedRecently(Connection connection, int ownerId, String title) throws DataAccessException;
}
