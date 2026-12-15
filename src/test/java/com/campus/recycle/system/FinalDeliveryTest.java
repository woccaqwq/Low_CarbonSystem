package com.campus.recycle.system;

import com.campus.recycle.entity.StatReport;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import java.nio.file.Files;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class FinalDeliveryTest extends SystemTestFixture {
    private static void denied(Executable call) {
        assertEquals(ErrorCode.PERMISSION_DENIED, assertThrows(BusinessException.class, call).getCode());
    }

    @Test
    void staleAdminCannotGenerateOrExport() {
        int id = seedAdmin("adminA", "管理员");
        var old = login("adminA");
        var snapshot = facade.platformReport(null, null);
        changeRole(id, "STUDENT");
        denied(() -> bundle.statService().buildPlatformReport(null, null, old));
        denied(() -> facade.platformReport(null, null));
        denied(() -> facade.exportReport(snapshot, directory.resolve("revoked.csv")));
        changeRole(id, "ADMIN");
        login("adminA");
        executeSql("UPDATE sys_user SET status=1");
        denied(() -> bundle.statService().buildPlatformReport(null, null, old));
        denied(() -> facade.platformReport(null, null));
        assertFalse(Files.exists(directory.resolve("revoked.csv")));
    }

    @Test
    void switchingUserOrReloggingInvalidatesExistingExports() throws Exception {
        seedStudent("studentA", "甲");
        seedStudent("studentB", "乙");
        publishAs("studentA", "甲发布", seedCategory("文具"), 8);
        var personal = facade.myReport(null, null);
        var target = directory.resolve("mine.csv");
        facade.logout();
        login("studentB");
        denied(() -> facade.exportReport(personal, target));
        assertFalse(Files.exists(target));
        assertEquals(0, facade.myReport(null, null).getOverview().getCounts().getItemCount());
        login("studentA");
        denied(() -> facade.exportReport(personal, target));
        var fresh = facade.myReport(null, null);
        facade.exportReport(fresh, target);
        byte[] original = Files.readAllBytes(target);
        assertEquals(ErrorCode.CSV_EXPORT_FAILED, assertThrows(BusinessException.class,
                () -> facade.exportReport(fresh, target)).getCode());
        assertArrayEquals(original, Files.readAllBytes(target));
    }

    @Test
    void disabledAccountCannotWriteThroughPreviouslyObtainedServices() {
        int seller = seedStudent("sellerA", "甲");
        int buyer = seedStudent("buyerA", "乙");
        int category = seedCategory("文具");
        int id = publishAs("sellerA", "旧书", category, 10);
        var owner = facade.currentUser().orElseThrow();
        login("buyerA");
        int flow = facade.requestFlow(id, "");
        facade.favorite(id);
        executeSql("UPDATE sys_user SET status=1");
        var form = itemForm(category, "新书", 1);
        denied(() -> bundle.itemService().publish(form, owner));
        denied(() -> bundle.itemService().update(id, form, owner));
        denied(() -> bundle.itemService().offline(id, owner));
        denied(() -> bundle.itemService().favorite(id, buyer));
        denied(() -> bundle.itemService().unfavorite(id, buyer));
        denied(() -> bundle.flowService().requestFlow(id, buyer, ""));
        denied(() -> bundle.flowService().confirmDeal(flow, seller));
        denied(() -> bundle.flowService().cancelFlow(flow, buyer, "撤回"));
        denied(() -> bundle.userService().changePassword(buyer, PASSWORD, "next1234"));
        denied(() -> facade.unfavorite(id));
        assertFalse(facade.isLoggedIn());
        assertEquals(1, countSql("SELECT COUNT(*) FROM favorite"));
        assertEquals(1, countSql("SELECT COUNT(*) FROM flow_record WHERE status='PENDING'"));
        assertEquals(1, countSql("SELECT COUNT(*) FROM item WHERE title='旧书' AND status='ON_SALE'"));
        assertEquals("用户名或密码错误", assertThrows(BusinessException.class, () -> login("buyerA")).getMessage());
    }

    @Test
    void disabledReviewerAndExpiredWindowAreRejected() {
        seedStudent("sellerA", "甲");
        int buyer = seedStudent("buyerA", "乙");
        int item = publishAs("sellerA", "教材", seedCategory("教材"), 12);
        login("buyerA");
        int flow = facade.requestFlow(item, "");
        login("sellerA");
        facade.confirmDeal(flow);
        executeSql("UPDATE sys_user SET status=1 WHERE user_id=" + buyer);
        denied(() -> bundle.reviewService().submitReview(flow, buyer, 5, "好"));
        executeSql("UPDATE flow_record SET finished_at=datetime('now','localtime','-7 days','-1 hour')");
        assertFalse(facade.canReview(flow));
        assertThrows(BusinessException.class, () -> facade.submitReview(flow, 5, "好"));
        assertEquals(0, countSql("SELECT COUNT(*) FROM review"));
    }

    @Test
    void dateBoundsAndCoefficientsAgreeAcrossRankingMonthsAndCsv() throws Exception {
        int seller = seedStudent("sellerA", "甲");
        seedStudent("buyerA", "乙");
        seedAdmin("adminA", "管理员");
        int item = publishAs("sellerA", "教材", seedCategory("教材"), 12);
        login("buyerA");
        int flow = facade.requestFlow(item, "");
        login("sellerA");
        facade.confirmDeal(flow);
        executeSql("UPDATE item SET created_at='2024-12-31 23:59:59'");
        executeSql("UPDATE flow_record SET finished_at='2025-01-01 00:00:00'");
        LocalDate day = LocalDate.of(2025, 1, 1);
        var personal = facade.myReport(null, day);
        assertEquals(24, personal.getMonths().size());
        assertEquals(1, personal.getMonths().get(11).getCounts().getFlowedItemCount());
        assertEquals(1, personal.getMonths().get(12).getCounts().getDealFlowCount());
        assertTrue(personal.getEstimatedSavings().isEmpty());
        executeSql("INSERT INTO sys_config(config_key,config_value) VALUES('stat.savings.per_item_yuan','8.25')");
        executeSql("UPDATE sys_config SET config_value='3.5' WHERE config_key='stat.co2.per_item_kg'");
        assertEquals("8.25", facade.myReport(null, null).getEstimatedSavings().orElseThrow().toPlainString());
        login("adminA");
        var rank = facade.topActiveUsers(10, day, day);
        assertTrue(rank.stream().allMatch(row -> row.getActivityScore() == 2));
        assertEquals(2, rank.size());
        assertEquals(seller, facade.topActiveUsers(10, null, day.minusDays(1)).get(0).getUserId());
        assertEquals(1, facade.topActiveUsers(10, null, day.minusDays(1)).get(0).getActivityScore());
        assertEquals(3, facade.topActiveUsers(10).get(0).getActivityScore());
        assertEquals(0, facade.topActiveUsers(10, day.plusDays(1), null).get(0).getActivityScore());
        assertThrows(BusinessException.class, () -> facade.topActiveUsers(10, day, day.minusDays(1)));
        StatReport all = facade.platformReport(null, null);
        assertEquals(3.5, all.getCo2SavedKg());
        assertEquals(1, all.getCategories().stream().mapToLong(c -> c.getCounts().getDealFlowCount()).sum());
        assertEquals(1, all.getMonths().stream().mapToLong(m -> m.getCounts().getDealFlowCount()).sum());
        var csv = Files.readString(facade.exportReport(all, directory.resolve("stats.csv")));
        assertTrue(csv.contains("\"节约金额估算(元)\",8.25,"));
        assertTrue(csv.contains("月份：2024-12"));
        assertTrue(csv.contains("月份：2025-01"));
        executeSql("UPDATE sys_config SET config_value='-1' WHERE config_key='stat.savings.per_item_yuan'");
        assertEquals(ErrorCode.CONFIG_INVALID, assertThrows(BusinessException.class,
                () -> facade.platformReport(null, null)).getCode());
    }
}
