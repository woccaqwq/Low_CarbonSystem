package com.campus.recycle.util;

import com.campus.recycle.exception.DataAccessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DBUtilTest {
    @TempDir
    Path temporaryDirectory;

    private DBUtil database() {
        return DBUtil.forPath(temporaryDirectory.resolve("data/campus.db"));
    }

    @Test
    void createsSchemaAndSeedDataOnFirstConnection() throws SQLException {
        try (Connection connection = database().getConnection()) {
            assertEquals(2, number(connection, "PRAGMA user_version"));
            assertEquals(8, number(connection,
                    "SELECT count(*) FROM sqlite_schema WHERE type='table' AND name NOT GLOB 'sqlite_*'"));
            assertEquals(3, number(connection, "SELECT count(*) FROM sys_user"));
            assertEquals(14, number(connection, "SELECT count(*) FROM category"));
            assertEquals(5, number(connection, "SELECT count(*) FROM item"));
            assertEquals(3, number(connection, "SELECT count(*) FROM flow_record"));
            assertEquals(2, number(connection, "SELECT count(*) FROM review"));
            assertEquals(3, number(connection, "SELECT count(*) FROM favorite"));
            assertEquals(4, number(connection, "SELECT count(*) FROM operation_log"));
            assertEquals(3, number(connection, "SELECT count(*) FROM sys_config"));
            assertEquals(5, number(connection, "SELECT count(*) FROM v_item_list"));
            assertEquals("系统管理员", text(connection, "SELECT nickname FROM sys_user WHERE username='admin'"));
            assertTrue(connection.getAutoCommit());
        }
    }

    @Test
    void upgradesOriginalV1DatabaseWithoutReseedingAndPreservesChangesOnReopen() throws Exception {
        Path file = versionOneDatabase();
        try (Connection connection = openRaw(file)) {
            execute(connection, "CREATE TABLE user_notes (note TEXT NOT NULL)");
            execute(connection, "INSERT INTO user_notes VALUES ('保留自建表')");
        }
        DBUtil upgraded = DBUtil.forPath(file);
        try (Connection connection = upgraded.getConnection()) {
            assertEquals(2, number(connection, "PRAGMA user_version"));
            assertEquals(4, number(connection, "SELECT count(*) FROM sys_user"));
            assertEquals("V1 私有物品", text(connection, "SELECT title FROM item WHERE item_id=101"));
            assertEquals(12, number(connection, "SELECT category_id FROM item WHERE item_id=101"));
            assertEquals(1, number(connection, "SELECT enabled FROM category WHERE category_id=12"));
            assertNull(text(connection, "SELECT offline_reason FROM item WHERE item_id=101"));
            assertEquals(1, number(connection, "SELECT count(*) FROM favorite WHERE item_id=101"));
            execute(connection, "UPDATE category SET enabled=0 WHERE category_id=12");
            execute(connection, "UPDATE item SET offline_reason='已通知' WHERE item_id=101");
        }
        try (Connection connection = DBUtil.forPath(file).getConnection()) {
            assertEquals(2, number(connection, "PRAGMA user_version"));
            assertEquals(0, number(connection, "SELECT enabled FROM category WHERE category_id=12"));
            assertEquals("已通知", text(connection, "SELECT offline_reason FROM item WHERE item_id=101"));
            assertEquals(4, number(connection, "SELECT count(*) FROM sys_user"));
            assertEquals("保留自建表", text(connection, "SELECT note FROM user_notes"));
        }
    }

    @Test
    void refusesV1WithRenamedConfigColumnWithoutMigrating() throws Exception {
        Path file = versionOneDatabase();
        try (Connection connection = openRaw(file)) {
            execute(connection, "ALTER TABLE sys_config RENAME COLUMN config_value TO broken_value");
        }

        assertThrows(DataAccessException.class, () -> DBUtil.forPath(file).getConnection().close());

        try (Connection connection = openRaw(file)) {
            assertEquals(1, number(connection, "PRAGMA user_version"));
            assertEquals(0, number(connection,
                    "SELECT count(*) FROM pragma_table_info('category') WHERE name='enabled'"));
            assertEquals("2.4", text(connection,
                    "SELECT broken_value FROM sys_config WHERE config_key='stat.co2.per_item_kg'"));
        }
    }

    @Test
    void refusesV2WithRenamedConfigColumnWithoutChangingData() throws SQLException {
        Path file = temporaryDirectory.resolve("data/campus.db");
        try (Connection connection = database().getConnection()) {
            execute(connection, "ALTER TABLE sys_config RENAME COLUMN config_value TO broken_value");
        }

        assertThrows(DataAccessException.class, () -> database().getConnection().close());

        try (Connection connection = openRaw(file)) {
            assertEquals(2, number(connection, "PRAGMA user_version"));
            assertEquals("2.4", text(connection,
                    "SELECT broken_value FROM sys_config WHERE config_key='stat.co2.per_item_kg'"));
        }
    }

    @Test
    void refusesV2DatabaseMissingAnAssignmentGuard() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "DROP TRIGGER IF EXISTS trg_item_category_available_update");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
    }

    @Test
    void refusesV2DatabaseWithSameNamedNoOpDeleteGuard() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "DROP TRIGGER trg_category_in_use");
            execute(connection, "CREATE TRIGGER trg_category_in_use BEFORE DELETE ON category BEGIN SELECT 1; END");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
        try (Connection connection = openRaw(temporaryDirectory.resolve("data/campus.db"))) {
            assertEquals(11, number(connection, "SELECT category_id FROM item WHERE item_id=1"));
            assertEquals(2, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void refusesV2DatabaseMissingTheReasonColumn() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "ALTER TABLE item DROP COLUMN offline_reason");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
    }

    @Test
    void refusesV2DatabaseWithReasonColumnButMissingItsCheck() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "ALTER TABLE item DROP COLUMN offline_reason");
            execute(connection, "ALTER TABLE item ADD COLUMN offline_reason TEXT");
            execute(connection, "UPDATE item SET offline_reason='' WHERE item_id=1");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
        try (Connection connection = openRaw(temporaryDirectory.resolve("data/campus.db"))) {
            assertEquals("", text(connection, "SELECT offline_reason FROM item WHERE item_id=1"));
            assertEquals(2, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void refusesV2DatabaseWithEnabledColumnButMissingItsCheck() throws SQLException {
        Path file = temporaryDirectory.resolve("data/campus.db");
        try (Connection connection = database().getConnection()) {
            execute(connection, "PRAGMA writable_schema=ON");
            execute(connection, "UPDATE sqlite_schema SET sql=replace(sql,' CHECK (enabled IN (0, 1))','')"
                    + " WHERE type='table' AND name='category'");
        }
        try (Connection connection = openRaw(file)) {
            // 验证列的属性未改变，但数据库已经接受本应被 CHECK 拒绝的值。
            execute(connection, "UPDATE category SET enabled=2 WHERE category_id=1");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
        try (Connection connection = openRaw(file)) {
            assertEquals(2, number(connection, "SELECT enabled FROM category WHERE category_id=1"));
            assertEquals(2, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void rechecksAnApparentlyEmptyDatabaseBeforeRunningDestructiveBootstrapScripts() throws Exception {
        Path file = temporaryDirectory.resolve("concurrent-fresh.db");
        AtomicBoolean competingWriterRan = new AtomicBoolean();
        try (Connection connection = openRaw(file)) {
            Connection observed = beforeFirstTransaction(connection, () -> {
                try (Connection competing = openRaw(file)) {
                    execute(competing, "CREATE TABLE sys_config (value TEXT)");
                    execute(competing, "INSERT INTO sys_config VALUES ('其他进程写入')");
                    competingWriterRan.set(true);
                }
            });
            assertThrows(SQLException.class, () -> DatabaseInitializer.initialize(observed));
            assertTrue(competingWriterRan.get());
        }
        try (Connection connection = openRaw(file)) {
            assertEquals("其他进程写入", text(connection, "SELECT value FROM sys_config"));
            assertEquals(0, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void rechecksV1AfterAnotherConnectionCommitsTheUpgrade() throws Exception {
        Path file = versionOneDatabase();
        AtomicBoolean competingWriterRan = new AtomicBoolean();
        try (Connection connection = openRaw(file)) {
            Connection observed = beforeFirstTransaction(connection, () -> {
                try (Connection competing = DBUtil.forPath(file).getConnection()) {
                    execute(competing, "UPDATE item SET offline_reason='并发迁移已提交' WHERE item_id=101");
                    competingWriterRan.set(true);
                }
            });
            DatabaseInitializer.initialize(observed);
            assertTrue(competingWriterRan.get());
            assertTrue(connection.getAutoCommit());
            assertEquals(2, number(connection, "PRAGMA user_version"));
            assertEquals("并发迁移已提交",
                    text(connection, "SELECT offline_reason FROM item WHERE item_id=101"));
        }
    }

    @Test
    void rollsBackV2DdlAndVersionWhenTriggerCreationFails() throws Exception {
        Path file = versionOneDatabase();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            execute(connection, "CREATE TRIGGER trg_category_in_use BEFORE DELETE ON category BEGIN SELECT 1; END");
        }
        DataAccessException failure = assertThrows(DataAccessException.class, () -> DBUtil.forPath(file).getConnection());
        assertTrue(failure.getCause().getMessage().contains("already exists"));
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            assertEquals(1, number(connection, "PRAGMA user_version"));
            assertEquals(0, number(connection, "SELECT count(*) FROM pragma_table_info('category') WHERE name='enabled'"));
            assertEquals(0, number(connection,
                    "SELECT count(*) FROM pragma_table_info('item') WHERE name='offline_reason'"));
            assertEquals("V1 私有物品", text(connection, "SELECT title FROM item WHERE item_id=101"));
            execute(connection, "DROP TRIGGER trg_category_in_use");
        }
        try (Connection connection = DBUtil.forPath(file).getConnection()) {
            assertEquals(2, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void checksEnabledValuesAndReasonLengthForDirectSqlWrites() throws SQLException {
        try (Connection connection = database().getConnection()) {
            assertThrows(SQLException.class, () -> execute(connection, "UPDATE category SET enabled=2"));
            assertThrows(SQLException.class, () -> execute(connection, "UPDATE category SET enabled=NULL"));
            assertThrows(SQLException.class, () -> execute(connection, "UPDATE item SET offline_reason=' \t　'"));
            assertThrows(SQLException.class,
                    () -> execute(connection, "UPDATE item SET offline_reason='说明' || char(0) || '文本'"));
            assertThrows(SQLException.class,
                    () -> execute(connection, "UPDATE item SET offline_reason='" + "🌱".repeat(201) + "'"));
            execute(connection, "UPDATE item SET status='OFF_SHELF',offline_reason='" + "🌱".repeat(200) + "'");
            assertEquals("🌱".repeat(200), text(connection, "SELECT offline_reason FROM item WHERE item_id=1"));
        }
    }

    @Test
    void preservesChangesAcrossNewFactoriesAndConnections() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "UPDATE item SET title='重启后保留的数据' WHERE item_id=1");
        }
        try (Connection connection = database().getConnection()) {
            assertEquals("重启后保留的数据", text(connection, "SELECT title FROM item WHERE item_id=1"));
            assertEquals(3, number(connection, "SELECT count(*) FROM sys_user"));
        }
    }

    @Test
    void enablesForeignKeysAndTimeoutOnEveryConnection() throws SQLException {
        for (int i = 0; i < 2; i++) {
            try (Connection connection = database().getConnection()) {
                assertEquals(1, number(connection, "PRAGMA foreign_keys"));
                assertEquals(5000, number(connection, "PRAGMA busy_timeout"));
                assertEquals("wal", text(connection, "PRAGMA journal_mode"));
                assertThrows(SQLException.class,
                        () -> execute(connection, "INSERT INTO item (owner_id,title) VALUES (99999,'非法外键')"));
            }
        }
    }

    @Test
    void installsWorkingTimestampTriggers() throws SQLException {
        try (Connection connection = database().getConnection()) {
            String previous = text(connection, "SELECT updated_at FROM item WHERE item_id=1");
            execute(connection, "UPDATE item SET title='触发时间更新' WHERE item_id=1");
            assertNotEquals(previous, text(connection, "SELECT updated_at FROM item WHERE item_id=1"));
            execute(connection, "UPDATE flow_record SET status='CANCELLED' WHERE flow_id=2");
            assertNotNull(text(connection, "SELECT finished_at FROM flow_record WHERE flow_id=2"));
        }
    }

    @Test
    void supportsCallerManagedTransactionRollback() throws SQLException {
        try (Connection connection = database().getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, "UPDATE flow_record SET status='DEAL' WHERE flow_id=2");
            execute(connection, "UPDATE item SET status='FLOWED' WHERE item_id=1");
            assertThrows(SQLException.class,
                    () -> execute(connection, "INSERT INTO favorite(user_id,item_id) VALUES (3,1)"));
            connection.rollback();
            assertEquals("PENDING", text(connection, "SELECT status FROM flow_record WHERE flow_id=2"));
            assertNull(text(connection, "SELECT finished_at FROM flow_record WHERE flow_id=2"));
            assertEquals("ON_SALE", text(connection, "SELECT status FROM item WHERE item_id=1"));
        }
    }

    @Test
    void isolatesDifferentDatabaseFiles() throws SQLException {
        try (Connection first = database().getConnection();
             Connection second = DBUtil.forPath(temporaryDirectory.resolve("other.db")).getConnection()) {
            execute(first, "UPDATE sys_user SET nickname='仅第一库' WHERE user_id=1");
            assertEquals("系统管理员", text(second, "SELECT nickname FROM sys_user WHERE user_id=1"));
        }
    }

    @Test
    void refusesUnversionedExistingDatabaseWithoutDeletingData() throws SQLException {
        Path file = temporaryDirectory.resolve("legacy.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            execute(connection, "CREATE TABLE old_data (value TEXT)");
            execute(connection, "INSERT INTO old_data VALUES ('保留旧数据')");
        }
        assertThrows(DataAccessException.class, () -> DBUtil.forPath(file).getConnection());
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            assertEquals("保留旧数据", text(connection, "SELECT value FROM old_data"));
            assertEquals(0, number(connection, "PRAGMA user_version"));
        }
    }

    @Test
    void refusesNewerDatabaseWithoutChangingIt() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "PRAGMA user_version=99");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
        try (Connection connection = DriverManager.getConnection(
                "jdbc:sqlite:" + temporaryDirectory.resolve("data/campus.db"))) {
            assertEquals(99, number(connection, "PRAGMA user_version"));
            assertEquals(5, number(connection, "SELECT count(*) FROM item"));
        }
    }

    @Test
    void refusesIncompleteSchemaRatherThanRecreatingTables() throws SQLException {
        try (Connection connection = database().getConnection()) {
            execute(connection, "DROP VIEW v_item_list");
        }
        assertThrows(DataAccessException.class, () -> database().getConnection());
        try (Connection connection = DriverManager.getConnection(
                "jdbc:sqlite:" + temporaryDirectory.resolve("data/campus.db"))) {
            assertEquals(5, number(connection, "SELECT count(*) FROM item"));
            assertEquals(0, number(connection, "SELECT count(*) FROM sqlite_schema WHERE name='v_item_list'"));
        }
    }

    @Test
    void rollsBackEntireInitializationAndCanRetryAfterBadSeed() throws SQLException, IOException {
        Path file = temporaryDirectory.resolve("failed.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            execute(connection, "PRAGMA foreign_keys=ON");
            assertThrows(SQLException.class, () -> DatabaseInitializer.initialize(connection,
                    "/sql/04_数据库建表脚本_schema.sql", "/sql/invalid_init_data.sql"));
            assertEquals(0, number(connection, "PRAGMA user_version"));
            assertEquals(0, number(connection,
                    "SELECT count(*) FROM sqlite_schema WHERE name NOT GLOB 'sqlite_*'"));
        }
        try (Connection connection = DBUtil.forPath(file).getConnection()) {
            assertEquals(3, number(connection, "SELECT count(*) FROM sys_user"));
        }
    }

    @Test
    void reportsInvalidPathWithOriginalCause() throws IOException {
        Path blocked = temporaryDirectory.resolve("not-a-directory");
        Files.writeString(blocked, "existing file");
        DataAccessException failure = assertThrows(DataAccessException.class,
                () -> DBUtil.forPath(blocked.resolve("campus.db")).getConnection());
        assertInstanceOf(IOException.class, failure.getCause());
    }

    @Test
    void initializesOnlyOnceWhenThreadsOpenSameFile() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            Callable<Integer> open = () -> {
                try (Connection connection = database().getConnection()) {
                    return number(connection, "SELECT count(*) FROM sys_user");
                }
            };
            List<Future<Integer>> results = executor.invokeAll(List.of(open, open, open, open));
            for (Future<Integer> result : results) {
                assertEquals(3, result.get());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static Connection openRaw(Path file) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + file);
    }

    private static Connection beforeFirstTransaction(Connection connection, SqlAction competingWrite) {
        AtomicBoolean firstTransaction = new AtomicBoolean(true);
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("setAutoCommit") && Boolean.FALSE.equals(args[0])
                            && firstTransaction.getAndSet(false)) {
                        competingWrite.run();
                    }
                    try {
                        return method.invoke(connection, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws SQLException;
    }

    private Path versionOneDatabase() throws IOException, SQLException {
        Path file = temporaryDirectory.resolve("version-one.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file)) {
            execute(connection, originalScript("/sql/04_数据库建表脚本_schema.sql"));
            execute(connection, originalScript("/sql/05_初始化数据脚本_init_data.sql"));
            execute(connection, "INSERT INTO sys_user (user_id,username,password_hash,salt) "
                    + "SELECT 100,'v1_student',password_hash,salt FROM sys_user WHERE user_id=2");
            execute(connection, "INSERT INTO item (item_id,owner_id,category_id,title,status) "
                    + "VALUES (101,100,12,'V1 私有物品','OFF_SHELF')");
            execute(connection, "INSERT INTO favorite (user_id,item_id) VALUES (2,101)");
            execute(connection, "PRAGMA user_version=1");
        }
        return file;
    }

    private static String originalScript(String resource) throws IOException {
        try (InputStream input = DBUtilTest.class.getResourceAsStream(resource)) {
            assertNotNull(input);
            // 单个 executeUpdate 执行完整脚本。种子数据的提交由该测试连接自动处理。
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.strip().equalsIgnoreCase("BEGIN TRANSACTION;"))
                    .filter(line -> !line.strip().equalsIgnoreCase("COMMIT;"))
                    .collect(Collectors.joining("\n"));
        }
    }

    private static int number(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private static String text(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            assertTrue(result.next());
            return result.getString(1);
        }
    }
}
