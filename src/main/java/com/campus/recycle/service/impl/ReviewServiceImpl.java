package com.campus.recycle.service.impl;

import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.ReviewDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Review;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.ReviewService;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.strategy.CreditPolicy;
import com.campus.recycle.strategy.StarCreditPolicy;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.util.List;
import java.util.Objects;

/**
 * 评价业务实现：资格判定委托 {@link ReviewEligibility}，信用增量由 {@link CreditPolicy} 决定。
 * 接收人由流转记录推导，不接受界面指定；每条评价只调整接收人信用。
 */
public final class ReviewServiceImpl implements ReviewService {
    private static final int SCORE_MIN = 1;
    private static final int SCORE_MAX = 5;
    private static final int CONTENT_MAX_CODE_POINTS = 200;

    private final TxSupport tx;
    private final ReviewDao reviews;
    private final UserDao users;
    private final OperationLogDao logs;
    private final ReviewEligibility eligibility;
    private final CreditPolicy creditPolicy;

    /** 使用默认连接工厂与 DAO 构造，采用课程约定的星级信用规则。 */
    public ReviewServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getReviewDao(), DaoFactory.getFlowRecordDao(),
                DaoFactory.getUserDao(), DaoFactory.getOperationLogDao(), StarCreditPolicy.getInstance());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     */
    public ReviewServiceImpl(DBUtil database, ReviewDao reviews, FlowRecordDao flows,
                             UserDao users, OperationLogDao logs) {
        this(database, reviews, flows, users, logs, StarCreditPolicy.getInstance());
    }

    /**
     * 完整依赖注入，可替换信用规则。
     * @param database 连接工厂 @param reviews 评价 DAO @param flows 流转 DAO @param users 用户 DAO
     * @param logs 日志 DAO @param creditPolicy 信用增量策略
     */
    public ReviewServiceImpl(DBUtil database, ReviewDao reviews, FlowRecordDao flows, UserDao users,
                             OperationLogDao logs, CreditPolicy creditPolicy) {
        Objects.requireNonNull(database, "database");
        this.reviews = Objects.requireNonNull(reviews, "reviews");
        this.users = Objects.requireNonNull(users, "users");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.eligibility = new ReviewEligibility(flows, reviews);
        this.creditPolicy = Objects.requireNonNull(creditPolicy, "creditPolicy");
        this.tx = new TxSupport(database);
    }

    @Override
    public void submitReview(int flowId, int fromUserId, int score, String content) throws BusinessException {
        Guards.requirePositive(flowId, "flowId");
        Guards.requirePositive(fromUserId, "fromUserId");
        requireValidScore(score);
        Guards.requireLength(content, CONTENT_MAX_CODE_POINTS, "content");
        tx.run(connection -> {
            FlowRecord record = eligibility.eligibleFlow(connection, flowId, fromUserId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.REVIEW_NOT_ALLOWED));
            int toUserId = ReviewEligibility.receiverOf(record, fromUserId);
            reviews.insert(connection, new Review(flowId, fromUserId, toUserId, score, content));
            applyCreditDelta(connection, toUserId, score);
            logs.insert(connection, AuditLog.of(fromUserId, LogAction.REVIEW_SUBMIT,
                    "评价流转编号=" + flowId + "，评分=" + score));
            return null;
        });
    }

    @Override
    public List<Review> reviewsOf(int userId) {
        if (userId <= 0) { return List.of(); }
        return reviews.findByUser(userId);
    }

    @Override
    public boolean canReview(int flowId, int userId) {
        if (flowId <= 0 || userId <= 0) { return false; }
        try {
            return tx.call(connection -> eligibility.eligibleFlow(connection, flowId, userId).isPresent());
        } catch (RuntimeException failure) {
            return false;
        }
    }

    /** 中评不触发写操作，避免无意义的行更新。 */
    private void applyCreditDelta(Connection connection, int toUserId, int score) {
        int delta = creditPolicy.deltaFor(score);
        if (delta != 0) {
            Guards.requireUpdated(users.updateCreditScore(connection, toUserId, delta), "评价信用更新");
        }
    }

    private static void requireValidScore(int score) {
        if (score < SCORE_MIN || score > SCORE_MAX) {
            throw new com.campus.recycle.exception.ValidationException("score",
                    ErrorCode.VALIDATION_ERROR);
        }
    }
}
