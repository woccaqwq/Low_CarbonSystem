package com.campus.recycle.integration;

import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.StatReport;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** 集成测试：成员三反馈的业务接口缺口，逐项验证新增接口在真实数据库上的行为。 */
class Iteration3ServiceApiIntegrationTest extends IntegrationFixture {

    @Test
    @DisplayName("分类选择：启用列表随启停与父级状态变化")
    void categorySelectionFollowsAvailability() throws Exception {
        seedAdmin("admin01", "管理员");
        int rootId = seedRoot("教材");
        seedCategory("数码");

        login("admin01");
        // 新增子分类并确认可选列表包含父子两级
        int childId = facade.createCategory("计算机教材", rootId, 1);
        List<Category> enabled = facade.enabledCategories();
        assertTrue(enabled.stream().anyMatch(category -> category.getCategoryId() == childId));

        // 停用父分类后，子分类不再出现在可选列表
        facade.setCategoryEnabled(rootId, false);
        List<Category> afterDisable = facade.enabledCategories();
        assertTrue(afterDisable.stream().noneMatch(category -> category.getCategoryId() == rootId));
        assertTrue(afterDisable.stream().noneMatch(category -> category.getCategoryId() == childId));
        // 管理员维护列表仍保留停用分类
        assertTrue(facade.allCategories().stream().anyMatch(category -> category.getCategoryId() == rootId));
    }

    @Test
    @DisplayName("分类维护：新增、改名、重名校验与引用保护")
    void categoryMaintenanceCoversCrudRules() throws Exception {
        seedStudent("seller01", "卖家");
        seedAdmin("admin01", "管理员");
        int rootId = seedRoot("教材");

        login("admin01");
        int created = facade.createCategory("数码", null, 2);
        assertTrue(created > 0);
        // 同级重名
        BusinessException duplicated = assertThrows(BusinessException.class,
                () -> facade.createCategory("数码", null, 3));
        assertEquals(ErrorCode.CATEGORY_NAME_DUPLICATED, duplicated.getCode());
        // 改名冲突
        facade.createCategory("文体", null, 4);
        BusinessException renamed = assertThrows(BusinessException.class,
                () -> facade.updateCategory(created, "文体", null, 2));
        assertEquals(ErrorCode.CATEGORY_NAME_DUPLICATED, renamed.getCode());
        // 不允许三级分类
        int childId = facade.createCategory("子类", rootId, 1);
        assertThrows(ValidationException.class, () -> facade.createCategory("孙类", childId, 1));

        facade.updateCategory(created, "数码配件", null, 5);
        assertEquals("数码配件", facade.allCategories().stream()
                .filter(category -> category.getCategoryId() == created)
                .findFirst().orElseThrow().getName());

        // 被物品引用的分类不能删除
        int published = facade.publishItem(itemForm(childId, "引用分类的物品", 5));
        assertTrue(published > 0);
        assertEquals(ErrorCode.CATEGORY_IN_USE,
                assertThrows(BusinessException.class, () -> facade.deleteCategory(childId)).getCode());
        BusinessException inUse = assertThrows(BusinessException.class, () -> facade.deleteCategory(rootId));
        assertEquals(ErrorCode.CATEGORY_IN_USE, inUse.getCode());
        facade.deleteCategory(created);
        assertTrue(facade.allCategories().stream()
                .noneMatch(category -> category.getCategoryId() == created));
    }

    @Test
    @DisplayName("我的收藏与收藏状态可查询")
    void favoriteListAndStateAreQueryable() throws Exception {
        seedStudent("seller01", "卖家");
        seedStudent("buyer01", "买家");
        int categoryId = seedCategory("教材");

        login("seller01");
        int first = facade.publishItem(itemForm(categoryId, "教材一", 10));
        int second = facade.publishItem(itemForm(categoryId, "教材二", 12));
        facade.logout();

        login("buyer01");
        assertFalse(facade.isFavorite(first));
        facade.favorite(first);
        facade.favorite(second);
        assertTrue(facade.isFavorite(first));
        assertEquals(2, facade.myFavorites(1, 100).getTotal());
        assertEquals("教材一", facade.myFavorites(1, 100).getItems().stream()
                .filter(favorite -> favorite.getItemId() == first)
                .findFirst().orElseThrow().getItem().getTitle());
        facade.unfavorite(first);
        assertFalse(facade.isFavorite(first));
        assertEquals(1, facade.myFavorites(1, 100).getTotal());
    }

    @Test
    @DisplayName("个人统计只统计本人发布与本人参与的流转")
    void personalReportIsScopedToOwner() throws Exception {
        seedStudent("seller01", "卖家一");
        seedStudent("seller02", "卖家二");
        seedAdmin("admin01", "管理员");
        int categoryId = seedCategory("教材");

        login("seller01");
        facade.publishItem(itemForm(categoryId, "教材一", 10));
        facade.publishItem(itemForm(categoryId, "教材二", 11));
        StatReport mine = facade.myReport(null, null);
        assertEquals(2, mine.getOverview().getCounts().getOnSaleItemCount());
        facade.logout();

        login("seller02");
        facade.publishItem(itemForm(categoryId, "教材三", 13));
        assertEquals(1, facade.myReport(null, null).getOverview().getCounts().getOnSaleItemCount());
        facade.logout();

        login("admin01");
        assertEquals(3, facade.platformReport(null, null).getOverview().getCounts().getOnSaleItemCount());
    }

    @Test
    @DisplayName("活跃用户排行按成交权重降序，且仅管理员可查")
    void activeUserRankingWeightsDeals() throws Exception {
        seedStudent("seller01", "卖家");
        seedStudent("buyer01", "买家");
        seedStudent("idle01", "只看不买");
        seedAdmin("admin01", "管理员");
        int categoryId = seedCategory("教材");

        login("seller01");
        int itemId = facade.publishItem(itemForm(categoryId, "教材", 10));
        facade.publishItem(itemForm(categoryId, "教材二", 10));
        facade.logout();
        login("buyer01");
        int flowId = facade.requestFlow(itemId, "想要");
        facade.logout();
        login("seller01");
        facade.confirmDeal(flowId);
        facade.logout();

        login("admin01");
        List<com.campus.recycle.entity.ActiveUserStat> ranking = facade.topActiveUsers(10);
        assertEquals(3, ranking.size());
        assertEquals("seller01", users.findById(ranking.get(0).getUserId()).orElseThrow().getUsername());
        assertEquals(1, ranking.get(0).getDealCount());
        assertEquals(2, ranking.get(0).getPublishedItemCount());
        assertEquals(4, ranking.get(0).getActivityScore());
        assertEquals(2, ranking.get(1).getActivityScore());
        assertEquals(0, ranking.get(2).getDealCount() + ranking.get(2).getPublishedItemCount());
        assertThrows(ValidationException.class, () -> facade.topActiveUsers(0));
    }
}
