package com.campus.recycle.service.support;

/**
 * 业务边界常量集中定义：文本长度、评分区间、排行与日志查询上限、分类排序号范围。
 * 抽取自各 Service 内重复声明的私有常量，避免同一业务边界在多个类中各自维护而导致漂移。
 */
public final class Limits {
    /** 评价内容与下架/取消原因共用的单段文本上限 */
    public static final int TEXT_MAX_CODE_POINTS = 200;
    /** 流转意向留言上限，允许比说明文字更长 */
    public static final int REMARK_MAX_CODE_POINTS = 500;
    /** 分类名称上限，与建表脚本的字段约束一致 */
    public static final int CATEGORY_NAME_MAX_CODE_POINTS = 20;

    /** 评价星级下界 */
    public static final int SCORE_MIN = 1;
    /** 评价星级上界 */
    public static final int SCORE_MAX = 5;

    /** 活跃用户排行返回条数下界 */
    public static final int RANK_MIN = 1;
    /** 活跃用户排行返回条数上界 */
    public static final int RANK_MAX = 50;

    /** 操作日志查询条数下界 */
    public static final int LOG_LIMIT_MIN = 1;
    /** 操作日志查询条数上界 */
    public static final int LOG_LIMIT_MAX = 1000;

    /** 分类排序号下界 */
    public static final int CATEGORY_SORT_MIN = 0;
    /** 分类排序号上界 */
    public static final int CATEGORY_SORT_MAX = 9999;

    private Limits() { }
}
