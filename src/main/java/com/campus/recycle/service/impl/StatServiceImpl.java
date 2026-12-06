package com.campus.recycle.service.impl;

import com.campus.recycle.dao.ActivityRankDao;
import com.campus.recycle.dao.StatDao;
import com.campus.recycle.dao.SysConfigDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.dao.impl.ActivityRankDaoImpl;
import com.campus.recycle.dao.impl.UserDaoImpl;
import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.entity.CategoryStat;
import com.campus.recycle.entity.MonthStat;
import com.campus.recycle.entity.StatOverview;
import com.campus.recycle.entity.StatQuery;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.exception.ValidationException;
import com.campus.recycle.service.StatService;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.util.CsvExporter;
import com.campus.recycle.util.DBUtil;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 统计业务实现：单一读事务组装报表、跨年月份合并、配置系数校验与 CSV 导出。
 * 平台口径与个人口径共用同一套组装逻辑，仅 StatQuery 的范围不同。
 */
public final class StatServiceImpl implements StatService {
    private static final String CO2_KEY = "stat.co2.per_item_kg";
    private static final int RANK_MIN = 1;
    private static final int RANK_MAX = 50;

    private final StatDao stats;
    private final SysConfigDao configs;
    private final CsvExporter exporter;
    private final ActivityRankDao rankings;
    private final TxSupport tx;
    private final AdminVerifier verifier;

    /** 使用默认连接工厂与 DAO 构造。 */
    public StatServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getStatDao(), DaoFactory.getSysConfigDao(), new CsvExporter());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     */
    public StatServiceImpl(DBUtil database, StatDao stats, SysConfigDao configs, CsvExporter exporter) {
        this(database, stats, configs, exporter, new ActivityRankDaoImpl(database), new UserDaoImpl(database));
    }

    /**
     * 完整依赖注入，可替换排行榜 DAO。
     * @param database 连接工厂 @param stats 统计 DAO @param configs 配置 DAO @param exporter CSV 导出
     * @param rankings 活跃用户排行 DAO @param users 用户 DAO，用于管理员实时复核
     */
    public StatServiceImpl(DBUtil database, StatDao stats, SysConfigDao configs, CsvExporter exporter,
                           ActivityRankDao rankings, UserDao users) {
        Objects.requireNonNull(database, "database");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.configs = Objects.requireNonNull(configs, "configs");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        this.rankings = Objects.requireNonNull(rankings, "rankings");
        this.tx = new TxSupport(database);
        this.verifier = new AdminVerifier(users);
    }

    @Override
    public StatReport buildReport(LocalDate from, LocalDate to) {
        return assemble(null, from, to);
    }

    @Override
    public StatReport buildPersonalReport(int userId, LocalDate from, LocalDate to) throws BusinessException {
        Guards.requirePositive(userId, "userId");
        return assemble(userId, from, to);
    }

    /**
     * 在同一个读事务中组装报表；userId 为 null 表示全平台口径。
     * @param userId 个人口径的用户编号或 null @param from 起始日期或 null @param to 结束日期或 null
     * @return 同一快照的不可变报表
     */
    private StatReport assemble(Integer userId, LocalDate from, LocalDate to) {
        StatQuery query = buildQuery(userId, from, to);
        return tx.call(connection -> {
            StatOverview overview = stats.getOverview(connection, query);
            List<CategoryStat> categories = stats.countByCategory(connection, query);
            List<MonthStat> months = collectMonths(connection, from, to, query);
            double coefficient = readCoefficient(connection);
            double co2 = StatReportCsv.round2(coefficient * overview.getCounts().getFlowedItemCount());
            return new StatReport(from, to, overview, categories, months, coefficient, co2);
        });
    }

    @Override
    public Path exportCsv(StatReport report, Path target) throws BusinessException {
        if (report == null || target == null) {
            throw new ValidationException("export", ErrorCode.VALIDATION_ERROR);
        }
        try {
            return exporter.export(target, StatReportCsv.headers(), StatReportCsv.rows(report));
        } catch (IOException | IllegalArgumentException failure) {
            throw new BusinessException(ErrorCode.CSV_EXPORT_FAILED, failure);
        }
    }

    @Override
    public double estimateCo2(int flowedItemCount) throws BusinessException {
        if (flowedItemCount < 0) {
            throw new ValidationException("flowedItemCount", ErrorCode.VALIDATION_ERROR);
        }
        double coefficient = configs.findByKey(CO2_KEY)
                .map(config -> parseCoefficient(config.getConfigValue()))
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_INVALID));
        return StatReportCsv.round2(coefficient * flowedItemCount);
    }

    @Override
    public List<ActiveUserStat> topActiveUsers(int limit, SessionUser admin) throws BusinessException {
        if (limit < RANK_MIN || limit > RANK_MAX) {
            throw new ValidationException("limit", ErrorCode.VALIDATION_ERROR);
        }
        Guards.requireAdmin(admin);
        return tx.call(connection -> {
            verifier.verify(connection, admin.getUserId());
            return rankings.findTopActive(connection, limit);
        });
    }

    private double readCoefficient(Connection connection) {        return configs.findByKey(connection, CO2_KEY)
                .map(row -> parseCoefficient(row.getConfigValue()))
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_INVALID));
    }

    /** 配置缺失或损坏按业务错误拒绝，不回退默认值。 */
    private static double parseCoefficient(String raw) {
        try {
            double value = Double.parseDouble(raw.trim());
            if (!Double.isFinite(value) || value < 0) {
                throw new BusinessException(ErrorCode.CONFIG_INVALID);
            }
            return value;
        } catch (NumberFormatException failure) {
            throw new BusinessException(ErrorCode.CONFIG_INVALID, failure);
        }
    }

    private List<MonthStat> collectMonths(Connection connection, LocalDate from, LocalDate to, StatQuery query) {
        int firstYear = from != null ? from.getYear() : (to != null ? to.getYear() : Year.now().getValue());
        int lastYear = to != null ? to.getYear() : firstYear;
        List<MonthStat> result = new ArrayList<>();
        for (int year = firstYear; year <= lastYear; year++) {
            result.addAll(stats.countByMonth(connection, String.format("%04d", year), query));
        }
        return result;
    }

    private static StatQuery buildQuery(Integer userId, LocalDate from, LocalDate to) {
        StatQuery.Builder builder = StatQuery.builder();
        if (from != null) { builder.from(from); }
        if (to != null) { builder.to(to); }
        if (userId != null) { builder.userId(userId); }
        try {
            return builder.build();
        } catch (IllegalArgumentException failure) {
            throw new ValidationException("date", ErrorCode.VALIDATION_ERROR, failure);
        }
    }
}
