package com.campus.recycle.strategy;

/** 信用分调整策略：把评价星级映射为接收人的信用增量，便于规则替换与单独测试。 */
@FunctionalInterface
public interface CreditPolicy {
    /**
     * @param score 评价星级，调用方保证在 1–5
     * @return 接收人信用分增量，可为负
     */
    int deltaFor(int score);
}
