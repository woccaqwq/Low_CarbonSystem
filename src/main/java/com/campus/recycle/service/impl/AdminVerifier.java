package com.campus.recycle.service.impl;

import com.campus.recycle.dao.UserDao;
import com.campus.recycle.entity.User;
import com.campus.recycle.entity.enums.Role;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import java.sql.Connection;
import java.util.Objects;

/**
 * 管理员实时复核：不信任界面传回的 {@link com.campus.recycle.entity.SessionUser}，
 * 在当前事务内重新读取账号并确认角色与状态。
 */
final class AdminVerifier {
    private final UserDao users;

    AdminVerifier(UserDao users) {
        this.users = Objects.requireNonNull(users, "users");
    }

    /**
     * @param connection 事务连接 @param adminId 操作人编号
     * @throws BusinessException 账号不存在、非管理员或已禁用
     */
    void verify(Connection connection, int adminId) {
        User current = users.findById(connection, adminId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_DENIED));
        if (current.getRole() != Role.ADMIN || !current.isEnabled()) {
            throw new BusinessException(ErrorCode.PERMISSION_DENIED);
        }
    }
}
