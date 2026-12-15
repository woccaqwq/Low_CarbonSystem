package com.campus.recycle.dao.impl;

import com.campus.recycle.dao.ActivityRankDao;
import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/**
 * 活跃用户排行 JDBC 实现：单条聚合 SQL 完成成交计数、发布计数与排序，
 * 只返回已启用的学生账号，管理员与禁用账号不进入排行。
 */
public final class ActivityRankDaoImpl extends BaseDao<ActiveUserStat> implements ActivityRankDao {
    private static final String RANKING = "WITH deals AS (SELECT seller_id,buyer_id FROM flow_record "
            + "WHERE status='DEAL' AND COALESCE(finished_at,created_at) BETWEEN ? AND ?) "
            + "SELECT u.user_id,u.nickname,u.credit_score,"
            + "COALESCE(d.deal_count,0) AS deal_count,COALESCE(p.item_count,0) AS item_count "
            + "FROM sys_user u "
            + "LEFT JOIN (SELECT user_id,count(*) AS deal_count FROM ("
            + "SELECT seller_id AS user_id FROM deals UNION ALL "
            + "SELECT buyer_id AS user_id FROM deals) GROUP BY user_id) d "
            + "ON d.user_id=u.user_id "
            + "LEFT JOIN (SELECT owner_id AS user_id,count(*) AS item_count FROM item WHERE created_at BETWEEN ? AND ? GROUP BY owner_id) p "
            + "ON p.user_id=u.user_id "
            + "WHERE u.status=0 AND u.role='STUDENT' "
            + "ORDER BY (COALESCE(d.deal_count,0)*2+COALESCE(p.item_count,0)) DESC,"
            + "u.credit_score DESC,u.user_id ASC LIMIT ?";

    /** 使用默认数据库。 */
    public ActivityRankDaoImpl() { this(DBUtil.getInstance()); }

    /** @param database 注入数据库工厂 */
    public ActivityRankDaoImpl(DBUtil database) { super(database); }

    @Override
    public List<ActiveUserStat> findTopActive(int limit) {
        checkLimit(limit);
        return withConnection(connection -> findTopActive(connection, limit));
    }

    @Override
    public List<ActiveUserStat> findTopActive(Connection connection, int limit) {
        checkLimit(limit);
        return findTopActive(connection, limit, null, null);
    }

    @Override
    public List<ActiveUserStat> findTopActive(Connection connection, int limit,
                                              LocalDate from, LocalDate to) {
        checkLimit(limit);
        String start = (from == null ? "0001-01-01" : from.toString()) + " 00:00:00";
        String end = (to == null ? "9999-12-31" : to.toString()) + " 23:59:59";
        return onConnection(connection, current -> query(current, RANKING, start, end, start, end, limit));
    }

    @Override
    protected ActiveUserStat mapRow(ResultSet result) throws SQLException {
        return new ActiveUserStat(result.getInt("user_id"), result.getString("nickname"),
                result.getInt("credit_score"), result.getInt("deal_count"), result.getInt("item_count"));
    }

    private static void checkLimit(int limit) {
        if (limit < 1 || limit > 50) { throw new IllegalArgumentException("排行数量须在 1–50 之间"); }
    }
}
