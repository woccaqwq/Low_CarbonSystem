package com.campus.recycle.service.event;

import java.sql.Connection;
import java.util.List;
import java.util.Objects;

/**
 * 同步事件发布者：按注册顺序在当前事务连接上依次调用监听器，不新开事务、不捕获异常。
 * 选择同步而非异步，是为了让"信用分更新、审计日志写入"与成交状态迁移保持同一原子边界。
 */
public final class SyncDealEventPublisher implements DealEventPublisher {
    private final List<DealEventListener> listeners;

    /**
     * @param listeners 监听器列表，允许为空表示当前无联动
     */
    public SyncDealEventPublisher(List<DealEventListener> listeners) {
        this.listeners = List.copyOf(Objects.requireNonNull(listeners, "listeners"));
    }

    @Override
    public void publish(Connection connection, DealConfirmedEvent event) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(event, "event");
        for (DealEventListener listener : listeners) {
            listener.onDealConfirmed(connection, event);
        }
    }

    /** @return 已注册的监听器数量，供测试与装配自检使用 */
    public int listenerCount() {
        return listeners.size();
    }
}
