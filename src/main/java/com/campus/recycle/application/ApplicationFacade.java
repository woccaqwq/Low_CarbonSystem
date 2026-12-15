package com.campus.recycle.application;

import com.campus.recycle.entity.ActiveUserStat;
import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.Favorite;
import com.campus.recycle.entity.FlowRecord;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.ItemForm;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.OperationLog;
import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.PageSpec;
import com.campus.recycle.entity.Review;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.entity.User;
import com.campus.recycle.entity.enums.FlowStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.support.Guards;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * 用例门面：界面层唯一入口。所有需要身份的用例都在这里从 {@link com.campus.recycle.service.SessionManager}
 * 取当前会话并注入下层，界面不传 userId 或 SessionUser，从结构上消除"界面伪造他人身份"的可能。
 * 门面只做会话取值、角色守卫与用例编排，业务规则仍在各 Service 内。
 */
public final class ApplicationFacade {
    private final ServiceBundle services;
    private record Scope(int ownerId, boolean platform) {}
    // 弱键只关联本次登录创建、且调用方仍持有的不可变快照。
    private final Map<StatReport, Scope> reports =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ApplicationFacade(ServiceBundle services) {
        this.services = services;
    }

    /** @return 使用默认数据库与全局会话的门面 */
    public static ApplicationFacade createDefault() {
        return new ApplicationFacade(ServiceBundle.defaults());
    }

    /**
     * @param services 已装配的服务集合
     * @return 使用给定装配的门面
     */
    public static ApplicationFacade create(ServiceBundle services) {
        if (services == null) { throw new IllegalArgumentException("services 不能为空"); }
        return new ApplicationFacade(services);
    }

    /** @return 兼容测试与装配入口，含 DAO，桌面页面禁止直接使用 */
    public ServiceBundle services() { return services; }

    // ---------- 会话 ----------

    /** @return 是否已登录 */
    public boolean isLoggedIn() { return services.session().isLoggedIn(); }

    /** @return 当前会话快照，未登录为空 */
    public Optional<SessionUser> currentUser() { return services.session().current(); }

    /**
     * 登录成功后写入会话。
     * @param username 登录名 @param rawPassword 明文口令
     * @return 新会话快照 @throws BusinessException 凭据错误或账号不可用
     */
    public SessionUser login(String username, String rawPassword) throws BusinessException {
        SessionUser user = services.userService().login(username, rawPassword);
        reports.clear();
        services.session().setCurrent(user);
        return user;
    }

    /** 退出登录，清空会话快照。 */
    public void logout() { reports.clear(); services.session().logout(); }

    /**
     * 重新读取当前账号，刷新信用分等会变化的展示字段；账号不存在或已禁用时清空会话。
     * @return 刷新后的快照，未登录或账号不可用时为空
     */
    public Optional<SessionUser> refreshCurrentUser() {
        Optional<SessionUser> current = services.session().current();
        if (current.isEmpty()) { return Optional.empty(); }
        Optional<User> latest = services.users().findById(current.get().getUserId());
        if (latest.isEmpty() || !latest.get().isEnabled()) {
            logout();
            return Optional.empty();
        }
        SessionUser refreshed = SessionUser.from(latest.get());
        if (refreshed.getRole() != current.get().getRole()) reports.clear();
        services.session().setCurrent(refreshed);
        return Optional.of(refreshed);
    }

    /**
     * 注册学生账号；注册后不自动登录。
     * @param username 3–20 位字母数字下划线 @param rawPassword 6–20 位且含字母与数字 @param nickname 昵称
     * @throws BusinessException 用户名重复或参数不合法
     */
    public void register(String username, String rawPassword, String nickname) throws BusinessException {
        services.userService().register(username, rawPassword, nickname);
    }

    /**
     * 修改当前账号口令。
     * @param oldPwd 旧口令 @param newPwd 新口令 @throws BusinessException 旧口令错误或新口令不合法
     */
    public void changePassword(String oldPwd, String newPwd) throws BusinessException {
        services.userService().changePassword(requireCurrent().getUserId(), oldPwd, newPwd);
    }

