package com.campus.recycle.service.event;

import com.campus.recycle.dao.UserDao;
import com.campus.recycle.service.support.Guards;
import java.sql.Connection;
import java.util.Objects;

/**
 * 成交信用监听器：成交成功后为买卖双方各加固定信用分。
 * 单次成交只加一次，重复确认在结算阶段即被状态守卫拦下，因此这里不做幂等判断。
 */
public final class CreditScoreListener implements DealEventListener {
    /** 成交成功后双方的信用增益，与课程约定的"完成一次流转 +1"一致 */
    public static final int DEAL_CREDIT_DELTA = 1;

    private final UserDao users;

    /** @param users 用户 DAO，需与调用方处于同一数据库 */
    public CreditScoreListener(UserDao users) {
        this.users = Objects.requireNonNull(users, "users");
    }

    @Override
    public void onDealConfirmed(Connection connection, DealConfirmedEvent event) {
        Guards.requireUpdated(users.updateCreditScore(connection, event.sellerId(), DEAL_CREDIT_DELTA),
                "卖家信用更新");
        Guards.requireUpdated(users.updateCreditScore(connection, event.buyerId(), DEAL_CREDIT_DELTA),
                "买家信用更新");
    }
}
