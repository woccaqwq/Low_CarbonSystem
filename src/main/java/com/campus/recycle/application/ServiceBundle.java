package com.campus.recycle.application;

import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.FavoriteDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.service.AdminService;
import com.campus.recycle.service.CategoryService;
import com.campus.recycle.service.FlowService;
import com.campus.recycle.service.ItemService;
import com.campus.recycle.service.ReviewService;
import com.campus.recycle.service.SessionManager;
import com.campus.recycle.service.StatService;
import com.campus.recycle.service.UserService;
import com.campus.recycle.service.factory.ServiceComposition;
import com.campus.recycle.service.factory.ServiceFactory;
import com.campus.recycle.util.DBUtil;
import java.util.Objects;

/**
 * 服务装配的外壳：界面层只从这里取一套依赖，避免各处直接调用静态工厂。
 * 默认装配复用 {@link ServiceFactory} 的单例；{@link #forDatabase(DBUtil)} 装配出互不共享的实例。
 * 具体构造逻辑集中在 {@link ServiceComposition}，本类不再保留第二份装配代码。
 */
public final class ServiceBundle {
    private final ServiceComposition services;
    private final SessionManager session;

    private ServiceBundle(ServiceComposition services, SessionManager session) {
        this.services = Objects.requireNonNull(services, "services");
        this.session = Objects.requireNonNull(session, "session");
    }

    /**
     * @return 使用默认数据库（data/campus.db）与全局会话的装配结果
     */
    public static ServiceBundle defaults() {
        return new ServiceBundle(ServiceFactory.composition(), SessionManager.getInstance());
    }

    /**
     * 为指定数据库装配全套服务，便于集成测试与多数据库运行。
     * @param database 连接工厂
     * @return 全部依赖该数据库的新实例
     */
    public static ServiceBundle forDatabase(DBUtil database) {
        Objects.requireNonNull(database, "database");
        return new ServiceBundle(ServiceComposition.forDatabase(database), SessionManager.getInstance());
    }

    /** @return 账号业务 */
    public UserService userService() { return services.userService(); }
    /** @return 物品业务 */
    public ItemService itemService() { return services.itemService(); }
    /** @return 流转业务 */
    public FlowService flowService() { return services.flowService(); }
    /** @return 评价业务 */
    public ReviewService reviewService() { return services.reviewService(); }
    /** @return 统计业务 */
    public StatService statService() { return services.statService(); }
    /** @return 管理员业务 */
    public AdminService adminService() { return services.adminService(); }
    /** @return 分类业务 */
    public CategoryService categoryService() { return services.categoryService(); }
    /** @return 用户只读访问，用于刷新会话快照 */
    public UserDao users() { return services.users(); }
    /** @return 分类只读访问，用于筛选与发布表单 */
    public CategoryDao categories() { return services.categories(); }
    /** @return 收藏访问，用于"我的收藏"列表 */
    public FavoriteDao favorites() { return services.favorites(); }
    /** @return 当前会话持有者 */
    public SessionManager session() { return session; }
}
