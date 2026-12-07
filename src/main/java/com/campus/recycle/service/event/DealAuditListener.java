package com.campus.recycle.service.event;

import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.LogAction;
import java.sql.Connection;
import java.util.Objects;

/**
 * 成交审计监听器：为买卖双方各写一条"确认成交"业务日志，便于管理员按人追溯。
 */
public final class DealAuditListener implements DealEventListener {
    private final OperationLogDao logs;

    /** @param logs 操作日志 DAO，需与调用方处于同一数据库 */
    public DealAuditListener(OperationLogDao logs) {
        this.logs = Objects.requireNonNull(logs, "logs");
    }

    @Override
    public void onDealConfirmed(Connection connection, DealConfirmedEvent event) {
        String detail = "成交流转编号=" + event.flowId();
        logs.insert(connection, AuditLog.of(event.sellerId(), LogAction.FLOW_CONFIRM, detail + "（卖家）"));
        logs.insert(connection, AuditLog.of(event.buyerId(), LogAction.FLOW_CONFIRM, detail + "（买家）"));
    }
}
