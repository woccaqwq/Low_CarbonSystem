package com.campus.recycle.entity;

/**
 * 活跃用户排行行：成交参与次数、发布物品数与当前信用分。
 * 活跃度按"成交参与次数 × 2 + 发布物品数"计算，成交权重更高，符合低碳流转导向。
 */
public final class ActiveUserStat {
    private final int userId;
    private final String nickname;
    private final int creditScore;
    private final int dealCount;
    private final int publishedItemCount;

    /**
     * @param userId 用户编号 @param nickname 昵称 @param creditScore 0–150 信用分
     * @param dealCount 参与的成交数 @param publishedItemCount 发布物品数
     */
    public ActiveUserStat(int userId, String nickname, int creditScore, int dealCount, int publishedItemCount) {
        if (userId <= 0) { throw new IllegalArgumentException("排行用户编号须为正整数"); }
        if (nickname == null) { throw new IllegalArgumentException("排行昵称不能为 null"); }
        if (creditScore < 0 || creditScore > 150) { throw new IllegalArgumentException("排行信用分超出范围"); }
        if (dealCount < 0 || publishedItemCount < 0) { throw new IllegalArgumentException("排行计数不能为负"); }
        this.userId = userId;
        this.nickname = nickname;
        this.creditScore = creditScore;
        this.dealCount = dealCount;
        this.publishedItemCount = publishedItemCount;
    }

    /** @return 用户编号 */
    public int getUserId() { return userId; }
    /** @return 昵称 */
    public String getNickname() { return nickname; }
    /** @return 当前信用分 */
    public int getCreditScore() { return creditScore; }
    /** @return 参与的成交数 */
    public int getDealCount() { return dealCount; }
    /** @return 发布物品数 */
    public int getPublishedItemCount() { return publishedItemCount; }

    /** @return 活跃度分值：成交参与数 ×2 + 发布物品数 */
    public int getActivityScore() { return dealCount * 2 + publishedItemCount; }

    /** @return 仅含编号与计数的调试描述，不含个人信息 */
    @Override
    public String toString() {
        return "ActiveUserStat{userId=" + userId + ", dealCount=" + dealCount
                + ", publishedItemCount=" + publishedItemCount + "}";
    }
}