    // ---------- 物品 ----------

    /**
     * 以当前用户身份发布物品。
     * @param form 已校验表单 @return 新物品编号 @throws BusinessException 未登录或分类不存在
     */
    public int publishItem(ItemForm form) throws BusinessException {
        return services.itemService().publish(form, requireCurrent());
    }

    /**
     * 修改自己发布的物品。
     * @param itemId 物品编号 @param form 修改内容 @throws BusinessException 非本人或状态不允许
     */
    public void updateItem(int itemId, ItemForm form) throws BusinessException {
        services.itemService().update(itemId, form, requireCurrent());
    }

    /**
     * 下架自己发布的物品。
     * @param itemId 物品编号 @throws BusinessException 非本人或状态不允许
     */
    public void offlineItem(int itemId) throws BusinessException {
        services.itemService().offline(itemId, requireCurrent());
    }

    /**
     * 查看物品详情并累计浏览量。
     * @param itemId 物品编号 @return 物品或空 @throws BusinessException 未登录
     */
    public Optional<Item> itemDetail(int itemId) throws BusinessException {
        requireCurrent();
        return services.itemService().detail(itemId);
    }

    /**
     * 按条件检索物品。
     * @param query 检索条件 @return 分页结果 @throws BusinessException 未登录
     */
    public PageResult<Item> searchItems(ItemQuery query) throws BusinessException {
        requireCurrent();
        return services.itemService().search(query);
    }

    /**
     * 当前用户发布的全部物品，含下架与已流转。
     * @param pageNo 页码 @param pageSize 每页条数
     * @return 分页结果 @throws BusinessException 未登录
     */
    public PageResult<Item> myItems(int pageNo, int pageSize) throws BusinessException {
        SessionUser current = requireCurrent();
        PageSpec spec = PageSpec.normalize(pageNo, pageSize);
        return services.itemService().search(ItemQuery.builder()
                .ownerId(current.getUserId()).status(null)
                .pageNo(spec.getPageNo()).pageSize(spec.getPageSize()).build());
    }

    /**
     * 收藏以当前用户身份登记。
     * @param itemId 物品编号 @throws BusinessException 物品不存在或未登录
     */
    public void favorite(int itemId) throws BusinessException {
        services.itemService().favorite(itemId, requireCurrent().getUserId());
    }

    /**
     * 取消收藏。
     * @param itemId 物品编号 @throws BusinessException 未登录
     */
    public void unfavorite(int itemId) throws BusinessException {
        services.itemService().unfavorite(itemId, requireCurrent().getUserId());
    }

    /**
     * 当前用户的收藏列表。
     * @param pageNo 页码 @param pageSize 每页条数
     * @return 分页结果 @throws BusinessException 未登录
     */
    public PageResult<Favorite> myFavorites(int pageNo, int pageSize) throws BusinessException {
        SessionUser current = requireCurrent();
        PageSpec spec = PageSpec.normalize(pageNo, pageSize);
        return services.itemService().listFavorites(current.getUserId(), spec.getPageNo(), spec.getPageSize());
    }

    /** @return 启用中的分类，供检索筛选与发布表单 @throws BusinessException 未登录 */
    public List<Category> enabledCategories() throws BusinessException {
        requireCurrent();
        return services.categoryService().listEnabled();
    }

    /** @return 全部分类（含停用），仅供管理员维护 @throws BusinessException 非管理员 */
    public List<Category> allCategories() throws BusinessException {
        return services.categoryService().listAll(requireCurrent());
    }

    /**
     * 新增分类，仅管理员可用。
     * @param name 名称 @param parentId 父分类或 null @param sortNo 排序号
     * @return 新分类编号 @throws BusinessException 非管理员或参数不合法
     */
    public int createCategory(String name, Integer parentId, int sortNo) throws BusinessException {
        return services.categoryService().create(name, parentId, sortNo, requireCurrent());
    }

