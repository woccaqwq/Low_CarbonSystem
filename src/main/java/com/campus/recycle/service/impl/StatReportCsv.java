package com.campus.recycle.service.impl;

import com.campus.recycle.entity.StatCounts;
import com.campus.recycle.entity.StatOverview;
import com.campus.recycle.entity.StatReport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 统计报表到 CSV 行的映射：只负责把报表快照翻译成"统计项 / 数值 / 说明"三列，
 * 不接触文件系统，便于单独测试行内容与小数位规则。
 */
final class StatReportCsv {
    private static final String UNLIMITED = "不限";

    private StatReportCsv() { }

    /** @return 固定表头 */
    static List<String> headers() {
        return List.of("统计项", "数值", "说明");
    }

    /**
     * @param report 同一快照的报表
     * @return 与表头一致的行集合
     */
    static List<List<?>> rows(StatReport report) {
        List<List<?>> rows = new ArrayList<>();
        StatOverview overview = report.getOverview();
        rows.add(List.of("统计起始日期", text(report.getFrom()), "闭区间"));
        rows.add(List.of("统计结束日期", text(report.getTo()), "闭区间"));
        rows.add(List.of("在架物品数", overview.getCounts().getOnSaleItemCount(), "当前状态"));
        rows.add(List.of("下架物品数", overview.getCounts().getOffShelfItemCount(), "当前状态"));
        rows.add(List.of("已流转物品数", overview.getCounts().getFlowedItemCount(), "用于减排估算"));
        rows.add(List.of("待确认意向数", overview.getCounts().getPendingFlowCount(), "意向记录"));
        rows.add(List.of("成交记录数", overview.getCounts().getDealFlowCount(), "成交记录"));
        rows.add(List.of("取消记录数", overview.getCounts().getCancelledFlowCount(), "意向记录"));
        rows.add(List.of("注册用户数", overview.getUserCount(), "当前快照"));
        rows.add(List.of("平均信用分", round2(overview.getAverageCreditScore()), "当前快照"));
        rows.add(List.of("每件减排系数(kg)", report.getCo2PerItemKg(), "系统配置"));
        rows.add(List.of("减排估算(kg)", report.getCo2SavedKg(), "已流转物品数 × 系数"));
        report.getSavingsPerItem().ifPresentOrElse(rate -> {
            rows.add(List.of("节约折算系数(元/件)", rate, "课程估算，口径待小组确认"));
            rows.add(List.of("节约金额估算(元)", report.getEstimatedSavings().orElseThrow(), "已流转物品数 × 系数"));
        }, () -> rows.add(List.of("节约金额估算(元)", "", "系数未配置，待小组确认")));
        report.getCategories().forEach(category -> appendCounts(rows, "分类：" + category.getCategoryName(), category.getCounts()));
        report.getMonths().forEach(month -> appendCounts(rows, "月份：" + month.getMonth(), month.getCounts()));
        return rows;
    }

    private static void appendCounts(List<List<?>> rows, String group, StatCounts counts) {
        rows.add(List.of("在架物品数", counts.getOnSaleItemCount(), group));
        rows.add(List.of("下架物品数", counts.getOffShelfItemCount(), group));
        rows.add(List.of("已流转物品数", counts.getFlowedItemCount(), group));
        rows.add(List.of("待确认意向数", counts.getPendingFlowCount(), group));
        rows.add(List.of("成交记录数", counts.getDealFlowCount(), group));
        rows.add(List.of("取消记录数", counts.getCancelledFlowCount(), group));
    }

    /** 保留两位小数，避免 CSV 出现浮点尾差。 */
    static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static String text(LocalDate date) {
        return date == null ? UNLIMITED : date.toString();
    }
}
