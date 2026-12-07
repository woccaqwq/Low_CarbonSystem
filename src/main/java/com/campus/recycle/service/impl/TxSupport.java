package com.campus.recycle.service.impl;

import com.campus.recycle.exception.DataAccessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * Service 层统一事务边界：一个业务方法一个连接一个事务。
 * 事务内所有 DAO 必须调用 Connection 重载；业务异常与数据访问异常原样传播，
 * JDBC 提交/设置异常包装为 DataAccessException，回滚失败作为 suppressed 保留。
 *
 * <p>迭代四起改用 {@code BEGIN IMMEDIATE} 开启事务：业务方法普遍是"先读后写"
 * （读物品状态再更新、读评价资格再插入），若用默认的延迟事务，多个连接同时从读锁升级到写锁
 * 会形成升级死锁，SQLite 直接返回 SQLITE_BUSY 且不进入 busy_timeout 等待。
 * 提前取得写锁让并发写请求排队而不是互相卡住；代价是写事务期间读请求也需排队，
 * 桌面单库场景可以接受，换来的是并发下不再出现"数据库被占用"的随机失败。</p>
 */
final class TxSupport {
    @FunctionalInterface
    interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private final DBUtil database;

    TxSupport(DBUtil database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    <T> T call(Work<T> work) {
        try (Connection connection = database.getConnection()) {
            beginImmediate(connection);
            try {
                T result = work.run(connection);
                commit(connection);
                return result;
            } catch (RuntimeException | SQLException failure) {
                rollback(connection, failure);
                if (failure instanceof RuntimeException runtimeFailure) {
                    throw runtimeFailure;
                }
                throw new DataAccessException(ErrorCode.DB_ERROR.getMessage(), failure);
            }
        } catch (SQLException connectionFailure) {
            throw new DataAccessException(ErrorCode.DB_ERROR.getMessage(), connectionFailure);
        }
    }

    void run(Work<Void> work) {
        call(connection -> {
            work.run(connection);
            return null;
        });
    }

    /** 用显式语句开启写事务，避免延迟事务的锁升级竞争。 */
    private static void beginImmediate(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("BEGIN IMMEDIATE");
        }
    }

    private static void commit(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("COMMIT");
        }
    }

    /** 回滚失败不覆盖原始异常，作为 suppressed 保留以便排查双重故障。 */
    private static void rollback(Connection connection, Throwable original) {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ROLLBACK");
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
        }
    }
}
