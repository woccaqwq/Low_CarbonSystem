package com.campus.recycle.util;

import org.sqlite.SQLiteConfig.TransactionMode;
import org.sqlite.SQLiteConnection;
import org.sqlite.SQLiteConnectionConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 空库初始化和版本迁移；拒绝无法识别的版本或不完整的结构。 */
final class DatabaseInitializer {
    private static final int LEGACY_VERSION = 1;
    private static final int SCHEMA_VERSION = 2;
    private static final String SCHEMA_RESOURCE = "/sql/04_数据库建表脚本_schema.sql";
    private static final String DATA_RESOURCE = "/sql/05_初始化数据脚本_init_data.sql";
    private static final String V2_RESOURCE = "/sql/V2__category_availability_and_item_offline_reason.sql";
    private static final Set<String> REQUIRED_OBJECTS = Set.of(
            "table:sys_user", "table:category", "table:item", "table:favorite", "table:flow_record",
            "table:review", "table:operation_log", "table:sys_config", "view:v_item_list",
            "trigger:trg_item_updated_at", "trigger:trg_flow_finished_at");
    private static final Set<String> V2_TRIGGERS = Set.of(
            "trigger:trg_category_in_use", "trigger:trg_item_category_available_insert",
            "trigger:trg_item_category_available_update");
    private static Map<Integer, Map<String, String>> trustedDefinitionsByVersion;

    private DatabaseInitializer() {
    }

    // 单进程应用：序列化本进程的首次初始化，避免不同工厂同时对空库建表。
    static synchronized void initialize(Connection connection) throws SQLException, IOException {
        initialize(connection, SCHEMA_RESOURCE, DATA_RESOURCE);
    }

