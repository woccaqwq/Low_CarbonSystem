package com.campus.recycle.system;

import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.StatReport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统级性能基线：在五千条物品的真实库上测量检索、深分页、筛选、报表与排行的响应时间。
 * 用例打 performance 标签，默认测试集不执行；需要出数据时用
 * {@code mvn test -Dtest=PerformanceBaselineTest -Dexcluded.groups=none} 单独运行，
 * 结果同时写入 target/performance-baseline.txt 作为测试报告的数据来源。
 */
@Tag("performance")
@DisplayName("系统测试 · 性能基线（需显式执行）")
class PerformanceBaselineTest extends SystemTestFixture {
    private static final int DATASET_SIZE = 5000;
    private static final String INSERT_ITEM = "INSERT INTO item(owner_id,category_id,title,description,"
            + "price,trade_type,status,tags) VALUES(?,?,?,?,?, 'SALE','ON_SALE',?)";

    @Test
    @DisplayName("五千条物品下检索与报表响应时间满足基线")
    void searchAndReportStayWithinBaseline() throws Throwable {
        int sellerId = seedStudent("seller11", "卖家壬");
        seedAdmin("admin11", "管理员癸");
        int categoryId = seedCategory("批量教材");
        int otherCategoryId = seedCategory("批量数码");
        seedItems(sellerId, categoryId, otherCategoryId, DATASET_SIZE);
        assertEquals(DATASET_SIZE, countSql("SELECT COUNT(*) FROM item"));

        login("seller11");
        long keyword = elapsedMillis(() -> facade.searchItems(ItemQuery.builder().keyword("教材")
                .pageNo(1).pageSize(20).build()));
        long firstPage = elapsedMillis(() -> facade.searchItems(ItemQuery.builder().pageNo(1).pageSize(20).build()));
        long deepPage = elapsedMillis(() -> facade.searchItems(ItemQuery.builder().pageNo(100).pageSize(20).build()));
        long categoryFilter = elapsedMillis(() -> facade.searchItems(ItemQuery.builder()
                .categoryId(otherCategoryId).pageSize(20).build()));
        facade.logout();

        login("admin11");
        long report = elapsedMillis(() -> {
            StatReport snapshot = facade.platformReport(null, null);
            assertEquals(DATASET_SIZE, snapshot.getOverview().getCounts().getItemCount());
        });
        long ranking = elapsedMillis(() -> facade.topActiveUsers(10));
        facade.logout();

        List<String> lines = List.of(
                "数据集物品数: " + DATASET_SIZE,
                "标题关键词检索(第1页): " + keyword + " ms",
                "无条件首页: " + firstPage + " ms",
                "深分页(第100页): " + deepPage + " ms",
                "分类筛选: " + categoryFilter + " ms",
                "平台报表: " + report + " ms",
                "活跃排行: " + ranking + " ms");
        appendRecord(lines);

        assertTrue(keyword < 3000, "关键词检索应低于 3000ms，实际 " + keyword + "ms");
        assertTrue(deepPage < 3000, "深分页应低于 3000ms，实际 " + deepPage + "ms");
        assertTrue(report < 5000, "平台报表应低于 5000ms，实际 " + report + "ms");
        assertTrue(ranking < 3000, "活跃排行应低于 3000ms，实际 " + ranking + "ms");
    }

    /** 批量写入测试数据，模拟长期运行后的库规模。 */
    private void seedItems(int sellerId, int categoryId, int otherCategoryId, int size) {
        try (Connection connection = database.getConnection();
             PreparedStatement insert = connection.prepareStatement(INSERT_ITEM)) {
            connection.setAutoCommit(false);
            for (int index = 1; index <= size; index++) {
                boolean other = index % 10 == 0;
                insert.setInt(1, sellerId);
                insert.setInt(2, other ? otherCategoryId : categoryId);
                insert.setString(3, (other ? "批量数码配件 " : "批量教材 ") + index);
                insert.setString(4, "性能基线测试数据");
                insert.setDouble(5, 10 + index % 90);
                insert.setString(6, other ? "数码,配件" : "教材,批量");
                insert.addBatch();
                if (index % 500 == 0) {
                    insert.executeBatch();
                }
            }
            insert.executeBatch();
            connection.commit();
        } catch (SQLException failure) {
            throw new AssertionError("性能测试数据构造失败", failure);
        }
    }

    private void appendRecord(List<String> lines) {
        try {
            Path target = Path.of("target", "performance-baseline.txt");
            Files.createDirectories(target.getParent());
            StringBuilder text = new StringBuilder();
            text.append("=== ").append(java.time.LocalDateTime.now().withNano(0)).append(" ===\n");
            for (String line : lines) {
                text.append(line).append('\n');
            }
            text.append('\n');
            Files.writeString(target, text.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            throw new AssertionError("性能数据写入失败", failure);
        }
    }

    @Test
    @DisplayName("NFR-01 万条物品下关键词检索、分页与全平台报表")
    void tenThousandItems() throws Throwable {
        int seller = seedStudent("seller12", "发布人");
        seedAdmin("admin12", "管理员");
        seedItems(seller, seedCategory("教材"), seedCategory("数码"), 10000);
        assertEquals(10000, countSql("SELECT COUNT(*) FROM item"));
        login("seller12");
        long queryNanos = System.nanoTime();
        var first = facade.searchItems(ItemQuery.builder().keyword("教材").pageSize(20).build());
        var deep = facade.searchItems(ItemQuery.builder().keyword("教材").pageNo(400).pageSize(20).build());
        queryNanos = System.nanoTime() - queryNanos;
        assertEquals(9000, first.getTotal());
        assertEquals(20, deep.getItems().size());
        assertTrue(deep.getItems().stream().allMatch(i -> i.getTitle().contains("教材")));
        facade.logout();
        login("admin12");
        long reportNanos = System.nanoTime();
        StatReport report = facade.platformReport(null, null);
        reportNanos = System.nanoTime() - reportNanos;
        assertEquals(10000, report.getOverview().getCounts().getItemCount());
        assertEquals(10000, report.getMonths().stream().mapToLong(m -> m.getCounts().getItemCount()).sum());
        appendRecord(List.of("物品 10000，关键词命中 9000，每页 20 条",
                "关键词首页和第 400 页合计 " + queryNanos / 1e6 + " ms",
                "全平台报表 " + reportNanos / 1e6 + " ms"));
        assertTrue(queryNanos <= 1_000_000_000L);
        assertTrue(reportNanos <= 2_000_000_000L);
    }
}
