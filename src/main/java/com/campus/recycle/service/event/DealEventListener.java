package com.campus.recycle.service.event;

import java.sql.Connection;

/**
 * 成交事件监听器（观察者）。实现方在调用方事务连接上执行附加动作，
 * 抛出的运行时异常会向上传播并导致整笔成交回滚，因此监听器必须是"要么全成功、要么全回滚"的语义。
 */
@FunctionalInterface
public interface DealEventListener {
    /**
     * 处理一次成交确认。
     * @param connection 调用方事务连接，监听器不得提交或回滚 @param event 成交事实
     */
    void onDealConfirmed(Connection connection, DealConfirmedEvent event);
}
