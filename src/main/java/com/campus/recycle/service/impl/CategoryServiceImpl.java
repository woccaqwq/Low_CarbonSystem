package com.campus.recycle.service.impl;

import com.campus.recycle.dao.CategoryDao;
import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.ItemQuery;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.CategoryService;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.util.DBUtil;
import java.sql.Connection;
import java.util.List;
import java.util.Objects;

/**
 * 分类业务实现：仅二级分类（一级 + 子级），管理员维护动作全部写入操作日志。
 * 重名、层级与引用关系在业务层先判，数据层唯一约束与删除触发器作为最后防线。
 */
public final class CategoryServiceImpl implements CategoryService {
    private static final int NAME_MAX_CODE_POINTS = 20;
    private static final int SORT_MIN = 0;
    private static final int SORT_MAX = 9999;

    private final CategoryDao categories;
    private final ItemDao items;
    private final OperationLogDao logs;
    private final TxSupport tx;
    private final AdminVerifier verifier;

    /** 使用默认连接工厂与 DAO 构造。 */
    public CategoryServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getCategoryDao(), DaoFactory.getItemDao(),
                DaoFactory.getUserDao(), DaoFactory.getOperationLogDao());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     */
    public CategoryServiceImpl(DBUtil database, CategoryDao categories, ItemDao items,
                               UserDao users, OperationLogDao logs) {
        Objects.requireNonNull(database, "database");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.items = Objects.requireNonNull(items, "items");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.tx = new TxSupport(database);
        this.verifier = new AdminVerifier(users);
    }

    @Override
    public List<Category> listEnabled() {
        return categories.findEnabled();
    }

    @Override
    public List<Category> listAll(SessionUser admin) throws BusinessException {
        Guards.requireAdmin(admin);
        return tx.call(connection -> {
            verifier.verify(connection, admin.getUserId());
            return categories.findAll(connection);
        });
    }

    @Override
    public int create(String name, Integer parentId, int sortNo, SessionUser admin) throws BusinessException {
        String safeName = requireName(name);
        requireSortNo(sortNo);
        Guards.requireAdmin(admin);
        return tx.call(connection -> {
            verifier.verify(connection, admin.getUserId());
            requireParent(connection, parentId);
            requireNameUnique(connection, 0, safeName, parentId);
            int categoryId = categories.insert(connection, new Category(safeName, parentId, sortNo));
            if (categoryId <= 0) {
                throw new BusinessException(ErrorCode.CATEGORY_NAME_DUPLICATED);
            }
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.CATEGORY_CREATE,
                    "新增分类编号=" + categoryId + "，名称=" + safeName));
            return categoryId;
        });
    }

    @Override
    public void update(int categoryId, String name, Integer parentId, int sortNo, SessionUser admin)
            throws BusinessException {
        Guards.requirePositive(categoryId, "categoryId");
        String safeName = requireName(name);
        requireSortNo(sortNo);
        Guards.requireAdmin(admin);
        tx.run(connection -> {
            verifier.verify(connection, admin.getUserId());
            Category existing = categories.findById(connection, categoryId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.CATEGORY_NOT_FOUND));
            if (parentId != null && parentId == categoryId) {
                throw new com.campus.recycle.exception.ValidationException("parentId", ErrorCode.VALIDATION_ERROR);
            }
            requireParent(connection, parentId);
            requireNoChildWhenBecomingChild(connection, existing, parentId);
            requireNameUnique(connection, categoryId, safeName, parentId);
            Category updated = new Category(safeName, parentId, sortNo);
            updated.setCategoryId(categoryId);
            updated.setEnabled(existing.isEnabled());
            Guards.requireUpdated(categories.update(connection, updated), "分类修改");
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.CATEGORY_UPDATE,
                    "修改分类编号=" + categoryId + "，名称=" + safeName));
            return null;
        });
    }

    @Override
    public void setEnabled(int categoryId, boolean enabled, SessionUser admin) throws BusinessException {
        Guards.requirePositive(categoryId, "categoryId");
        Guards.requireAdmin(admin);
        tx.run(connection -> {
            verifier.verify(connection, admin.getUserId());
            requireExisting(connection, categoryId);
            Guards.requireUpdated(categories.updateEnabled(connection, categoryId, enabled), "分类启停");
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.CATEGORY_TOGGLE,
                    (enabled ? "启用" : "停用") + "分类编号=" + categoryId));
            return null;
        });
    }

    @Override
    public void delete(int categoryId, SessionUser admin) throws BusinessException {
        Guards.requirePositive(categoryId, "categoryId");
        Guards.requireAdmin(admin);
        tx.run(connection -> {
            verifier.verify(connection, admin.getUserId());
            requireExisting(connection, categoryId);
            if (isReferencedByItem(connection, categoryId)) {
                throw new BusinessException(ErrorCode.CATEGORY_IN_USE);
            }
            Guards.requireUpdated(categories.deleteById(connection, categoryId), "分类删除");
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.CATEGORY_DELETE,
                    "删除分类编号=" + categoryId));
            return null;
        });
    }

    private static String requireName(String name) {
        Guards.requireText(name, "name");
        Guards.requireLength(name, NAME_MAX_CODE_POINTS, "name");
        return name.trim();
    }

    private static void requireSortNo(int sortNo) {
        if (sortNo < SORT_MIN || sortNo > SORT_MAX) {
            throw new com.campus.recycle.exception.ValidationException("sortNo", ErrorCode.VALIDATION_ERROR);
        }
    }

    private void requireExisting(Connection connection, int categoryId) {
        if (categories.findById(connection, categoryId).isEmpty()) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_FOUND);
        }
    }

    /** 只允许指向存在且自身为一级分类的父节点，保证分类树不超过两级。 */
    private void requireParent(Connection connection, Integer parentId) {
        if (parentId == null) { return; }
        Guards.requirePositive(parentId, "parentId");
        Category parent = categories.findById(connection, parentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CATEGORY_NOT_FOUND));
        if (!parent.isRoot()) {
            throw new com.campus.recycle.exception.ValidationException("parentId", ErrorCode.VALIDATION_ERROR);
        }
    }

    /** 已有子分类的一级分类不能改为子分类，否则会形成三级结构。 */
    private void requireNoChildWhenBecomingChild(Connection connection, Category existing, Integer parentId) {
        if (parentId == null) { return; }
        boolean hasChild = categories.findAll(connection).stream()
                .anyMatch(category -> category.getParentId() != null
                        && category.getParentId() == existing.getCategoryId());
        if (hasChild) {
            throw new com.campus.recycle.exception.ValidationException("parentId", ErrorCode.VALIDATION_ERROR);
        }
    }

    private void requireNameUnique(Connection connection, int categoryId, String name, Integer parentId) {
        boolean duplicated = categories.findAll(connection).stream()
                .anyMatch(category -> category.getCategoryId() != categoryId
                        && name.equals(category.getName())
                        && Objects.equals(parentId, category.getParentId()));
        if (duplicated) {
            throw new BusinessException(ErrorCode.CATEGORY_NAME_DUPLICATED);
        }
    }

    private boolean isReferencedByItem(Connection connection, int categoryId) {
        ItemQuery query = ItemQuery.builder().categoryId(categoryId).status(null)
                .pageSize(com.campus.recycle.entity.PageSpec.MIN_PAGE_SIZE).build();
        return items.search(connection, query).getTotal() > 0;
    }
}