    /**
     * 修改分类，仅管理员可用。
     * @param categoryId 分类编号 @param name 新名称 @param parentId 新父分类或 null @param sortNo 排序号
     * @throws BusinessException 非管理员或参数不合法
     */
    public void updateCategory(int categoryId, String name, Integer parentId, int sortNo) throws BusinessException {
        services.categoryService().update(categoryId, name, parentId, sortNo, requireCurrent());
    }

    /**
     * 启用或停用分类，仅管理员可用。
     * @param categoryId 分类编号 @param enabled 是否启用 @throws BusinessException 非管理员或分类不存在
     */
    public void setCategoryEnabled(int categoryId, boolean enabled) throws BusinessException {
        services.categoryService().setEnabled(categoryId, enabled, requireCurrent());
    }

    /**
     * 删除分类，仅管理员可用。
     * @param categoryId 分类编号 @throws BusinessException 非管理员、分类不存在或仍被引用
     */
    public void deleteCategory(int categoryId) throws BusinessException {
        services.categoryService().delete(categoryId, requireCurrent());
    }

    /**
     * 判断当前用户是否已收藏该物品，供界面渲染按钮状态。
     * @param itemId 物品编号 @return 已收藏为 true @throws BusinessException 未登录
     */
    public boolean isFavorite(int itemId) throws BusinessException {
        return services.itemService().isFavorite(itemId, requireCurrent().getUserId());
    }

    /**
     * 所有者查看自己物品的下架原因。
     * @param itemId 物品编号 @return 原因，非所有者、未下架或无原因为空 @throws BusinessException 未登录
     */
    public Optional<String> myOfflineReason(int itemId) throws BusinessException {
        return services.itemService().offlineReason(itemId, requireCurrent().getUserId());
    }

    // ---------- 流转 ----------

    /**
     * 对他人发布的在架物品发起意向。
     * @param itemId 物品编号 @param remark 留言 @return 新流转编号 @throws BusinessException 校验失败
     */
    public int requestFlow(int itemId, String remark) throws BusinessException {
        return services.flowService().requestFlow(itemId, requireCurrent().getUserId(), remark);
    }

    /**
     * 卖家确认成交。
     * @param flowId 流转编号 @throws BusinessException 非卖家或状态非法
     */
    public void confirmDeal(int flowId) throws BusinessException {
        services.flowService().confirmDeal(flowId, requireCurrent().getUserId());
    }

    /**
     * 买卖双方取消待确认意向。
     * @param flowId 流转编号 @param reason 原因 @throws BusinessException 权限不足或状态非法
     */
    public void cancelFlow(int flowId, String reason) throws BusinessException {
        services.flowService().cancelFlow(flowId, requireCurrent().getUserId(), reason);
    }

    /**
     * 当前用户参与的流转记录。
     * @param status 状态或 null 表示全部 @return 流转记录 @throws BusinessException 未登录
     */
    public List<FlowRecord> myFlows(FlowStatus status) throws BusinessException {
        return services.flowService().myFlows(requireCurrent().getUserId(), status);
    }

    // ---------- 评价 ----------

    /**
     * 以当前用户身份提交评价。
     * @param flowId 流转编号 @param score 1–5 @param content 不超过 200 字
     * @throws BusinessException 资格不符、重复评价或参数越界
     */
    public void submitReview(int flowId, int score, String content) throws BusinessException {
        services.reviewService().submitReview(flowId, requireCurrent().getUserId(), score, content);
    }

    /**
     * @param flowId 流转编号 @return 当前用户此刻能否评价 @throws BusinessException 未登录
     */
    public boolean canReview(int flowId) throws BusinessException {
        return services.reviewService().canReview(flowId, requireCurrent().getUserId());
    }

    /** @return 当前用户收到的评价 @throws BusinessException 未登录 */
    public List<Review> receivedReviews() throws BusinessException {
        return services.reviewService().reviewsOf(requireCurrent().getUserId());
    }

    // ---------- 统计 ----------

