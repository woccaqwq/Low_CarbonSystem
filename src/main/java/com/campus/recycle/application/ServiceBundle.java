package com.campus.recycle.application;

import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.FavoriteDao;
import com.campus.recycle.dao.FlowRecordDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.ReviewDao;
import com.campus.recycle.dao.StatDao;
import com.campus.recycle.dao.SysConfigDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.dao.impl.CategoryDaoImpl;
import com.campus.recycle.dao.impl.FavoriteDaoImpl;
import com.campus.recycle.dao.impl.FlowRecordDaoImpl;
import com.campus.recycle.dao.impl.ItemDaoImpl;
import com.campus.recycle.dao.impl.OperationLogDaoImpl;
import com.campus.recycle.dao.impl.ReviewDaoImpl;
import com.campus.recycle.dao.impl.StatDaoImpl;
import com.campus.recycle.dao.impl.SysConfigDaoImpl;
import com.campus.recycle.dao.impl.UserDaoImpl;
import com.campus.recycle.service.AdminService;
import com.campus.recycle.service.CategoryService;
import com.campus.recycle.service.FlowService;
import com.campus.recycle.service.ItemService;
import com.campus.recycle.service.ReviewService;
import com.campus.recycle.service.SessionManager;
import com.campus.recycle.service.StatService;
import com.campus.recycle.service.UserService;
import com.campus.recycle.service.factory.ServiceFactory;
import com.campus.recycle.service.impl.AdminServiceImpl;
import com.campus.recycle.service.impl.CategoryServiceImpl;
import com.campus.recycle.service.impl.FlowServiceImpl;
import com.campus.recycle.service.impl.ItemServiceImpl;
import com.campus.recycle.service.impl.ReviewServiceImpl;
import com.campus.recycle.service.impl.StatServiceImpl;
import com.campus.recycle.service.impl.UserServiceImpl;
import com.campus.recycle.util.CsvExporter;
import com.campus.recycle.util.DBUtil;
import com.campus.recycle.util.PasswordUtil;
import java.util.Objects;

/**
 * 服务装配：界面层只从这里取一套依赖，避免各处直接调用静态工厂。
 * 默认装配复用 {@link ServiceFactory} 与 {@link SessionManager} 单例；
 * {@link #forDatabase(DBUtil)} 用于集成测试或指定数据库文件，装配出互不共享的实例。
 */
public final class ServiceBundle {
    private final UserService userService;
    private final ItemService itemService;
    private final FlowService flowService;
    private final ReviewService reviewService;
    private final StatService statService;
    private final AdminService adminService;
    private final CategoryService categoryService;
    private final UserDao userDao;
    private final CategoryDao categoryDao;
    private final FavoriteDao favoriteDao;
    private final SessionManager session;

    private ServiceBundle(UserService userService, ItemService itemService, FlowService flowService,
                          ReviewService reviewService, StatService statService, AdminService adminService,
                          CategoryService categoryService, UserDao userDao, CategoryDao categoryDao,
                          FavoriteDao favoriteDao, SessionManager session) {
        this.userService = Objects.requireNonNull(userService, "userService");
        this.itemService = Objects.requireNonNull(itemService, "itemService");
        this.flowService = Objects.requireNonNull(flowService, "flowService");
        this.reviewService = Objects.requireNonNull(reviewService, "reviewService");
        this.statService = Objects.requireNonNull(statService, "statService");
        this.adminService = Objects.requireNonNull(adminService, "adminService");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
        this.userDao = Objects.requireNonNull(userDao, "userDao");
        this.categoryDao = Objects.requireNonNull(categoryDao, "categoryDao");
        this.favoriteDao = Objects.requireNonNull(favoriteDao, "favoriteDao");
        this.session = Objects.requireNonNull(session, "session");
    }

    /**
     * @return 使用默认数据库（data/campus.db）与全局会话的装配结果
     */
    public static ServiceBundle defaults() {
        return new ServiceBundle(ServiceFactory.getUserService(), ServiceFactory.getItemService(),
                ServiceFactory.getFlowService(), ServiceFactory.getReviewService(),
                ServiceFactory.getStatService(), ServiceFactory.getAdminService(),
                ServiceFactory.getCategoryService(),
                DaoFactory.getUserDao(), DaoFactory.getCategoryDao(), DaoFactory.getFavoriteDao(),
                SessionManager.getInstance());
    }

    /**
     * 为指定数据库装配全套服务，便于集成测试与多数据库运行。
     * @param database 连接工厂
     * @return 全部依赖该数据库的新实例
     */
    public static ServiceBundle forDatabase(DBUtil database) {
        Objects.requireNonNull(database, "database");
        UserDao users = new UserDaoImpl(database);
        OperationLogDao logs = new OperationLogDaoImpl(database);
        CategoryDao categories = new CategoryDaoImpl(database);
        FavoriteDao favorites = new FavoriteDaoImpl(database);
        ItemDao items = new ItemDaoImpl(database);
        FlowRecordDao flows = new FlowRecordDaoImpl(database);
        ReviewDao reviews = new ReviewDaoImpl(database);
        StatDao stats = new StatDaoImpl(database);
        SysConfigDao configs = new SysConfigDaoImpl(database);
        return new ServiceBundle(
                new UserServiceImpl(database, users, logs, new PasswordUtil()),
                new ItemServiceImpl(database, items, categories, favorites, users, logs),
                new FlowServiceImpl(database, flows, items, users, logs),
                new ReviewServiceImpl(database, reviews, flows, users, logs),
                new StatServiceImpl(database, stats, configs, new CsvExporter()),
                new AdminServiceImpl(database, items, users, logs),
                new CategoryServiceImpl(database, categories, items, users, logs),
                users, categories, favorites, SessionManager.getInstance());
    }

    /** @return 账号业务 */
    public UserService userService() { return userService; }
    /** @return 物品业务 */
    public ItemService itemService() { return itemService; }
    /** @return 流转业务 */
    public FlowService flowService() { return flowService; }
    /** @return 评价业务 */
    public ReviewService reviewService() { return reviewService; }
    /** @return 统计业务 */
    public StatService statService() { return statService; }
    /** @return 管理员业务 */
    public AdminService adminService() { return adminService; }
    /** @return 分类业务 */
    public CategoryService categoryService() { return categoryService; }
    /** @return 用户只读访问，用于刷新会话快照 */
    public UserDao users() { return userDao; }
    /** @return 分类只读访问，用于筛选与发布表单 */
    public CategoryDao categories() { return categoryDao; }
    /** @return 收藏访问，用于"我的收藏"列表 */
    public FavoriteDao favorites() { return favoriteDao; }
    /** @return 当前会话持有者 */
    public SessionManager session() { return session; }
}
