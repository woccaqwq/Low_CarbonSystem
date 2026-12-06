package com.campus.recycle.service.impl;

import com.campus.recycle.dao.UserDao;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.service.support.Guards;
import java.sql.Connection;
import java.util.Objects;

/**
 * 管理员用例模板：把"门面快速失败 → 开启事务 → 事务内实时复核角色 → 执行用例"这一固定骨架
 * 收敛到一处。各管理员用例只需实现业务步骤，不再重复书写相同的三层守卫代码。
 * 复核仍走 {@link AdminVerifier}，因此界面回传的过期或伪造快照无法绕过数据库判定。
 */
final class AdminGuard {
    private final TxSupport tx;
    private final AdminVerifier verifier;

    AdminGuard(TxSupport tx, UserDao users) {
        this.tx = Objects.requireNonNull(tx, "tx");
        this.verifier = new AdminVerifier(users);
    }

    /**
     * 在受保护事务中执行一个返回结果的管理员用例。
     * @param admin 操作人快照 @param work 事务内业务步骤
     * @param <T> 返回类型 @return 业务步骤的返回值
     * @throws BusinessException 未登录、非管理员或账号已禁用
     */
    <T> T call(SessionUser admin, TxSupport.Work<T> work) throws BusinessException {
        Guards.requireAdmin(admin);
        return tx.call(connection -> {
            verifier.verify(connection, admin.getUserId());
            return work.run(connection);
        });
    }

    /**
     * 在受保护事务中执行一个无返回值的写用例。
     * @param admin 操作人快照 @param work 事务内业务步骤
     * @throws BusinessException 未登录、非管理员或账号已禁用
     */
    void run(SessionUser admin, TxSupport.Work<Void> work) throws BusinessException {
        call(admin, connection -> {
            work.run(connection);
            return null;
        });
    }

    /**
     * 允许在已开启的事务内复用同一复核逻辑（例如统计服务内部需要先复核再读多张表）。
     * @param connection 调用方事务连接 @param admin 操作人快照
     * @throws BusinessException 账号不存在、非管理员或已禁用
     */
    void verifyWithin(Connection connection, SessionUser admin) {
        verifier.verify(connection, admin.getUserId());
    }
}
