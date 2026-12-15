package com.campus.recycle.service.impl;

import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ReviewDao;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.enums.FlowStatus;
import java.sql.Connection;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * 评价资格判定：成交双方、七天窗口、每人一次。
 * 提交与"是否可评价"查询共用同一判定，避免两处规则漂移。
 */
final class ReviewEligibility {
    /** 成交后允许评价的天数 */
    static final int REVIEW_WINDOW_DAYS = 7;

    private final FlowRecordDao flows;
    private final ReviewDao reviews;

    ReviewEligibility(FlowRecordDao flows, ReviewDao reviews) {
        this.flows = Objects.requireNonNull(flows, "flows");
        this.reviews = Objects.requireNonNull(reviews, "reviews");
    }

    /**
     * 判定指定用户此刻能否评价该流转。
     * @param connection 调用方事务连接 @param flowId 流转编号 @param userId 评价人编号
     * @return 可评价时返回已读取的流转记录，否则为空
     */
    Optional<FlowRecord> eligibleFlow(Connection connection, int flowId, int userId) {
        FlowRecord record = flows.findById(connection, flowId).orElse(null);
        if (record == null || record.getStatus() != FlowStatus.DEAL) { return Optional.empty(); }
        boolean isParticipant = record.getSellerId() == userId || record.getBuyerId() == userId;
        if (!isParticipant) { return Optional.empty(); }
        if (!withinWindow(record)) { return Optional.empty(); }
        if (reviews.existsByFlowAndFrom(connection, flowId, userId)) { return Optional.empty(); }
        return Optional.of(record);
    }

    /** @return 评价接收人编号：卖家评价买家，买家评价卖家 */
    static int receiverOf(FlowRecord record, int fromUserId) {
        return record.getSellerId() == fromUserId ? record.getBuyerId() : record.getSellerId();
    }

    private static boolean withinWindow(FlowRecord record) {
        LocalDateTime basis = record.getFinishedAt() == null ? record.getCreatedAt() : record.getFinishedAt();
        if (basis == null) { return false; }
        LocalDateTime now = LocalDateTime.now();
        return !now.isBefore(basis) && Duration.between(basis, now).compareTo(Duration.ofDays(REVIEW_WINDOW_DAYS)) <= 0;
    }
}
