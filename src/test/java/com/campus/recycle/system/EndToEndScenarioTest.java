package com.campus.recycle.system;

import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.OperationLog;
import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.support.LogAction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统级场景测试：按"界面调用顺序"串联完整业务链，验证跨模块结果一致、权限边界与审计留痕。
 * 与集成测试的区别是关注端到端业务结论（报表口径、状态终态、导出内容），而非单个接口的入参校验。
 */
@DisplayName("系统测试 · 端到端业务场景")
class EndToEndScenarioTest extends SystemTestFixture {

    @Test
    @DisplayName("学生完整旅程：发布→检索→收藏→意向→成交→评价→报表→导出")
    void completeStudentJourneyKeepsReportsConsistent() throws Exception {
        int sellerId = seedStudent("seller01", "卖家甲");
        int buyerId = seedStudent("buyer01", "买家乙");
        seedAdmin("admin01", "管理员丙");
        int categoryId = seedCategory("教材书籍");

        int soldItemId = publishAs("seller01", "数据结构教材", categoryId, 25);
        facade.publishItem(itemForm(categoryId, "操作系统笔记", 12));
        facade.logout();

        login("buyer01");
        PageResult<Item> found = facade.searchItems(ItemQuery.builder().keyword("数据结构").build());
        assertEquals(1, found.getTotal(), "关键词检索应只命中标题含「数据结构」的物品");
        facade.favorite(soldItemId);
        assertTrue(facade.isFavorite(soldItemId));
        assertEquals(1, facade.myFavorites(1, 20).getTotal());
        int flowId = facade.requestFlow(soldItemId, "想要这本教材");
        facade.logout();

        login("seller01");
        facade.confirmDeal(flowId);
        facade.submitReview(flowId, 5, "爽快买家");
        facade.logout();

        login("buyer01");
        facade.submitReview(flowId, 4, "书很新");
        SessionUser refreshedBuyer = facade.refreshCurrentUser().orElseThrow();
        assertEquals(103, refreshedBuyer.getCreditScore(),
                "成交 +1 与收到 5 星评价 +2 都应体现到刷新后的信用分");

        StatReport buyerReport = facade.myReport(null, null);
        assertEquals(1, buyerReport.getDealFlowCount(), "买家个人口径应含 1 条成交");
        assertEquals(0, buyerReport.getOverview().getCounts().getOnSaleItemCount(), "买家未发布物品");
        facade.logout();

        login("seller01");
        StatReport sellerReport = facade.myReport(null, null);
        assertEquals(1, sellerReport.getFlowedItemCount());
        assertEquals(1, sellerReport.getOverview().getCounts().getOnSaleItemCount());
        assertEquals(103, facade.currentUser().orElseThrow().getCreditScore(),
                "卖家同样应累计成交 +1 与收到 4 星评价 +2");
        Path csv = directory.resolve("seller-report.csv");
        assertEquals(csv.toAbsolutePath(), facade.exportReport(sellerReport, csv).toAbsolutePath());
        String text = Files.readString(csv, StandardCharsets.UTF_8).replace("\uFEFF", "");
        assertTrue(text.contains("\"已流转物品数\",1"), "导出内容应含已流转物品数行");
        assertTrue(text.contains("\"统计项\",\"数值\",\"说明\""), "导出内容应含固定表头");
        facade.logout();

        login("admin01");
        StatReport platform = facade.platformReport(null, null);
        assertEquals(3, platform.getOverview().getUserCount(), "平台口径应含卖家、买家与管理员");
        assertEquals(1, platform.getDealFlowCount());
        assertEquals(1, platform.getFlowedItemCount());
        List<ActiveUserStat> ranking = facade.topActiveUsers(10);
        assertEquals(sellerId, ranking.get(0).getUserId(), "卖家：成交 1×2 + 发布 2 = 4，应排第一");
        assertEquals(4, ranking.get(0).getActivityScore());
        assertEquals(buyerId, ranking.get(1).getUserId());
        assertEquals(2, ranking.get(1).getActivityScore());
        assertEquals(2, facade.recentLogs(100).stream()
                        .filter(log -> LogAction.FLOW_CONFIRM.name().equals(log.getAction())).count(),
                "一次成交应产生买卖双方各一条确认日志");
    }

    @Test
    @DisplayName("管理员违规下架：原因只对所有者可见且写入审计日志")
    void adminOfflineKeepsReasonVisibleOnlyToOwner() throws Exception {
        seedStudent("seller02", "卖家丁");
        seedStudent("buyer02", "路人戊");
        seedAdmin("admin02", "管理员己");
        int categoryId = seedCategory("数码产品");
        int itemId = publishAs("seller02", "二手充电宝", categoryId, 40);
        facade.logout();

        login("admin02");
        facade.offlineIllegalItem(itemId, "存在安全隐患");
        List<OperationLog> offlineLogs = facade.recentLogs(20).stream()
                .filter(log -> LogAction.ADMIN_OFFLINE.name().equals(log.getAction())).toList();
        assertEquals(1, offlineLogs.size());
        assertTrue(offlineLogs.get(0).getDetail().contains("存在安全隐患"));
        facade.logout();

        login("seller02");
        assertEquals("存在安全隐患", facade.myOfflineReason(itemId).orElseThrow());
        assertEquals(ItemStatus.OFF_SHELF, facade.itemDetail(itemId).orElseThrow().getStatus());
        facade.logout();

        login("buyer02");
        assertTrue(facade.myOfflineReason(itemId).isEmpty(), "非所有者不得看到下架原因");
    }

