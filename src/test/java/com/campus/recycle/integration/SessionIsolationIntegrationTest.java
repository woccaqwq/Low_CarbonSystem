package com.campus.recycle.integration;

import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 集成测试：会话身份唯一来源、未登录与越权拦截，以及快照失效处理。 */
class SessionIsolationIntegrationTest extends IntegrationFixture {

    @Test
    @DisplayName("未登录调用任何业务用例都被拒绝")
    void deniesAnonymousUseCases() {
        assertDenied(() -> facade.myItems(1, 20));
        assertDenied(() -> facade.searchItems(ItemQuery.builder().build()));
        assertDenied(() -> facade.publishItem(itemForm(1, "物品", 1)));
        assertDenied(() -> facade.favorite(1));
        assertDenied(() -> facade.requestFlow(1, "留言"));
        assertDenied(() -> facade.myFlows(null));
        assertDenied(() -> facade.myReport(null, null));
        assertDenied(() -> facade.platformReport(null, null));
        assertDenied(() -> facade.recentLogs(10));
        assertDenied(() -> facade.pageUsers(null, 1, 10));
        assertDenied(() -> facade.topActiveUsers(5));
        assertDenied(() -> facade.enabledCategories());
        assertDenied(() -> facade.allCategories());
        assertDenied(() -> facade.changePassword("abc12345", "newpass123"));
    }

    @Test
    @DisplayName("学生账号无法调用管理员用例")
    void deniesStudentAdminEndpoints() throws Exception {
        seedStudent("student01", "学生一");
        seedAdmin("admin01", "管理员一");
        seedCategory("教材");
        login("student01");

        assertDenied(() -> facade.platformReport(null, null), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.pageUsers(null, 1, 10), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.recentLogs(10), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.topActiveUsers(5), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.allCategories(), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.offlineIllegalItem(1, "违规"), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.toggleUserStatus(1, false), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.createCategory("新分类", null, 0), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.setCategoryEnabled(1, false), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.deleteCategory(1), ErrorCode.PERMISSION_DENIED);
        // 个人报表仍可用，范围由会话决定
        assertNotNull(facade.myReport(null, null));
    }

    @Test
    @DisplayName("收藏、意向与统计身份取自会话，不能由界面指定他人")
    void sessionIdentityCannotBeSpoofed() throws Exception {
        seedStudent("seller01", "卖家");
        int buyerId = seedStudent("buyer01", "买家");
        seedStudent("other01", "旁人");
        int categoryId = seedCategory("教材");

        login("seller01");
        int itemId = facade.publishItem(itemForm(categoryId, "闲置教材", 10));

        // 卖家不能对自己发布的物品发起意向
        assertDenied(() -> facade.requestFlow(itemId, "自买"), ErrorCode.ITEM_OWN_SELF);
        facade.logout();

        login("buyer01");
        facade.favorite(itemId);
        facade.requestFlow(itemId, "想要");
        assertEquals(1, facade.myFavorites(1, 100).getTotal());
        assertTrue(facade.isFavorite(itemId));
        assertEquals(buyerId, facade.myFlows(null).get(0).getBuyerId());
        facade.logout();

        login("other01");
        assertEquals(0, facade.myFavorites(1, 100).getTotal());
        assertFalse(facade.isFavorite(itemId));
        assertEquals(0, facade.myFlows(null).size());
        // 旁人不能修改、下架他人的物品
        assertDenied(() -> facade.updateItem(itemId, itemForm(categoryId, "改名", 1)),
                ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.offlineItem(itemId), ErrorCode.PERMISSION_DENIED);
    }

    @Test
    @DisplayName("管理员快照过期后在事务内被复核，权限立即失效")
    void staleAdminSnapshotIsRechecked() throws Exception {
        int adminId = seedAdmin("admin01", "管理员一");
        seedStudent("student01", "学生一");
        seedCategory("教材");
        login("admin01");

        changeRole(adminId, "STUDENT");
        assertDenied(() -> facade.recentLogs(10), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.pageUsers(null, 1, 10), ErrorCode.PERMISSION_DENIED);
        assertDenied(() -> facade.topActiveUsers(5), ErrorCode.PERMISSION_DENIED);
    }

    @Test
    @DisplayName("账号被禁用后刷新会话会清空登录状态")
    void refreshClearsSessionWhenAccountDisabled() throws Exception {
        int studentId = seedStudent("student01", "学生一");
        SessionUser session = login("student01");
        assertTrue(facade.isLoggedIn());
        assertEquals(100, session.getCreditScore());

        executeSql("UPDATE sys_user SET status=1 WHERE user_id=" + studentId);
        assertTrue(facade.refreshCurrentUser().isEmpty());
        assertFalse(facade.isLoggedIn());
        assertDenied(() -> facade.myItems(1, 20));
    }

    private static void assertDenied(ThrowingCall call) {
        assertDenied(call, ErrorCode.PERMISSION_DENIED);
    }

    private static void assertDenied(ThrowingCall call, ErrorCode expected) {
        BusinessException failure = assertThrows(BusinessException.class, call::invoke);
        assertEquals(expected, failure.getCode());
    }

    @FunctionalInterface
    private interface ThrowingCall {
        void invoke() throws BusinessException;
    }
}
