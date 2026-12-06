package com.campus.recycle.service.impl;

import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.LogAction;
import java.sql.Connection;
import java.util.Objects;

/**
 * 成交结算模板：把原本集中在一个长方法里的五步写入拆成可单独阅读的步骤，
 * 固定顺序为"校验 → 流转状态 → 物品状态 → 其他意向 → 双方信用 → 双方日志"。
 * 由 {@link FlowServiceImpl} 在调用方事务内执行，本类不自行开关事务。
 */
final class DealSettlement {
    /** 成交成功后双方的信用增益 */
    private static final int DEAL_CREDIT_DELTA = 1;

    private final FlowRecordDao flows;
    private final ItemDao items;
    private final UserDao users;
    private final OperationLogDao logs;

    DealSettlement(FlowRecordDao flows, ItemDao items, UserDao users, OperationLogDao logs) {
        this.flows = Objects.requireNonNull(flows, "flows");
        this.items = Objects.requireNonNull(items, "items");
        this.users = Objects.requireNonNull(users, "users");
        this.logs = Objects.requireNonNull(logs, "logs");
    }

    /**
     * 在调用方事务内完成一次成交结算。
     * @param connection 调用方事务连接 @param record 已读取的流转记录 @param operatorId 确认人编号
     * @throws BusinessException 非卖家、状态非法或物品不可成交
     */
    void settle(Connection connection, FlowRecord record, int operatorId) {
        boolean isSeller = record.getSellerId() == operatorId;
        if (!isSeller) { throw new BusinessException(ErrorCode.PERMISSION_DENIED); }
        if (!record.getStatus().canTransferTo(FlowStatus.DEAL)) {
            throw new BusinessException(ErrorCode.FLOW_STATUS_ILLEGAL);
        }
        requireSaleableItem(connection, record.getItemId());

        Guards.requireUpdated(flows.updateStatus(connection, record.getFlowId(), FlowStatus.DEAL),
                "成交流转状态更新");
        Guards.requireUpdated(items.updateStatus(connection, record.getItemId(), ItemStatus.FLOWED),
                "成交物品状态更新");
        // 0 行表示没有其他待确认意向，属合法结果。
        flows.cancelOtherPending(connection, record.getItemId(), record.getFlowId());
        awardBothSides(connection, record);
        auditBothSides(connection, record);
    }

    private void requireSaleableItem(Connection connection, int itemId) {
        Item item = items.findById(connection, itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
        if (item.getStatus() != ItemStatus.ON_SALE) {
            throw new BusinessException(ErrorCode.ITEM_NOT_ON_SALE);
        }
    }

    private void awardBothSides(Connection connection, FlowRecord record) {
        Guards.requireUpdated(users.updateCreditScore(connection, record.getSellerId(), DEAL_CREDIT_DELTA),
                "卖家信用更新");
        Guards.requireUpdated(users.updateCreditScore(connection, record.getBuyerId(), DEAL_CREDIT_DELTA),
                "买家信用更新");
    }

    private void auditBothSides(Connection connection, FlowRecord record) {
        String detail = "成交流转编号=" + record.getFlowId();
        logs.insert(connection, AuditLog.of(record.getSellerId(), LogAction.FLOW_CONFIRM, detail + "（卖家）"));
        logs.insert(connection, AuditLog.of(record.getBuyerId(), LogAction.FLOW_CONFIRM, detail + "（买家）"));
    }
}
