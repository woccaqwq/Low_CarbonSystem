package com.campus.recycle.system;

import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 系统级权限矩阵：把所有管理员用例放在同一张表里，分别以"未登录 / 学生 / 管理员"身份调用，
 * 验证拒绝面完整（不漏一个入口）且合法管理员不受影响。新增管理员用例时应同步补一行。
 */
@DisplayName("系统测试 · 角色与用例权限矩阵")
class AccessControlMatrixTest extends SystemTestFixture {

    /** 一个待验证的管理员用例 */
    private record AdminUseCase(String name, FacadeCall call) { }

    @FunctionalInterface
    private interface FacadeCall {
        void run() throws BusinessException;
    }

    private int categoryId;
    private int itemId;
    private int studentId;

    @BeforeEach
    void seedBusinessData() throws Exception {
        studentId = seedStudent("student07", "学生甲");
        seedAdmin("admin07", "管理员乙");
        categoryId = seedCategory("图书");
        itemId = publishAs("student07", "高等数学", categoryId, 20);
        facade.logout();
    }

    /** 全部管理员用例；参数在守卫之后才被使用，因此拒绝场景无需构造真实目标。 */
    private List<AdminUseCase> adminUseCases() {
        return List.of(
                new AdminUseCase("分类全量列表", () -> facade.allCategories()),
                new AdminUseCase("分类新增", () -> facade.createCategory("临时分类", null, 1)),
                new AdminUseCase("分类改名", () -> facade.updateCategory(categoryId, "图书改名", null, 2)),
                new AdminUseCase("分类启停", () -> facade.setCategoryEnabled(categoryId, true)),
                new AdminUseCase("分类删除", () -> {
                    int empty = facade.createCategory("待删分类", null, 9);
                    facade.deleteCategory(empty);
                }),
                new AdminUseCase("用户分页", () -> facade.pageUsers("", 1, 20)),
                new AdminUseCase("违规下架", () -> facade.offlineIllegalItem(itemId, "违规信息")),
                new AdminUseCase("账号启停", () -> facade.toggleUserStatus(studentId, true)),
                new AdminUseCase("操作日志", () -> facade.recentLogs(10)),
                new AdminUseCase("活跃用户排行", () -> facade.topActiveUsers(10)),
                new AdminUseCase("平台报表", () -> facade.platformReport(null, null)));
    }

    @ParameterizedTest(name = "以 {0} 身份调用管理员用例应全部拒绝")
    @ValueSource(strings = {"anonymous", "student"})
    @DisplayName("未登录与学生的拒绝面覆盖全部管理员用例")
    void deniesEveryAdminUseCase(String role) throws Exception {
        if ("student".equals(role)) {
            login("student07");
        }
        for (AdminUseCase useCase : adminUseCases()) {
            try {
                useCase.call().run();
                fail("用例「" + useCase.name() + "」在 " + role + " 身份下未拒绝");
            } catch (BusinessException failure) {
                assertEquals(ErrorCode.PERMISSION_DENIED, failure.getCode(),
                        "用例「" + useCase.name() + "」应以无权限拒绝，实际：" + failure.getCode());
            }
        }
        facade.logout();
    }

    @Test
    @DisplayName("管理员身份下全部管理员用例均可执行")
    void adminCanExecuteEveryAdminUseCase() throws Exception {
        login("admin07");
        for (AdminUseCase useCase : adminUseCases()) {
            try {
                useCase.call().run();
            } catch (BusinessException failure) {
                fail("管理员执行用例「" + useCase.name() + "」失败：" + failure.getCode()
                        + " / " + failure.getMessage());
            }
        }
    }

    @Test
    @DisplayName("管理员快照过期：降级为学生后事务内复核立即失效")
    void revokedAdminSnapshotIsRejectedInsideTransaction() throws Exception {
        int adminId = users.findByUsername("admin07").orElseThrow().getUserId();
        login("admin07");
        changeRole(adminId, "STUDENT");

        BusinessException denied = org.junit.jupiter.api.Assertions.assertThrows(BusinessException.class,
                () -> facade.recentLogs(10));
        assertEquals(ErrorCode.PERMISSION_DENIED, denied.getCode(),
                "事务内复核应拦下已降级的快照，而不是信任会话中的角色");
    }

    @Test
    @DisplayName("禁用账号的管理员快照同样失效")
    void disabledAdminAccountIsRejected() throws Exception {
        int adminId = users.findByUsername("admin07").orElseThrow().getUserId();
        login("admin07");
        executeSql("UPDATE sys_user SET status=1 WHERE user_id=" + adminId);

        BusinessException denied = org.junit.jupiter.api.Assertions.assertThrows(BusinessException.class,
                () -> facade.pageUsers("", 1, 20));
        assertEquals(ErrorCode.PERMISSION_DENIED, denied.getCode());
    }
}
