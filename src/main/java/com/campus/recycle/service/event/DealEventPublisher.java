package com.campus.recycle.service.event;

import java.sql.Connection;

/**
 * 成交事件发布者：结算流程只依赖此接口，新增联动（例如减碳积分、消息通知）时无需改动结算代码。
 */
public interface DealEventPublisher {
    /**
     * 在调用方事务内同步通知全部监听器。
     * @param connection 调用方事务连接 @param event 成交事实
     */
    void publish(Connection connection, DealConfirmedEvent event);
}