    static synchronized void initialize(Connection connection, String schemaResource, String dataResource)
            throws SQLException, IOException {
        if (!connection.getAutoCommit()) {
            throw new SQLException("数据库初始化需要自动提交连接");
        }
        int version = readVersion(connection);
        if (version == SCHEMA_VERSION) {
            validateDefinitions(connection, trustedDefinitions(SCHEMA_VERSION));
            return;
        }
        validateVersion(version);
        if (version == 0 && readSchema(connection).isEmpty()) {
            // WAL 只能在事务外启用。持有写锁后会再次核对库是否为空。
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode = WAL");
            }
        }
        initializeUnderWriteLock(connection, schemaResource, dataResource);
    }

    private static void initializeUnderWriteLock(Connection connection, String schemaResource, String dataResource)
            throws SQLException, IOException {
        SQLiteConnectionConfig config = connection.unwrap(SQLiteConnection.class).getConnectionConfig();
        TransactionMode previousMode = config.getTransactionMode();
        try {
            config.setTransactionMode(TransactionMode.IMMEDIATE);
            try {
                connection.setAutoCommit(false);
            } catch (SQLException | RuntimeException beginFailure) {
                // SQLite JDBC 在执行 BEGIN 前先更新自动提交标记。
                config.setAutoCommit(true);
                throw beginFailure;
            }
            // JDBC 的 commit/rollback 会立即开启下一事务，避免再次申请写锁。
            config.setTransactionMode(TransactionMode.DEFERRED);
            try {
                applyCurrentVersion(connection, schemaResource, dataResource);
                connection.commit();
            } catch (SQLException | IOException | RuntimeException failure) {
                try {
                    connection.rollback();
                    connection.setAutoCommit(true);
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
            connection.setAutoCommit(true);
        } finally {
            config.setTransactionMode(previousMode);
        }
    }

    private static void applyCurrentVersion(Connection connection, String schemaResource, String dataResource)
            throws SQLException, IOException {
        int version = readVersion(connection);
        if (version == SCHEMA_VERSION) {
            validateDefinitions(connection, trustedDefinitions(SCHEMA_VERSION));
            return;
        }
        validateVersion(version);
        if (version == 0) {
            validateEmptyDatabase(connection);
            executeScript(connection, readScript(schemaResource));
            executeScript(connection, readScript(dataResource));
            validateSeedForeignKeys(connection);
        } else {
            validateDefinitions(connection, trustedDefinitions(LEGACY_VERSION));
        }
        executeScript(connection, readScript(V2_RESOURCE));
        validateDefinitions(connection, trustedDefinitions(SCHEMA_VERSION));
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA user_version = " + SCHEMA_VERSION);
        }
    }

    private static void validateVersion(int version) throws SQLException {
        if (version != 0 && version != LEGACY_VERSION) {
            throw new SQLException("数据库版本不兼容：" + version + "，当前支持版本：" + SCHEMA_VERSION);
        }
    }

    private static void validateEmptyDatabase(Connection connection) throws SQLException {
        if (!readSchema(connection).isEmpty()) {
            throw new SQLException("检测到未标记版本的已有数据库，需人工确认或迁移，禁止自动重建");
        }
    }

    private static void validateSeedForeignKeys(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet violations = statement.executeQuery("PRAGMA foreign_key_check")) {
            if (violations.next()) {
                throw new SQLException("初始数据包含外键约束冲突");
            }
        }
    }

    private static int readVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            return result.next() ? result.getInt(1) : 0;
        }
    }

    private static Map<String, String> readSchema(Connection connection) throws SQLException {
        Map<String, String> definitions = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT type, name, sql FROM sqlite_schema WHERE name NOT GLOB 'sqlite_*'")) {
            while (result.next()) {
                definitions.put(result.getString("type") + ":" + result.getString("name"), result.getString("sql"));
            }
        }
        return definitions;
    }

    private static void validateDefinitions(Connection connection, Map<String, String> definitions)
            throws SQLException {
        Map<String, String> actual = readSchema(connection);
        for (Map.Entry<String, String> expected : definitions.entrySet()) {
            if (!expected.getValue().equals(actual.get(expected.getKey()))) {
                throw new SQLException("数据库结构不完整，缺失或无效定义：" + expected.getKey());
            }
        }
    }

    private static Map<String, String> trustedDefinitions(int version) throws SQLException, IOException {
        if (trustedDefinitionsByVersion == null) {
            // 由同一 SQLite 驱动生成各版本的参考 DDL，校验时只读取目标库。
            try (Connection reference = DriverManager.getConnection("jdbc:sqlite::memory:")) {
                executeScript(reference, readScript(SCHEMA_RESOURCE));
                Map<String, String> v1 = requiredDefinitions(reference, REQUIRED_OBJECTS);
                executeScript(reference, readScript(V2_RESOURCE));
                Set<String> v2Objects = new HashSet<>(REQUIRED_OBJECTS);
                v2Objects.addAll(V2_TRIGGERS);
                trustedDefinitionsByVersion = Map.of(
                        LEGACY_VERSION, v1,
                        SCHEMA_VERSION, requiredDefinitions(reference, v2Objects));
            }
        }
        return trustedDefinitionsByVersion.get(version);
    }

    private static Map<String, String> requiredDefinitions(Connection reference, Set<String> required)
            throws SQLException {
        Map<String, String> definitions = readSchema(reference);
        Set<String> missing = new HashSet<>(required);
        missing.removeAll(definitions.keySet());
        if (!missing.isEmpty()) {
            throw new SQLException("参考数据库结构不完整，缺失对象：" + missing);
        }
        definitions.keySet().retainAll(required);
        return Map.copyOf(definitions);
    }

    private static String readScript(String resource) throws IOException {
        try (InputStream input = DatabaseInitializer.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException("找不到数据库初始化资源：" + resource);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void executeScript(Connection connection, String script) throws SQLException {
        // 只读取受版本控制的项目脚本。连接和事务统一由 Java 管理，移除脚本中的相应独立命令。
        String sql = script.lines()
                .filter(line -> !isManagedCommand(line))
                .collect(Collectors.joining("\n"));
        try (Statement statement = connection.createStatement()) {
            // SQLite JDBC 的 executeUpdate 支持整段脚本，保留触发器 BEGIN/END 中的分号。
            statement.executeUpdate(sql);
        }
    }

    private static boolean isManagedCommand(String line) {
        String command = line.strip();
        return command.equalsIgnoreCase("PRAGMA foreign_keys = OFF;")
                || command.equalsIgnoreCase("PRAGMA foreign_keys = ON;")
                || command.equalsIgnoreCase("PRAGMA journal_mode = WAL;")
                || command.equalsIgnoreCase("BEGIN TRANSACTION;")
                || command.equalsIgnoreCase("COMMIT;");
    }
}
