package com.campus.recycle.system;

import com.campus.recycle.application.ApplicationFacade;
import com.campus.recycle.application.ServiceBundle;
import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.ReviewDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.impl.FlowRecordDaoImpl;
import com.campus.recycle.dao.impl.ItemDaoImpl;
import com.campus.recycle.dao.impl.OperationLogDaoImpl;
import com.campus.recycle.dao.impl.ReviewDaoImpl;
import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.ItemForm;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.enums.TradeType;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.util.DBUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 系统测试夹具：每个用例使用独立的 SQLite 文件，经 {@link ServiceBundle#forDatabase} 装配真实
 * DAO、Service 与用例门面，按"界面调用姿势"驱动，不使用内存桩。
 */
abstract class SystemTestFixture {
    /** 测试统一口令：满足 6–20 位且含字母与数字 */
    static final String PASSWORD = "abc12345";

    @TempDir
    Path directory;

    DBUtil database;
    ServiceBundle bundle;
    ApplicationFacade facade;
    UserDao users;
    CategoryDao categories;
    ItemDao items;
    FlowRecordDao flows;
    ReviewDao reviews;
    OperationLogDao logs;

    @BeforeEach
    void openFixture() {
        database = DBUtil.forPath(directory.resolve("system.db"));
        clearBusinessData(database);
        bundle = ServiceBundle.forDatabase(database);
        facade = ApplicationFacade.create(bundle);
        bundle.session().logout();
        users = bundle.users();
        categories = bundle.categories();
        items = new ItemDaoImpl(database);
        flows = new FlowRecordDaoImpl(database);
        reviews = new ReviewDaoImpl(database);
        logs = new OperationLogDaoImpl(database);
    }

    @AfterEach
    void closeSession() {
        bundle.session().logout();
    }

    /** @return 已注册学生账号的编号 */
    int seedStudent(String username, String nickname) throws BusinessException {
        facade.register(username, PASSWORD, nickname);
        return users.findByUsername(username).orElseThrow().getUserId();
    }

    /** @return 已注册并被提升为管理员的账号编号 */
    int seedAdmin(String username, String nickname) throws BusinessException {
        int userId = seedStudent(username, nickname);
        changeRole(userId, "ADMIN");
        return userId;
    }

    /** @return 新分类编号 */
    int seedCategory(String name) {
        int parent = categories.insert(new Category(name, null, 0));
        return categories.insert(new Category(name, parent, 0));
    }

    /** @return 指定用户登录后的会话快照 */
    SessionUser login(String username) throws BusinessException {
        return facade.login(username, PASSWORD);
    }

    /** 登录后以该身份发布一件物品，返回物品编号。 */
    int publishAs(String username, String title, int categoryId, double price) throws BusinessException {
        login(username);
        return facade.publishItem(ItemForm.builder().title(title).categoryId(categoryId)
                .description("系统测试物品").price(price).tradeType(TradeType.SALE).tags("教材,测试").build());
    }

    ItemForm itemForm(int categoryId, String title, double price) {
        return ItemForm.builder().title(title).categoryId(categoryId)
                .description("系统测试物品").price(price).tradeType(TradeType.SALE).tags("教材,测试").build();
    }

    void changeRole(int userId, String role) {
        executeSql("UPDATE sys_user SET role='" + role + "' WHERE user_id=" + userId);
    }

    /** 直接改动数据库，用于构造并发、禁用等无法经业务接口制造的场景。 */
    void executeSql(String sql) {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        } catch (SQLException failure) {
            throw new AssertionError("系统测试数据构造失败：" + sql, failure);
        }
    }

    /** @return 单值查询结果，用于核对落库行数与字段 */
    long countSql(String sql) {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            return result.next() ? result.getLong(1) : 0;
        } catch (SQLException failure) {
            throw new AssertionError("系统测试查询失败：" + sql, failure);
        }
    }

    /** @return 动作耗时毫秒数，性能基线用 */
    long elapsedMillis(Executable action) throws Throwable {
        long start = System.nanoTime();
        action.execute();
        return (System.nanoTime() - start) / 1_000_000;
    }

    /** 清空迭代一初始化脚本带入的业务数据，仅保留表结构与系统配置。 */
    static void clearBusinessData(DBUtil database) {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
            statement.executeUpdate("DELETE FROM review");
            statement.executeUpdate("DELETE FROM flow_record");
            statement.executeUpdate("DELETE FROM favorite");
            statement.executeUpdate("DELETE FROM item");
            statement.executeUpdate("DELETE FROM category");
            statement.executeUpdate("DELETE FROM operation_log");
            statement.executeUpdate("DELETE FROM sys_user");
            statement.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException failure) {
            throw new AssertionError("清理系统测试数据失败", failure);
        }
    }
}
