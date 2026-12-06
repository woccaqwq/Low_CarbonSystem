package com.campus.recycle.integration;

import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** 集成测试：完整业务闭环（注册→发布→检索→收藏→意向→成交→评价→统计→导出→管理员）。 */
class ResourceCirculationIntegrationTest extends IntegrationFixture {

    @Test
    @DisplayName("完整流转闭环在真实数据库上跑通，信用分与报表同步更新")
    void runsFullCirculationAndRefreshesSessionSnapshot() throws Exception {
        int sellerId = seedStudent("seller01", "卖家");
        int buyerId = seedStudent("buyer01", "买家");
        seedAdmin("admin01", "管理员");
        int categoryId = seedCategory("教材");

        // 发布
        SessionUser seller = login("seller01");
        assertEquals(sellerId, seller.getUserId());
        int itemId = facade.publishItem(itemForm(categoryId, "软件构造教材", 25));
        assertTrue(itemId > 0);
        assertFalse(facade.isFavorite(itemId));
        assertEquals(ItemStatus.ON_SALE, items.findById(itemId).orElseThrow().getStatus());
        facade.logout();

        // 检索与收藏
        login("buyer01");
        assertEquals(1, facade.searchItems(ItemQuery.builder().keyword("软件构造").build()).getTotal());
        facade.favorite(itemId);
        assertTrue(facade.isFavorite(itemId));
        assertEquals(1, facade.myFavorites(1, 100).getTotal());
        int flowId = facade.requestFlow(itemId, "想要这本教材");
        assertEquals(1, facade.myFlows(FlowStatus.PENDING).size());
        facade.logout();

        // 成交
        login("seller01");
        assertEquals(1, facade.myFlows(FlowStatus.PENDING).size());
        facade.confirmDeal(flowId);
        assertEquals(ItemStatus.FLOWED, items.findById(itemId).orElseThrow().getStatus());
        assertEquals(101, users.findById(sellerId).orElseThrow().getCreditScore());
        assertEquals(101, users.findById(buyerId).orElseThrow().getCreditScore());
        facade.logout();

        // 评价与快照刷新
        login("buyer01");
        assertTrue(facade.canReview(flowId));
        facade.submitReview(flowId, 5, "教材保存完好");
        assertFalse(facade.canReview(flowId));
        assertEquals(101, facade.refreshCurrentUser().orElseThrow().getCreditScore());
        assertEquals(0, facade.receivedReviews().size());
        facade.logout();

        login("seller01");
        assertEquals(1, facade.receivedReviews().size());
        assertEquals(103, facade.refreshCurrentUser().orElseThrow().getCreditScore());
        facade.logout();

        // 个人统计与导出
        login("buyer01");
        StatReport personal = facade.myReport(null, null);
        assertEquals(1, personal.getOverview().getCounts().getDealFlowCount());
        assertEquals(0, personal.getOverview().getCounts().getFlowedItemCount());
        assertEquals(0, personal.getOverview().getCounts().getOnSaleItemCount());
        Path csv = facade.exportReport(personal, directory.resolve("personal.csv"));
        String content = Files.readString(csv, StandardCharsets.UTF_8);
        assertTrue(content.startsWith("\uFEFF"));
        assertTrue(content.contains("减排估算"));
        assertTrue(content.contains("已流转物品数"));
        facade.logout();

        // 平台统计、排行与审计
        login("admin01");
        StatReport platform = facade.platformReport(null, null);
        assertEquals(1, platform.getOverview().getCounts().getFlowedItemCount());
        assertTrue(platform.getOverview().getUserCount() >= 3);

        List<ActiveUserStat> ranking = facade.topActiveUsers(10);
        assertEquals(sellerId, ranking.get(0).getUserId());
        assertEquals(3, ranking.get(0).getActivityScore());
        assertEquals(buyerId, ranking.get(1).getUserId());
        assertEquals(2, ranking.get(1).getActivityScore());
        assertTrue(facade.recentLogs(50).stream().anyMatch(log -> "FLOW_CONFIRM".equals(log.getAction())));
        assertFalse(facade.pageUsers("seller", 1, 10).isEmpty());
    }

    @Test
    @DisplayName("管理员违规下架通过 offlineWithReason 保存原因，仅所有者可查询")
    void adminOfflineWritesReasonVisibleOnlyToOwner() throws Exception {
        int sellerId = seedStudent("seller02", "卖家二号");
        seedStudent("buyer02", "买家二号");
        seedAdmin("admin02", "管理员二号");
        int categoryId = seedCategory("数码");

        login("seller02");
        int itemId = facade.publishItem(itemForm(categoryId, "二手键盘", 80));
        facade.logout();

        login("admin02");
        facade.offlineIllegalItem(itemId, "含违规信息");
        facade.logout();

        Item offline = items.findById(itemId).orElseThrow();
        assertEquals(ItemStatus.OFF_SHELF, offline.getStatus());
        assertEquals("含违规信息", items.findOfflineReasonForOwner(itemId, sellerId).orElseThrow());

        login("seller02");
        assertEquals("含违规信息", facade.myOfflineReason(itemId).orElseThrow());
        facade.logout();

        login("buyer02");
        assertTrue(facade.myOfflineReason(itemId).isEmpty());
    }
}
