package com.campus.recycle.service.impl;

import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.FlowService;
import com.campus.recycle.service.event.CreditScoreListener;
import com.campus.recycle.service.event.DealAuditListener;
import com.campus.recycle.service.event.SyncDealEventPublisher;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.Limits;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.util.List;
import java.util.Objects;

/**
 * 流转业务实现：意向发起、成交与取消。
 * 成交的具体结算步骤委托给 {@link DealSettlement}，本类只负责事务边界与调用顺序，
 * 全部写入仍在同一连接、同一事务内完成。
 */
public final class FlowServiceImpl implements FlowService {
    private final TxSupport tx;
    private final FlowRecordDao flows;
    private final ItemDao items;
    private final OperationLogDao logs;
    private final UserDao users;
    private final DealSettlement settlement;

    /** 使用默认连接工厂与 DAO 构造。 */
    public FlowServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getFlowRecordDao(), DaoFactory.getItemDao(),
                DaoFactory.getUserDao(), DaoFactory.getOperationLogDao());
    }

    /**
     * 注入依赖，便于测试使用独立数据库；成交联动监听器在此按依赖装配。
     * @param database 连接工厂 @param flows 流转 DAO @param items 物品 DAO
     * @param users 用户 DAO @param logs 日志 DAO
     */
    public FlowServiceImpl(DBUtil database, FlowRecordDao flows, ItemDao items,
                           UserDao users, OperationLogDao logs) {
        Objects.requireNonNull(database, "database");
        this.flows = Objects.requireNonNull(flows, "flows");
        this.items = Objects.requireNonNull(items, "items");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.tx = new TxSupport(database);
        this.users = Objects.requireNonNull(users, "users");
        this.settlement = new DealSettlement(flows, items,
                new SyncDealEventPublisher(List.of(
                        new CreditScoreListener(users),
                        new DealAuditListener(logs))));
    }

    @Override
    public int requestFlow(int itemId, int buyerId, String remark) throws BusinessException {
        Guards.requirePositive(itemId, "itemId");
        Guards.requirePositive(buyerId, "buyerId");
        Guards.requireLength(remark, Limits.REMARK_MAX_CODE_POINTS, "remark");
        return tx.call(connection -> {
            Guards.requireActiveUser(users, connection, buyerId);
            Item item = requireOpenItem(connection, itemId, buyerId);
            if (flows.existsPending(connection, itemId, buyerId)) {
                throw new BusinessException(ErrorCode.FLOW_DUPLICATED);
            }
            FlowRecord record = new FlowRecord(itemId, item.getOwnerId(), buyerId,
                    item.getTradeType(), remark == null ? "" : remark);
            return flows.insert(connection, record);
        });
    }

    @Override
    public void confirmDeal(int flowId, int operatorId) throws BusinessException {
        Guards.requirePositive(flowId, "flowId");
        Guards.requirePositive(operatorId, "operatorId");
        tx.run(connection -> {
            Guards.requireActiveUser(users, connection, operatorId);
            FlowRecord record = requireFlow(connection, flowId);
            settlement.settle(connection, record, operatorId);
            return null;
        });
    }

    @Override
    public void cancelFlow(int flowId, int operatorId, String reason) throws BusinessException {
        Guards.requirePositive(flowId, "flowId");
        Guards.requirePositive(operatorId, "operatorId");
        Guards.requireText(reason, "reason");
        Guards.requireLength(reason, Limits.TEXT_MAX_CODE_POINTS, "reason");
        tx.run(connection -> {
            Guards.requireActiveUser(users, connection, operatorId);
            FlowRecord record = requireFlow(connection, flowId);
            boolean participant = record.getSellerId() == operatorId || record.getBuyerId() == operatorId;
            if (!participant) {
                throw new BusinessException(ErrorCode.PERMISSION_DENIED);
            }
            if (!record.getStatus().canTransferTo(FlowStatus.CANCELLED)) {
                throw new BusinessException(ErrorCode.FLOW_STATUS_ILLEGAL);
            }
            Guards.requireUpdated(flows.cancel(connection, flowId, reason), "取消流转");
            logs.insert(connection, AuditLog.of(operatorId, LogAction.FLOW_CANCEL,
                    AuditLog.reference("取消流转编号", flowId)));
            return null;
        });
    }

    @Override
    public List<FlowRecord> myFlows(int userId, FlowStatus status) {
        if (userId <= 0) { return List.of(); }
        return flows.findByUser(userId, status);
    }

    /** 校验物品存在、在架且非本人发布，避免自买自卖与对已成交物品重复发起意向。 */
    private Item requireOpenItem(Connection connection, int itemId, int buyerId) {
        Item item = items.findById(connection, itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
        if (item.getStatus() != ItemStatus.ON_SALE) {
            throw new BusinessException(ErrorCode.ITEM_NOT_ON_SALE);
        }
        if (item.getOwnerId() == buyerId) {
            throw new BusinessException(ErrorCode.ITEM_OWN_SELF);
        }
        return item;
    }

    private FlowRecord requireFlow(Connection connection, int flowId) {
        return flows.findById(connection, flowId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FLOW_NOT_FOUND));
    }
}
