package com.campus.recycle.service.impl;

import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.event.DealConfirmedEvent;
import com.campus.recycle.service.event.DealEventPublisher;
import com.campus.recycle.service.support.Guards;
import java.sql.Connection;
import java.util.Objects;

/**
 * 成交结算：把原本集中在一个长方法里的写入拆成可单独阅读的步骤，
 * 固定顺序为"校验 → 流转状态 → 物品状态 → 其他意向 → 发布成交事件"。
 * 信用分与审计日志由事件监听器完成（迭代四改为观察者模式），新增联动无需修改本类。
 * 由 {@link FlowServiceImpl} 在调用方事务内执行，本类不自行开关事务。
 */
final class DealSettlement {
    private final FlowRecordDao flows;
    private final ItemDao items;
    private final DealEventPublisher publisher;

    DealSettlement(FlowRecordDao flows, ItemDao items, DealEventPublisher publisher) {
        this.flows = Objects.requireNonNull(flows, "flows");
        this.items = Objects.requireNonNull(items, "items");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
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
        publisher.publish(connection, new DealConfirmedEvent(record.getFlowId(), record.getItemId(),
                record.getSellerId(), record.getBuyerId()));
    }

    private void requireSaleableItem(Connection connection, int itemId) {
        Item item = items.findById(connection, itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
        if (item.getStatus() != ItemStatus.ON_SALE) {
            throw new BusinessException(ErrorCode.ITEM_NOT_ON_SALE);
        }
    }
}
