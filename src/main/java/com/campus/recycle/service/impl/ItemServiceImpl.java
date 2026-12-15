package com.campus.recycle.service.impl;

import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.FavoriteDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.Favorite;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.ItemForm;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.PageSpec;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.exception.ValidationException;
import com.campus.recycle.service.ItemService;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** 物品业务实现：所有权、分类、状态守卫与发布/下架日志事务。 */
public final class ItemServiceImpl implements ItemService {
    private final ItemDao items;
    private final CategoryDao categories;
    private final FavoriteDao favorites;
    private final UserDao users;
    private final OperationLogDao logs;
    private final TxSupport tx;

    /** 使用默认连接工厂与 DAO 构造。 */
    public ItemServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getItemDao(), DaoFactory.getCategoryDao(),
                DaoFactory.getFavoriteDao(), DaoFactory.getUserDao(), DaoFactory.getOperationLogDao());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     */
    public ItemServiceImpl(DBUtil database, ItemDao items, CategoryDao categories, FavoriteDao favorites,
                           UserDao users, OperationLogDao logs) {
        Objects.requireNonNull(database, "database");
        this.items = Objects.requireNonNull(items, "items");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.favorites = Objects.requireNonNull(favorites, "favorites");
        this.users = Objects.requireNonNull(users, "users");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.tx = new TxSupport(database);
    }

    @Override
    public int publish(ItemForm form, SessionUser owner) throws BusinessException {
        Objects.requireNonNull(form, "form");
        Guards.requireLogin(owner);
        return tx.call(connection -> {
            requireActiveUser(connection, owner.getUserId());
            requireCategory(connection, form.getCategoryId());
            if (items.publishedRecently(connection, owner.getUserId(), form.getTitle())) {
                throw new ValidationException("title", ErrorCode.ITEM_DUPLICATED);
            }
            Item item = new Item();
            item.setOwnerId(owner.getUserId());
            applyForm(item, form);
            int newId = items.insert(connection, item);
            logs.insert(connection, AuditLog.of(owner.getUserId(), LogAction.ITEM_PUBLISH,
                    AuditLog.reference("发布物品编号", newId)));
            return newId;
        });
    }

    @Override
    public void update(int itemId, ItemForm form, SessionUser operator) throws BusinessException {
        Objects.requireNonNull(form, "form");
        Guards.requireLogin(operator);
        tx.run(connection -> {
            requireActiveUser(connection, operator.getUserId());
            Item item = requireItem(connection, itemId);
            requireOwnerOf(item, operator.getUserId());
            requireMutable(item);
            if (!Objects.equals(item.getCategoryId(), form.getCategoryId())) {
                requireCategory(connection, form.getCategoryId());
            }
            applyForm(item, form);
            Guards.requireUpdated(items.update(connection, item), "物品修改");
            logs.insert(connection, AuditLog.of(operator.getUserId(), LogAction.ITEM_UPDATE,
                    AuditLog.reference("修改物品编号", itemId)));
            return null;
        });
    }

    @Override
    public void offline(int itemId, SessionUser operator) throws BusinessException {
        Guards.requireLogin(operator);
        tx.run(connection -> {
            requireActiveUser(connection, operator.getUserId());
            Item item = requireItem(connection, itemId);
            requireOwnerOf(item, operator.getUserId());
            requireOnSale(item);
            Guards.requireUpdated(items.updateStatus(connection, itemId, ItemStatus.OFF_SHELF), "物品下架");
            logs.insert(connection, AuditLog.of(operator.getUserId(), LogAction.ITEM_OFFLINE,
                    AuditLog.reference("下架物品编号", itemId)));
            return null;
        });
    }

    @Override
    public Optional<Item> detail(int itemId) {
        if (itemId <= 0) { return Optional.empty(); }
        items.increaseViewCount(itemId);
        return items.findById(itemId);
    }

    @Override
    public PageResult<Item> search(ItemQuery query) {
        ItemQuery effective = query == null ? ItemQuery.builder().build() : query;
        return items.search(effective);
    }

    @Override
    public void favorite(int itemId, int userId) throws BusinessException {
        Guards.requirePositive(itemId, "itemId");
        Guards.requirePositive(userId, "userId");
        tx.run(connection -> {
            requireItem(connection, itemId);
            requireActiveUser(connection, userId);
            favorites.insert(connection, new Favorite(userId, itemId));
            return null;
        });
    }

    @Override
    public void unfavorite(int itemId, int userId) throws BusinessException {
        Guards.requirePositive(itemId, "itemId");
        Guards.requirePositive(userId, "userId");
        tx.run(connection -> {
            requireActiveUser(connection, userId);
            favorites.deleteByUserAndItem(connection, userId, itemId);
            return null;
        });
    }

    @Override
    public PageResult<Favorite> listFavorites(int userId, int pageNo, int pageSize) {
        PageSpec spec = PageSpec.normalize(pageNo, pageSize);
        if (userId <= 0) {
            return new PageResult<>(List.of(), 0, spec.getPageNo(), spec.getPageSize());
        }
        return favorites.findByUser(userId, spec.getPageNo(), spec.getPageSize());
    }

    @Override
    public boolean isFavorite(int itemId, int userId) {
        if (itemId <= 0 || userId <= 0) { return false; }
        return favorites.exists(userId, itemId);
    }

    @Override
    public Optional<String> offlineReason(int itemId, int ownerId) {
        if (itemId <= 0 || ownerId <= 0) { return Optional.empty(); }
        return items.findOfflineReasonForOwner(itemId, ownerId);
    }

    private static void applyForm(Item item, ItemForm form) {
        item.setTitle(form.getTitle());
        item.setDescription(form.getDescription());
        item.setPrice(form.getPrice());
        item.setTradeType(form.getTradeType());
        item.setCategoryId(form.getCategoryId());
        item.setTags(form.getTags());
    }

    private Item requireItem(Connection connection, int itemId) {
        Guards.requirePositive(itemId, "itemId");
        return items.findById(connection, itemId).orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
    }

    private void requireCategory(Connection connection, Integer categoryId) {
        if (categoryId == null) throw new ValidationException("categoryId", ErrorCode.CATEGORY_UNAVAILABLE);
        Category child = categories.findById(connection, categoryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CATEGORY_NOT_FOUND));
        if (child.isRoot() || !child.isEnabled() || categories.findById(connection, child.getParentId())
                .filter(parent -> parent.isRoot() && parent.isEnabled()).isEmpty()) {
            throw new ValidationException("categoryId", ErrorCode.CATEGORY_UNAVAILABLE);
        }
    }

    private void requireActiveUser(Connection connection, int userId) {
        Guards.requireActiveUser(users, connection, userId);
    }

    private static void requireOwnerOf(Item item, int userId) {
        if (item.getOwnerId() != userId) { throw new BusinessException(ErrorCode.PERMISSION_DENIED); }
    }

    private static void requireMutable(Item item) {
        if (item.getStatus() == ItemStatus.FLOWED) { throw new BusinessException(ErrorCode.FLOW_STATUS_ILLEGAL); }
    }

    private static void requireOnSale(Item item) {
        if (item.getStatus() != ItemStatus.ON_SALE) { throw new BusinessException(ErrorCode.FLOW_STATUS_ILLEGAL); }
    }
}