    @Test
    @DisplayName("分类维护：重名拒绝、启用停用生效、被引用禁止删除")
    void categoryMaintenanceProtectsReferencedCategory() throws Exception {
        seedStudent("seller03", "卖家庚");
        seedAdmin("admin03", "管理员辛");
        int categoryId = seedCategory("旧书");
        int itemId = publishAs("seller03", "线性代数", categoryId, 18);
        assertTrue(itemId > 0);
        facade.logout();

        login("admin03");
        BusinessException duplicated = assertThrows(BusinessException.class,
                () -> facade.createCategory("旧书", null, 1));
        assertEquals(ErrorCode.CATEGORY_NAME_DUPLICATED, duplicated.getCode());

        int emptyCategory = facade.createCategory("闲置乐器", null, 5);
        assertTrue(facade.allCategories().stream().anyMatch(c -> c.getCategoryId() == emptyCategory));
        facade.deleteCategory(emptyCategory);
        assertTrue(facade.allCategories().stream().noneMatch(c -> c.getCategoryId() == emptyCategory));

        BusinessException inUse = assertThrows(BusinessException.class, () -> facade.deleteCategory(categoryId));
        assertEquals(ErrorCode.CATEGORY_IN_USE, inUse.getCode());

        facade.setCategoryEnabled(categoryId, false);
        assertFalse(facade.allCategories().stream()
                .filter(c -> c.getCategoryId() == categoryId).findFirst().orElseThrow().isEnabled());
        facade.logout();

        login("seller03");
        assertTrue(facade.enabledCategories().stream().noneMatch(c -> c.getCategoryId() == categoryId),
                "停用分类不应出现在发布与筛选的可选列表");
    }

    @Test
    @DisplayName("账号被禁用后：会话刷新即失效，后续用例全部拒绝")
    void disabledAccountLosesSessionOnRefresh() throws Exception {
        int studentId = seedStudent("seller04", "学生壬");
        seedAdmin("admin04", "管理员癸");
        int categoryId = seedCategory("生活用品");
        publishAs("seller04", "台灯", categoryId, 30);

        executeSql("UPDATE sys_user SET status=1 WHERE user_id=" + studentId);
        assertTrue(facade.refreshCurrentUser().isEmpty(), "账号已禁用时刷新应清空会话");
        assertFalse(facade.isLoggedIn());
        BusinessException denied = assertThrows(BusinessException.class, () -> facade.myItems(1, 20));
        assertEquals(ErrorCode.PERMISSION_DENIED, denied.getCode());
    }

    @Test
    @DisplayName("取消意向：双方可见终态，取消原因进入审计日志")
    void cancelFlowKeepsTerminalStateAndAuditTrail() throws Exception {
        seedStudent("seller05", "卖家子");
        seedStudent("buyer05", "买家丑");
        seedAdmin("admin05", "管理员寅");
        int categoryId = seedCategory("运动器材");
        int itemId = publishAs("seller05", "瑜伽垫", categoryId, 22);
        facade.logout();

        login("buyer05");
        int flowId = facade.requestFlow(itemId, "想买");
        assertThrows(BusinessException.class, () -> facade.cancelFlow(flowId, "　 "));
        assertThrows(BusinessException.class, () -> facade.cancelFlow(flowId, "字".repeat(201)));
        assertEquals(1, facade.myFlows(FlowStatus.PENDING).size());
        facade.cancelFlow(flowId, "临时不需要了");
        List<FlowRecord> cancelled = facade.myFlows(FlowStatus.CANCELLED);
        assertEquals(1, cancelled.size());
        assertEquals(FlowStatus.CANCELLED, cancelled.get(0).getStatus());
        facade.logout();

        login("admin05");
        assertEquals(1, facade.recentLogs(100).stream()
                        .filter(log -> LogAction.FLOW_CANCEL.name().equals(log.getAction())).count(),
                "取消意向应写入审计日志");
        facade.logout();

        login("seller05");
        assertEquals(1, facade.myFlows(FlowStatus.CANCELLED).size(), "卖家同样应看到已取消记录");
        assertEquals(ItemStatus.ON_SALE, facade.itemDetail(itemId).orElseThrow().getStatus(),
                "取消意向后物品应回到可继续交易状态");
    }

    @Test
    @DisplayName("报表快照不可变：导出后再次查询不影响已取快照")
    void reportSnapshotStaysStableAfterExport() throws Exception {
        seedStudent("seller06", "卖家寅");
        seedAdmin("admin06", "管理员卯");
        int categoryId = seedCategory("工具");
        publishAs("seller06", "螺丝刀套装", categoryId, 15);
        facade.logout();

        login("admin06");
        StatReport first = facade.platformReport(null, null);
        long onSaleBefore = first.getOverview().getCounts().getOnSaleItemCount();
        facade.logout();

        login("seller06");
        facade.publishItem(itemForm(categoryId, "扳手", 20));
        facade.logout();

        login("admin06");
        StatReport second = facade.platformReport(null, null);
        assertEquals(onSaleBefore + 1, second.getOverview().getCounts().getOnSaleItemCount());
        assertEquals(onSaleBefore, first.getOverview().getCounts().getOnSaleItemCount(),
                "已获取的报表快照不应随后续写入变化");
        assertNotNull(first.getOverview());
    }
}
