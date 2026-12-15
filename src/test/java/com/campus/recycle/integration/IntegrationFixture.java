package com.campus.recycle.integration;

import com.campus.recycle.application.ApplicationFacade;
import com.campus.recycle.application.ServiceBundle;
import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.impl.FlowRecordDaoImpl;
import com.campus.recycle.dao.impl.ItemDaoImpl;
import com.campus.recycle.dao.impl.OperationLogDaoImpl;
import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.ItemForm;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.enums.TradeType;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.util.DBUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 集成测试夹具：每个测试使用独立的 SQLite 文件，经 {@link ServiceBundle#forDatabase} 装配真实
 * DAO、Service 与门面，不使用内存桩，验证跨层行为。
 */
abstract class IntegrationFixture {
    /** 测试统一口令：满足 6–20 位且含字母与数字 */
    static final String PASSWORD = "abc12345";

    @TempDir
    Path directory;

    DBUtil database;
    ServiceBundle bundle;
    ApplicationFacade facade;
    UserDao users;
    ItemDao items;
    FlowRecordDao flows;
    CategoryDao categories;
    OperationLogDao logs;

    @BeforeEach
    void openFixture() {
        database = DBUtil.forPath(directory.resolve("integration.db"));
        clearBusinessData(database);
        bundle = ServiceBundle.forDatabase(database);
        facade = ApplicationFacade.create(bundle);
        bundle.session().logout();
        users = bundle.users();
        items = new ItemDaoImpl(database);
        flows = new FlowRecordDaoImpl(database);
        categories = bundle.categories();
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
        return categories.insert(new Category(name, seedRoot(name + "大类"), 0));
    }

    int seedRoot(String name) {
        return categories.insert(new Category(name, null, 0));
    }

    /** @return 指定用户登录后的会话快照 */
    SessionUser login(String username) throws BusinessException {
        return facade.login(username, PASSWORD);
    }

    ItemForm itemForm(int categoryId, String title, double price) {
        return ItemForm.builder().title(title).categoryId(categoryId)
                .description("集成测试物品").price(price).tradeType(TradeType.SALE).tags("测试").build();
    }

    void changeRole(int userId, String role) {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE sys_user SET role='" + role + "' WHERE user_id=" + userId);
        } catch (SQLException failure) {
            throw new AssertionError("调整测试账号角色失败", failure);
        }
    }

    /** 直接改动数据库字段，用于构造"评价窗口已过期"等无法经业务接口制造的场景。 */
    void executeSql(String sql) {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        } catch (SQLException failure) {
            throw new AssertionError("测试数据构造失败", failure);
        }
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
            throw new AssertionError("清理测试数据失败", failure);
        }
    }
}
