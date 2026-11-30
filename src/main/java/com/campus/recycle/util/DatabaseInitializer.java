package com.campus.recycle.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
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
    private static final Set<String> V2_OBJECTS = Set.of(
            "trigger:trg_category_in_use", "trigger:trg_item_category_available_insert",
            "trigger:trg_item_category_available_update");

    private DatabaseInitializer() {
    }

    // 单进程应用：序列化本进程的首次初始化，避免不同工厂同时对空库建表。
    static synchronized void initialize(Connection connection) throws SQLException, IOException {
        initialize(connection, SCHEMA_RESOURCE, DATA_RESOURCE);
    }

    static synchronized void initialize(Connection connection, String schemaResource, String dataResource)
            throws SQLException, IOException {
        int version = readVersion(connection);
        if (version == SCHEMA_VERSION) {
            validateV2(connection);
            return;
        }
        if (version != 0 && version != LEGACY_VERSION) {
            throw new SQLException("数据库版本不兼容：" + version + "，当前支持版本：" + SCHEMA_VERSION);
        }
        boolean fresh = version == 0;
        if (fresh && !readObjects(connection).isEmpty()) {
            throw new SQLException("检测到未标记版本的已有数据库，需人工确认或迁移，禁止自动重建");
        }
        String schema = fresh ? readScript(schemaResource) : null;
        String data = fresh ? readScript(dataResource) : null;
        String migration = readScript(V2_RESOURCE);
        if (fresh) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode = WAL");
            }
        }
        applyV2(connection, fresh, schema, data, migration);
    }

    private static void applyV2(Connection connection, boolean fresh, String schema, String data, String migration)
            throws SQLException {
        connection.setAutoCommit(false);
        try {
            if (fresh) {
                executeScript(connection, schema);
                executeScript(connection, data);
                validateSeedForeignKeys(connection);
            } else {
                validateObjects(connection, REQUIRED_OBJECTS);
            }
            executeScript(connection, migration);
            validateV2(connection);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA user_version = " + SCHEMA_VERSION);
            }
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            // 失败后由 DBUtil 关闭连接，不切回自动提交，避免意外提交残留操作。
            throw failure;
        }
        connection.setAutoCommit(true);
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

    private static Set<String> readObjects(Connection connection) throws SQLException {
        Set<String> objects = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT type, name FROM sqlite_schema WHERE name NOT GLOB 'sqlite_*'")) {
            while (result.next()) {
                objects.add(result.getString("type") + ":" + result.getString("name"));
            }
        }
        return objects;
    }

    private static void validateV2(Connection connection) throws SQLException {
        Set<String> expected = new HashSet<>(REQUIRED_OBJECTS);
        expected.addAll(V2_OBJECTS);
        validateObjects(connection, expected);
        validateColumn(connection, "category", "enabled", "INTEGER", true, "1");
        validateColumn(connection, "item", "offline_reason", "TEXT", false, null);
    }

    private static void validateColumn(Connection connection, String table, String column, String type,
                                       boolean required, String defaultValue) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT 1 FROM pragma_table_info(?)
                WHERE name=? AND type=? AND "notnull"=? AND dflt_value IS ?
                """)) {
            statement.setString(1, table);
            statement.setString(2, column);
            statement.setString(3, type);
            statement.setBoolean(4, required);
            statement.setString(5, defaultValue);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("数据库结构不完整，缺失或无效列：" + table + "." + column);
                }
            }
        }
    }

    private static void validateObjects(Connection connection, Set<String> expected) throws SQLException {
        Set<String> missing = new HashSet<>(expected);
        missing.removeAll(readObjects(connection));
        if (!missing.isEmpty()) {
            throw new SQLException("数据库结构不完整，缺失对象：" + missing);
        }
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
