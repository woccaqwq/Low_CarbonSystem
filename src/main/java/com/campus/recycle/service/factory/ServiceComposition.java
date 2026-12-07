package com.campus.recycle.service.factory;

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
import com.campus.recycle.service.StatService;
import com.campus.recycle.service.UserService;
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
 * 唯一装配点：把"取 DAO → 构造七个 Service → 暴露只读 DAO"收敛到一处。
 * 迭代四之前，默认单例装配（{@link ServiceFactory}）与指定数据库装配（ServiceBundle）各写一份，
 * 新增 Service 需要同时改两处（散弹式修改）；现在两者都只依赖本类。
 */
public final class ServiceComposition {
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

    private ServiceComposition(DaoSet daos, DBUtil database) {
        Objects.requireNonNull(daos, "daos");
        this.userService = new UserServiceImpl(database, daos.users(), daos.logs(), new PasswordUtil());
        this.itemService = new ItemServiceImpl(database, daos.items(), daos.categories(),
                daos.favorites(), daos.users(), daos.logs());
        this.flowService = new FlowServiceImpl(database, daos.flows(), daos.items(), daos.users(), daos.logs());
        this.reviewService = new ReviewServiceImpl(database, daos.reviews(), daos.flows(), daos.users(), daos.logs());
        this.statService = new StatServiceImpl(database, daos.stats(), daos.configs(), new CsvExporter());
        this.adminService = new AdminServiceImpl(database, daos.items(), daos.users(), daos.logs());
        this.categoryService = new CategoryServiceImpl(database, daos.categories(), daos.items(),
                daos.users(), daos.logs());
        this.userDao = daos.users();
        this.categoryDao = daos.categories();
        this.favoriteDao = daos.favorites();
    }

    /**
     * @return 默认数据库与单例 DAO 组成的装配；多次调用返回同一实例
     */
    public static ServiceComposition defaults() {
        return DefaultsHolder.INSTANCE;
    }

    /**
     * 为指定数据库装配互不共享的一套 DAO 与 Service，供集成测试与多库运行使用。
     * @param database 连接工厂
     * @return 全部依赖该数据库的新实例
     */
    public static ServiceComposition forDatabase(DBUtil database) {
        Objects.requireNonNull(database, "database");
        return new ServiceComposition(DaoSet.forDatabase(database), database);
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

    private static final class DefaultsHolder {
        private static final ServiceComposition INSTANCE =
                new ServiceComposition(DaoSet.defaults(), DBUtil.getInstance());
    }

    /** 一组同库 DAO，把原本散落在装配方法里的八个参数收拢为一个参数对象。 */
    private record DaoSet(UserDao users, CategoryDao categories, ItemDao items, FavoriteDao favorites,
                          FlowRecordDao flows, ReviewDao reviews, StatDao stats,
                          OperationLogDao logs, SysConfigDao configs) {

        static DaoSet defaults() {
            return new DaoSet(DaoFactory.getUserDao(), DaoFactory.getCategoryDao(), DaoFactory.getItemDao(),
                    DaoFactory.getFavoriteDao(), DaoFactory.getFlowRecordDao(), DaoFactory.getReviewDao(),
                    DaoFactory.getStatDao(), DaoFactory.getOperationLogDao(), DaoFactory.getSysConfigDao());
        }

        static DaoSet forDatabase(DBUtil database) {
            return new DaoSet(new UserDaoImpl(database), new CategoryDaoImpl(database), new ItemDaoImpl(database),
                    new FavoriteDaoImpl(database), new FlowRecordDaoImpl(database), new ReviewDaoImpl(database),
                    new StatDaoImpl(database), new OperationLogDaoImpl(database), new SysConfigDaoImpl(database));
        }
    }
}