    /**
     * 平台口径报表，仅管理员可获取。
     * @param from 起始日期或 null @param to 结束日期或 null
     * @return 报表快照 @throws BusinessException 非管理员
     */
    public StatReport platformReport(LocalDate from, LocalDate to) throws BusinessException {
        SessionUser admin = requireCurrent();
        Guards.requireAdmin(admin);
        StatReport report = services.statService().buildPlatformReport(from, to, admin);
        reports.put(report, new Scope(admin.getUserId(), true));
        return report;
    }

    /**
     * 当前用户口径报表：本人发布物品与本人参与流转的统计。
     * @param from 起始日期或 null @param to 结束日期或 null
     * @return 报表快照 @throws BusinessException 未登录
     */
    public StatReport myReport(LocalDate from, LocalDate to) throws BusinessException {
        int id = requireCurrent().getUserId();
        StatReport report = services.statService().buildPersonalReport(id, from, to);
        reports.put(report, new Scope(id, false));
        return report;
    }

    /**
     * 导出已获取的报表快照。
     * @param report 报表 @param target 不存在的新文件路径 @return 导出文件绝对路径
     * @throws BusinessException 未登录、参数不合法或导出失败
     */
    public Path exportReport(StatReport report, Path target) throws BusinessException {
        SessionUser current = refreshCurrentUser().orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_DENIED));
        Scope scope = reports.get(report);
        if (scope == null || scope.ownerId() != current.getUserId() || (scope.platform() && !current.isAdmin())) {
            throw new BusinessException(ErrorCode.PERMISSION_DENIED);
        }
        return services.statService().exportCsv(report, target);
    }

    /**
     * @param flowedItemCount 已流转物品数 @return 减碳估算千克数 @throws BusinessException 未登录或配置损坏
     */
    public double estimateCo2(int flowedItemCount) throws BusinessException {
        requireCurrent();
        return services.statService().estimateCo2(flowedItemCount);
    }

    // ---------- 管理员 ----------

    /**
     * 分页查询用户，仅管理员可用；返回对象含口令哈希，界面不得展示。
     * @param keyword 关键词 @param pageNo 页码 @param pageSize 每页条数
     * @return 分页结果 @throws BusinessException 非管理员
     */
    public PageResult<User> pageUsers(String keyword, int pageNo, int pageSize) throws BusinessException {
        return services.userService().pageUsers(keyword, pageNo, pageSize, requireCurrent());
    }

    /**
     * 违规下架，仅管理员可用。
     * @param itemId 物品编号 @param reason 原因 @throws BusinessException 非管理员或状态非法
     */
    public void offlineIllegalItem(int itemId, String reason) throws BusinessException {
        services.adminService().offlineIllegalItem(itemId, reason, requireCurrent());
    }

    /**
     * 启用或禁用账号，仅管理员可用。
     * @param userId 目标用户 @param enable true 启用 / false 禁用 @throws BusinessException 非管理员或目标为管理员
     */
    public void toggleUserStatus(int userId, boolean enable) throws BusinessException {
        services.adminService().toggleUserStatus(userId, enable, requireCurrent());
    }

    /**
     * 最近业务日志，仅管理员可用。
     * @param limit 1–1000 @return 日志 @throws BusinessException 非管理员或参数越界
     */
    public List<OperationLog> recentLogs(int limit) throws BusinessException {
        return services.adminService().recentLogs(limit, requireCurrent());
    }

    /**
     * 活跃用户排行，仅管理员可用。
     * @param limit 1–50 名 @return 排行行 @throws BusinessException 非管理员或数量越界
     */
    public List<ActiveUserStat> topActiveUsers(int limit) throws BusinessException {
        return services.statService().topActiveUsers(limit, requireCurrent());
    }

    /**
     * @return 当前会话快照 @throws BusinessException 未登录
     */
    private SessionUser requireCurrent() throws BusinessException {
        return refreshCurrentUser().orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_DENIED));
    }

    /** 按平台报表的闭区间计算活跃度。 */
    public List<ActiveUserStat> topActiveUsers(int limit, LocalDate from, LocalDate to) {
        return services.statService().topActiveUsers(limit, from, to, requireCurrent());
    }
}
