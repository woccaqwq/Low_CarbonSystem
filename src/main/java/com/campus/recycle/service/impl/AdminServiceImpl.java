package com.campus.recycle.service.impl;

import com.campus.recycle.dao.ItemDao;
import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.Item;
import com.campus.recycle.entity.OperationLog;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.User;
import com.campus.recycle.entity.enums.ItemStatus;
import com.campus.recycle.entity.enums.Role;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.service.AdminService;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.Limits;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.util.DBUtil;
import java.util.List;
import java.util.Objects;

/**
 * 管理员业务实现：三个用例共用 {@link AdminGuard} 的"门面守卫 → 事务 → 事务内复核"骨架，
 * 类内只保留各自的业务判断，不再重复书写权限检查与事务样板。
 */
public final class AdminServiceImpl implements AdminService {
    private final ItemDao items;
    private final UserDao users;
    private final OperationLogDao logs;
    private final AdminGuard adminGuard;

    /** 使用默认连接工厂与 DAO 构造。 */
    public AdminServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getItemDao(), DaoFactory.getUserDao(), DaoFactory.getOperationLogDao());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     */
    public AdminServiceImpl(DBUtil database, ItemDao items, UserDao users, OperationLogDao logs) {
        Objects.requireNonNull(database, "database");
        this.items = Objects.requireNonNull(items, "items");
        this.users = Objects.requireNonNull(users, "users");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.adminGuard = new AdminGuard(new TxSupport(database), users);
    }

    @Override
    public void offlineIllegalItem(int itemId, String reason, SessionUser admin) throws BusinessException {
        Guards.requirePositive(itemId, "itemId");
        Guards.requireText(reason, "reason");
        Guards.requireLength(reason, Limits.TEXT_MAX_CODE_POINTS, "reason");
        adminGuard.run(admin, connection -> {
            Item item = items.findById(connection, itemId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.ITEM_NOT_FOUND));
            if (item.getStatus() == ItemStatus.FLOWED) {
                throw new BusinessException(ErrorCode.FLOW_STATUS_ILLEGAL);
            }
            Guards.requireUpdated(items.offlineWithReason(connection, itemId, reason), "违规下架");
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.ADMIN_OFFLINE,
                    "违规下架物品编号=" + itemId + "，原因=" + reason));
            return null;
        });
    }

    @Override
    public void toggleUserStatus(int userId, boolean enable, SessionUser admin) throws BusinessException {
        Guards.requirePositive(userId, "userId");
        Guards.requireAdmin(admin);
        if (userId == admin.getUserId()) {
            throw new BusinessException(ErrorCode.PERMISSION_DENIED);
        }
        adminGuard.run(admin, connection -> {
            User target = users.findById(connection, userId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND_BY_ID));
            if (target.getRole() == Role.ADMIN) {
                throw new BusinessException(ErrorCode.PERMISSION_DENIED);
            }
            Guards.requireUpdated(users.updateStatus(connection, userId, enable ? 0 : 1), "账号状态更新");
            logs.insert(connection, AuditLog.of(admin.getUserId(), LogAction.ADMIN_TOGGLE_USER,
                    (enable ? "启用" : "禁用") + "用户编号=" + userId));
            return null;
        });
    }

    @Override
    public List<OperationLog> recentLogs(int limit, SessionUser admin) throws BusinessException {
        Guards.requireRange(limit, Limits.LOG_LIMIT_MIN, Limits.LOG_LIMIT_MAX, "limit");
        return adminGuard.call(admin, connection -> logs.findRecent(connection, limit));
    }

    @Override
    @Deprecated(forRemoval = true)
    public List<OperationLog> recentLogs(int limit) throws BusinessException {
        Guards.requireRange(limit, Limits.LOG_LIMIT_MIN, Limits.LOG_LIMIT_MAX, "limit");
        return logs.findRecent(limit);
    }
}
