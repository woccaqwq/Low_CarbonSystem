package com.campus.recycle.dao;

import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.exception.DataAccessException;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;

/**
 * 活跃用户排行只读查询。排行口径固定为已启用学生账号，
 * 按成交参与次数与发布物品数计算活跃度；权限判断由 Service 负责。
 */
public interface ActivityRankDao {
    /** @param limit 1–50 @return 降序排行行，数量不超过 limit */
    List<ActiveUserStat> findTopActive(int limit) throws DataAccessException;

    /** @param connection 外部连接，不关闭、不提交 @param limit 1–50 @return 降序排行行 */
    List<ActiveUserStat> findTopActive(Connection connection, int limit) throws DataAccessException;

    /** 日期闭区间，任一端可空。成交按完成时间，发布按创建时间。 */
    List<ActiveUserStat> findTopActive(Connection connection, int limit,
                                       LocalDate from, LocalDate to);
}
