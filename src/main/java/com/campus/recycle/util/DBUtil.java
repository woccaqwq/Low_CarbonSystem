package com.campus.recycle.util;

import com.campus.recycle.exception.DataAccessException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/** SQLite 连接工厂。每次调用返回独立连接，由调用方用 try-with-resources 关闭。 */
public final class DBUtil {
    /** 打开连接的最大尝试次数，仅对瞬时文件占用错误生效 */
    private static final int OPEN_ATTEMPTS = 3;
    /** 两次尝试之间的等待毫秒数 */
    private static final long OPEN_RETRY_MILLIS = 50L;

    private final Path databasePath;

    private DBUtil(Path databasePath) {
        this.databasePath = Objects.requireNonNull(databasePath, "databasePath").toAbsolutePath().normalize();
    }

    private static final class DefaultInstance {
        private static final DBUtil INSTANCE = new DBUtil(
                Path.of(System.getProperty("campus.db.path", "data/campus.db")));
    }

    /**
     * 获取默认连接工厂；首次调用时读取系统属性 campus.db.path，默认 data/campus.db。
     * @return 默认单例，不持有数据库连接
     */
    public static DBUtil getInstance() {
        return DefaultInstance.INSTANCE;
    }

    /**
     * 创建使用指定数据库文件的工厂，便于测试隔离及配置注入。
     * @param databasePath 数据库文件路径，不支持 :memory: 连接字符串
     * @return 独立的连接工厂
     */
    public static DBUtil forPath(Path databasePath) {
        return new DBUtil(databasePath);
    }

    /**
     * 打开连接，启用外键和锁等待，必要时原子地初始化或迁移数据库。
     * @return 新连接；关闭和业务事务由调用方负责
     * @throws DataAccessException 路径不可写、数据库损坏、版本不兼容或初始化失败
     */
    public Connection getConnection() {
        try {
            Files.createDirectories(databasePath.getParent());
            Connection connection = open(databasePath);
            try {
                configure(connection);
                DatabaseInitializer.initialize(connection);
                return connection;
            } catch (SQLException | IOException | RuntimeException failure) {
                closeAfterFailure(connection, failure);
                throw failure;
            }
        } catch (SQLException | IOException failure) {
            throw new DataAccessException("无法打开或初始化数据库，请检查数据目录及数据库版本", failure);
        }
    }

    /**
     * 打开 SQLite 连接。Windows 下病毒扫描或文件句柄释放延迟会让刚创建的库文件瞬时无法打开，
     * 这类错误重试两次即可恢复；权限不足等确定性错误立即上抛。
     */
    private static Connection open(Path databasePath) throws SQLException {
        SQLException lastFailure = null;
        for (int attempt = 0; attempt < OPEN_ATTEMPTS; attempt++) {
            try {
                return DriverManager.getConnection("jdbc:sqlite:" + databasePath);
            } catch (SQLException failure) {
                if (!isTransientOpenFailure(failure) || attempt == OPEN_ATTEMPTS - 1) { throw failure; }
                lastFailure = failure;
                sleepBeforeRetry();
            }
        }
        throw lastFailure;
    }

    private static boolean isTransientOpenFailure(SQLException failure) {
        String message = failure.getMessage();
        return message != null && message.contains("unable to open database file");
    }

    private static void sleepBeforeRetry() {
        try {
            Thread.sleep(OPEN_RETRY_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void configure(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA recursive_triggers = ON");
        }
    }

    private static void closeAfterFailure(Connection connection, Throwable failure) {
        try {
            connection.close();
        } catch (SQLException closeFailure) {
            failure.addSuppressed(closeFailure);
        }
    }
}
