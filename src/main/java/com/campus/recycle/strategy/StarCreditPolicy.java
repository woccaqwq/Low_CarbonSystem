package com.campus.recycle.strategy;

/**
 * 课程约定的星级信用规则：好评加 2 分、差评扣 3 分、中评不变。
 * 常量集中在此，替代 Service 内的 4、2、3 等隐式阈值。
 */
public final class StarCreditPolicy implements CreditPolicy {
    /** 好评起始星级 */
    public static final int GOOD_SCORE = 4;
    /** 差评上限星级 */
    public static final int BAD_SCORE = 2;
    /** 好评加分 */
    public static final int GOOD_DELTA = 2;
    /** 差评扣分 */
    public static final int BAD_DELTA = -3;

    private static final StarCreditPolicy INSTANCE = new StarCreditPolicy();

    /** @return 默认规则单例 */
    public static StarCreditPolicy getInstance() { return INSTANCE; }

    private StarCreditPolicy() { }

    @Override
    public int deltaFor(int score) {
        if (score >= GOOD_SCORE) { return GOOD_DELTA; }
        if (score <= BAD_SCORE) { return BAD_DELTA; }
        return 0;
    }
}
