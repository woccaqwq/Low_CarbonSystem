package com.campus.recycle.service;

import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.exception.BusinessException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/** 统计业务：同快照报表组装、CSV 导出与减碳估算。范围由会话身份决定，不信任界面参数。 */
public interface StatService {
    /**
     * 兼容旧版内部调用，不包含身份校验。桌面端须调用 buildPlatformReport。
     * @param from 起始日期或 null @param to 结束日期或 null
     * @return 同一快照的不可变报表
     */
    StatReport buildReport(LocalDate from, LocalDate to);

    /**
     * 组装个人口径报表：物品按本人发布、流转按本人参与的口径筛选，日期闭区间。
     * 用户编号由应用层从会话取得，不接受界面直接指定。
     * @param userId 当前登录用户编号 @param from 起始日期或 null @param to 结束日期或 null
     * @return 同一快照的个人报表 @throws BusinessException 用户编号不合法
     */
    StatReport buildPersonalReport(int userId, LocalDate from, LocalDate to) throws BusinessException;

    /**
     * 导出当前报表快照；不重新查询数据库、不扩大数据范围。
     * @param report 已获准的报表 @param target 不存在的新文件路径
     * @return 导出文件的绝对路径 @throws BusinessException 参数不合法或导出失败
     */
    Path exportCsv(StatReport report, Path target) throws BusinessException;

    /**
     * 按配置的每件减排系数估算；系数为有限非负数。
     * @param flowedItemCount 已流转物品数 @return 估算减排千克数
     * @throws BusinessException 数量越界或配置缺失/损坏
     */
    double estimateCo2(int flowedItemCount) throws BusinessException;

    /**
     * 活跃用户排行，仅管理员可查询；口径为已启用学生账号，
     * 活跃度 = 成交参与数 × 2 + 发布物品数，同一活跃度按信用分降序。
     * @param limit 1–50 名 @param admin 操作人快照
     * @return 排行行，最多 limit 条
     * @throws BusinessException 非管理员或数量越界
     */
    List<ActiveUserStat> topActiveUsers(int limit, SessionUser admin) throws BusinessException;

    /** 正式平台报表入口，事务内验证管理员身份。 */
    StatReport buildPlatformReport(LocalDate from, LocalDate to, SessionUser admin);

    /** 活跃排行按日期闭区间过滤，留空表示不限。 */
    List<ActiveUserStat> topActiveUsers(int limit, LocalDate from, LocalDate to, SessionUser admin);
}
