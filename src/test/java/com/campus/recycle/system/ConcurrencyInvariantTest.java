package com.campus.recycle.system;

import com.campus.recycle.entity.User;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.strategy.StarCreditPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统级并发不变量：多线程同时触发同一业务动作时，状态迁移、信用分与日志不得重复落库。
 * 直接调用 Service（显式传操作人编号），避免全局会话在并发线程间互相覆盖。
 */
@DisplayName("系统测试 · 并发不变量")
class ConcurrencyInvariantTest extends SystemTestFixture {
    private static final int THREADS = 8;

    @Test
    @DisplayName("并发确认同一成交：只有一次生效，信用分与审计日志不重复")
    void concurrentConfirmDealSettlesExactlyOnce() throws Exception {
        int sellerId = seedStudent("seller08", "卖家丙");
        int buyerId = seedStudent("buyer08", "买家丁");
        int categoryId = seedCategory("电子设备");
        int itemId = publishAs("seller08", "旧显示器", categoryId, 200);
        facade.logout();
        login("buyer08");
        int flowId = facade.requestFlow(itemId, "想要显示器");
        facade.logout();

        List<Boolean> outcomes = runConcurrently(() -> bundle.flowService().confirmDeal(flowId, sellerId));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count(), "仅允许一次确认成功");

        assertEquals(FlowStatus.DEAL, flows.findById(flowId).orElseThrow().getStatus());
        assertEquals(ItemStatus.FLOWED, items.findById(itemId).orElseThrow().getStatus());
        assertEquals(101, users.findById(sellerId).map(User::getCreditScore).orElseThrow());
        assertEquals(101, users.findById(buyerId).map(User::getCreditScore).orElseThrow());
        assertEquals(2, countSql("SELECT COUNT(*) FROM operation_log WHERE action='FLOW_CONFIRM'"),
                "买卖双方各一条确认日志，重复确认不得追加");
    }

    @Test
    @DisplayName("并发提交同一评价：只落一条，接收人信用只调整一次")
    void concurrentReviewWritesSingleRow() throws Exception {
        seedStudent("seller09", "卖家戊");
        int buyerId = seedStudent("buyer09", "买家己");
        int categoryId = seedCategory("家具");
        int itemId = publishAs("seller09", "折叠桌", categoryId, 60);
        facade.logout();
        login("buyer09");
        int flowId = facade.requestFlow(itemId, "需要一张桌");
        facade.logout();
        bundle.flowService().confirmDeal(flowId, users.findByUsername("seller09").orElseThrow().getUserId());

        int sellerCreditBefore = users.findById(users.findByUsername("seller09").orElseThrow().getUserId())
                .orElseThrow().getCreditScore();
        List<Boolean> outcomes = runConcurrently(() -> bundle.reviewService()
                .submitReview(flowId, buyerId, 5, "并发评价"));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count(), "同一人同一流转只能评价一次");
        assertEquals(1, countSql("SELECT COUNT(*) FROM review WHERE flow_id=" + flowId));
        int expected = sellerCreditBefore + StarCreditPolicy.getInstance().deltaFor(5);
        assertEquals(expected, users.findById(users.findByUsername("seller09").orElseThrow().getUserId())
                .orElseThrow().getCreditScore(), "信用分只应调整一次");
    }

    @Test
    @DisplayName("并发收藏同一物品：幂等写入，最终只有一条")
    void concurrentFavoriteStaysIdempotent() throws Exception {
        int sellerId = seedStudent("seller10", "卖家庚");
        int buyerId = seedStudent("buyer10", "买家辛");
        int categoryId = seedCategory("文具");
        int itemId = publishAs("seller10", "笔记本", categoryId, 8);
        facade.logout();
        assertTrue(sellerId > 0);

        List<Boolean> outcomes = runConcurrently(() -> bundle.itemService().favorite(itemId, buyerId));
        assertEquals(THREADS, outcomes.stream().filter(Boolean::booleanValue).count(),
                "重复收藏应幂等成功而不是抛异常");
        assertEquals(1, countSql("SELECT COUNT(*) FROM favorite WHERE user_id=" + buyerId
                + " AND item_id=" + itemId));
    }

    /**
     * 以同一时刻起跑并发执行动作，异常计为失败一次。
     * @param action 待并发执行的动作 @return 与线程数一致的成功标记
     */
    private List<Boolean> runConcurrently(ConcurrentAction action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < THREADS; index++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        action.run();
                        return true;
                    } catch (BusinessException expected) {
                        return false;
                    }
                }));
            }
            start.countDown();
            List<Boolean> outcomes = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface ConcurrentAction {
        void run() throws BusinessException;
    }

    @Test
    void concurrentPublishCreatesOnlyOneItemAndAudit() throws Exception {
        seedStudent("publisher", "发布人");
        int child = seedCategory("教材");
        var owner = login("publisher");
        var form = itemForm(child, "并发发布", 1);
        var outcomes = runConcurrently(() -> bundle.itemService().publish(form, owner));
        assertEquals(1, outcomes.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, countSql("SELECT count(*) FROM item"));
        assertEquals(1, countSql("SELECT count(*) FROM operation_log WHERE action='ITEM_PUBLISH'"));
    }
}
