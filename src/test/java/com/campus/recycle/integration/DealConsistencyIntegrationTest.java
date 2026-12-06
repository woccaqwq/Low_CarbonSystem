package com.campus.recycle.integration;

import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.impl.OperationLogDaoImpl;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.entity.enums.TradeType;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.DataAccessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.impl.FlowServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;

/** 集成测试：跨层事务原子性与业务幂等守卫。 */
class DealConsistencyIntegrationTest extends IntegrationFixture {

    @Test
    @DisplayName("重复确认成交被拒绝且不会二次加分")
    void duplicateConfirmDoesNotDoubleAward() throws Exception {
        seedStudent("seller01", "卖家");
        seedStudent("buyer01", "买家");
        int categoryId = seedCategory("教材");
        login("seller01");
        int itemId = facade.publishItem(itemForm(categoryId, "教材", 10));
        facade.logout();
        login("buyer01");
        int flowId = facade.requestFlow(itemId, "想要");
        facade.logout();
        login("seller01");
        facade.confirmDeal(flowId);

        BusinessException again = assertThrows(BusinessException.class, () -> facade.confirmDeal(flowId));
        assertEquals(ErrorCode.FLOW_STATUS_ILLEGAL, again.getCode());
        assertEquals(101, users.findByUsername("seller01").orElseThrow().getCreditScore());
        assertEquals(101, users.findByUsername("buyer01").orElseThrow().getCreditScore());
        assertEquals(1, facade.myFlows(FlowStatus.DEAL).size());
    }

    @Test
    @DisplayName("重复评价与超期评价被拒绝")
    void duplicateAndExpiredReviewAreRejected() throws Exception {
        seedStudent("seller01", "卖家");
        int buyerId = seedStudent("buyer01", "买家");
        int categoryId = seedCategory("教材");
        login("seller01");
        int itemId = facade.publishItem(itemForm(categoryId, "教材", 10));
        facade.logout();
        login("buyer01");
        int flowId = facade.requestFlow(itemId, "想要");
        facade.logout();
        login("seller01");
        facade.confirmDeal(flowId);
        facade.logout();

        login("buyer01");
        facade.submitReview(flowId, 4, "不错");
        assertFalse(facade.canReview(flowId));
        BusinessException duplicated = assertThrows(BusinessException.class,
                () -> facade.submitReview(flowId, 4, "再评一次"));
        assertEquals(ErrorCode.REVIEW_NOT_ALLOWED, duplicated.getCode());
        facade.logout();

        // 把成交时间推到七天窗口之外，另一方的评价资格随之失效
        executeSql("UPDATE flow_record SET finished_at=datetime('now','-10 days','localtime') WHERE flow_id="
                + flowId);
        login("seller01");
        assertFalse(facade.canReview(flowId));
        BusinessException expired = assertThrows(BusinessException.class,
                () -> facade.submitReview(flowId, 5, "过期评价"));
        assertEquals(ErrorCode.REVIEW_NOT_ALLOWED, expired.getCode());
        assertEquals(101, users.findById(buyerId).orElseThrow().getCreditScore());
        assertEquals(103, users.findByUsername("seller01").orElseThrow().getCreditScore());
    }

    @Test
    @DisplayName("成交末端写入失败时，流转、物品与双方信用整体回滚")
    void failedSettlementRollsBackEveryTable() throws Exception {
        int sellerId = seedStudent("seller01", "卖家");
        int buyerId = seedStudent("buyer01", "买家");
        seedCategory("教材");
        Item item = new Item();
        item.setOwnerId(sellerId);
        item.setTitle("待结算物品");
        item.setTradeType(TradeType.EXCHANGE);
        int itemId = items.insert(item);
        int flowId = flows.insert(new FlowRecord(itemId, sellerId, buyerId, TradeType.EXCHANGE, "意向"));

        FlowServiceImpl failingService = new FlowServiceImpl(database, flows, items, users,
                failingLogDao());

        assertThrows(DataAccessException.class, () -> failingService.confirmDeal(flowId, sellerId));
        assertEquals(FlowStatus.PENDING, flows.findById(flowId).orElseThrow().getStatus());
        assertEquals(ItemStatus.ON_SALE, items.findById(itemId).orElseThrow().getStatus());
        assertEquals(100, users.findById(sellerId).orElseThrow().getCreditScore());
        assertEquals(100, users.findById(buyerId).orElseThrow().getCreditScore());
        assertTrue(logs.findRecent(20).stream().noneMatch(log -> "FLOW_CONFIRM".equals(log.getAction())));
    }

    /** 事务内的日志写入固定失败，用于验证结算整体回滚。 */
    private OperationLogDao failingLogDao() {
        OperationLogDao delegate = new OperationLogDaoImpl(database);
        return (OperationLogDao) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{OperationLogDao.class}, (proxy, method, args) -> {
                    boolean transactionalInsert = "insert".equals(method.getName())
                            && args != null && args.length == 2 && args[0] instanceof Connection;
                    if (transactionalInsert) {
                        throw new DataAccessException("模拟日志写入失败", new SQLException("forced failure"));
                    }
                    try {
                        return method.invoke(delegate, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
    }
}
