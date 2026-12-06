package com.campus.recycle.service.factory;

import com.campus.recycle.service.AdminService;
import com.campus.recycle.service.CategoryService;
import com.campus.recycle.service.FlowService;
import com.campus.recycle.service.ItemService;
import com.campus.recycle.service.ReviewService;
import com.campus.recycle.service.StatService;
import com.campus.recycle.service.UserService;

/**
 * 按接口暴露默认 Service 单例，界面只依赖接口，测试可直接构造实现类注入依赖。
 * 装配细节已收敛到 {@link ServiceComposition}，本类只做静态入口转发，避免装配逻辑出现第二份。
 */
public final class ServiceFactory {
    private ServiceFactory() { }

    /** @return 默认装配，进程内唯一 */
    public static ServiceComposition composition() {
        return ServiceComposition.defaults();
    }

    /** @return 默认用户 Service 单例 */
    public static UserService getUserService() { return composition().userService(); }
    /** @return 默认物品 Service 单例 */
    public static ItemService getItemService() { return composition().itemService(); }
    /** @return 默认流转 Service 单例 */
    public static FlowService getFlowService() { return composition().flowService(); }
    /** @return 默认评价 Service 单例 */
    public static ReviewService getReviewService() { return composition().reviewService(); }
    /** @return 默认统计 Service 单例 */
    public static StatService getStatService() { return composition().statService(); }
    /** @return 默认管理员 Service 单例 */
    public static AdminService getAdminService() { return composition().adminService(); }
    /** @return 默认分类 Service 单例 */
    public static CategoryService getCategoryService() { return composition().categoryService(); }
}
