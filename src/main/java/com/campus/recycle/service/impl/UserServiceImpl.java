package com.campus.recycle.service.impl;

import com.campus.recycle.dao.OperationLogDao;
import com.campus.recycle.dao.UserDao;
import com.campus.recycle.dao.factory.DaoFactory;
import com.campus.recycle.entity.PageResult;
import com.campus.recycle.entity.PageSpec;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.User;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.exception.ValidationException;
import com.campus.recycle.service.UserService;
import com.campus.recycle.service.support.AuditLog;
import com.campus.recycle.service.support.Guards;
import com.campus.recycle.service.support.LogAction;
import com.campus.recycle.util.DBUtil;
import com.campus.recycle.util.PasswordUtil;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 账号业务实现：注册与口令校验规则、失败锁定、登录时间/日志事务。
 * 口令只在认证内部使用，不进入日志、快照或异常提示。
 */
public final class UserServiceImpl implements UserService {
    /** 连续失败达到该次数即锁定 */
    private static final int MAX_FAILURES = 5;
    /** 锁定窗口毫秒数 */
    private static final long LOCK_MILLIS = 10L * 60 * 1000;
    private static final String USERNAME_PATTERN = "[A-Za-z0-9_]{3,20}";
    private static final int PASSWORD_MIN_LENGTH = 6;
    private static final int PASSWORD_MAX_LENGTH = 20;
    private static final int NICKNAME_MAX_CODE_POINTS = 30;

    private final UserDao users;
    private final OperationLogDao logs;
    private final PasswordUtil passwords;
    private final TxSupport tx;
    private final Map<String, FailRecord> failures = new ConcurrentHashMap<>();
    private final AdminGuard adminGuard;

    /** 使用默认连接工厂与 DAO 构造。 */
    public UserServiceImpl() {
        this(DBUtil.getInstance(), DaoFactory.getUserDao(), DaoFactory.getOperationLogDao(), new PasswordUtil());
    }

    /**
     * 注入依赖，便于测试使用独立数据库。
     * @param database 连接工厂 @param users 用户 DAO @param logs 日志 DAO @param passwords 口令工具
     */
    public UserServiceImpl(DBUtil database, UserDao users, OperationLogDao logs, PasswordUtil passwords) {
        this.users = Objects.requireNonNull(users, "users");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.passwords = Objects.requireNonNull(passwords, "passwords");
        this.tx = new TxSupport(Objects.requireNonNull(database, "database"));
        this.adminGuard = new AdminGuard(tx, users);
    }

    @Override
    public SessionUser login(String username, String rawPassword) throws BusinessException {
        User account = authenticate(username, rawPassword);
        LocalDateTime now = LocalDateTime.now();
        return tx.call(connection -> completeLogin(connection, account, now));
    }

    /**
     * 校验凭据并完成失败计数：账号不存在、口令错误、账号禁用都按同一提示拒绝。
     * @param username 登录名 @param rawPassword 明文口令
     * @return 通过校验的账号
     * @throws BusinessException 凭据错误、账号禁用或处于锁定期
     */
    private User authenticate(String username, String rawPassword) {
        Guards.requireText(username, "username");
        Guards.requireText(rawPassword, "password");
        checkNotLocked(username);

        User account = users.findByUsername(username)
                .orElseThrow(() -> failure(username, ErrorCode.USER_NOT_FOUND));
        if (!passwords.verify(rawPassword, account.getPasswordHash(), account.getSalt())) {
            throw failure(username, ErrorCode.PASSWORD_ERROR);
        }
        if (!account.isEnabled()) {
            throw failure(username, ErrorCode.USER_DISABLED);
        }
        failures.remove(username);
        return account;
    }

    /**
     * 在事务内复核账号可用性、记录登录时间与日志，返回最新快照。
     * @param connection 事务连接 @param account 已认证的账号快照 @param now 登录时间
     * @return 会话快照
     */
    private SessionUser completeLogin(Connection connection, User account, LocalDateTime now) {
        int userId = account.getUserId();
        User current = users.findById(connection, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if (!Objects.equals(current.getPasswordHash(), account.getPasswordHash())) {
            throw new BusinessException(ErrorCode.PASSWORD_ERROR);
        }
        if (!current.isEnabled()) {
            throw new BusinessException(ErrorCode.USER_DISABLED);
        }
        Guards.requireUpdated(users.updateLastLogin(connection, userId, now), "登录时间更新");
        logs.insert(connection, AuditLog.of(userId, LogAction.USER_LOGIN, "登录成功"));
        return SessionUser.from(current);
    }

    @Override
    public void register(String username, String rawPassword, String nickname) throws BusinessException {
        if (username == null || !username.matches(USERNAME_PATTERN)) {
            throw new ValidationException("username", ErrorCode.VALIDATION_ERROR);
        }
        validatePassword(rawPassword, "password");
        Guards.requireLength(nickname, NICKNAME_MAX_CODE_POINTS, "nickname");
        if (users.findByUsername(username).isPresent()) {
            throw new BusinessException(ErrorCode.USERNAME_DUPLICATED);
        }
        String salt = passwords.generateSalt();
        String hash = passwords.hash(rawPassword, salt);
        User user = new User(username, hash, salt, nickname);
        tx.run(connection -> {
            if (users.findByUsername(connection, username).isPresent()) {
                throw new BusinessException(ErrorCode.USERNAME_DUPLICATED);
            }
            int userId = users.insert(connection, user);
            logs.insert(connection, AuditLog.of(userId, LogAction.USER_REGISTER, "账号注册成功"));
            return null;
        });
    }

    @Override
    public void changePassword(int userId, String oldPwd, String newPwd) throws BusinessException {
        Guards.requirePositive(userId, "userId");
        Guards.requireText(oldPwd, "oldPwd");
        validatePassword(newPwd, "newPwd");
        User account = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND_BY_ID));
        if (!passwords.verify(oldPwd, account.getPasswordHash(), account.getSalt())) {
            throw new BusinessException(ErrorCode.PASSWORD_ERROR);
        }
        String salt = passwords.generateSalt();
        String hash = passwords.hash(newPwd, salt);
        tx.run(connection -> {
            User current = Guards.requireActiveUser(users, connection, userId);
            if (!Objects.equals(current.getPasswordHash(), account.getPasswordHash())) {
                throw new BusinessException(ErrorCode.PASSWORD_ERROR);
            }
            Guards.requireUpdated(users.updatePassword(connection, userId, hash, salt), "口令更新");
            logs.insert(connection, AuditLog.of(userId, LogAction.PASSWORD_CHANGE, "口令已更新"));
            return null;
        });
    }

    @Override
    public PageResult<User> pageUsers(String keyword, int pageNo, int pageSize, SessionUser admin)
            throws BusinessException {
        PageSpec spec = PageSpec.normalize(pageNo, pageSize);
        return adminGuard.call(admin,
                connection -> users.findByPage(connection, keyword, spec.getPageNo(), spec.getPageSize()));
    }

    @Override
    @Deprecated(forRemoval = true)
    public PageResult<User> pageUsers(String keyword, int pageNo, int pageSize) {
        PageSpec spec = PageSpec.normalize(pageNo, pageSize);
        return users.findByPage(keyword, spec.getPageNo(), spec.getPageSize());
    }

    private BusinessException failure(String username, ErrorCode code) {
        FailRecord record = failures.compute(username, (key, old) -> {
            FailRecord current = old == null ? new FailRecord() : old;
            current.count++;
            current.lastFailure = System.currentTimeMillis();
            return current;
        });
        if (record.count >= MAX_FAILURES) {
            return new BusinessException(ErrorCode.LOGIN_LOCKED);
        }
        return new BusinessException(code);
    }

    private void checkNotLocked(String username) {
        FailRecord record = failures.get(username);
        if (record == null) { return; }
        long now = System.currentTimeMillis();
        if (now - record.lastFailure >= LOCK_MILLIS) {
            failures.remove(username, record);
            return;
        }
        if (record.count >= MAX_FAILURES) {
            throw new BusinessException(ErrorCode.LOGIN_LOCKED);
        }
    }

    private static void validatePassword(String password, String field) {
        boolean lengthOk = password != null
                && password.length() >= PASSWORD_MIN_LENGTH && password.length() <= PASSWORD_MAX_LENGTH;
        boolean mixed = lengthOk
                && password.chars().anyMatch(Character::isLetter)
                && password.chars().anyMatch(Character::isDigit);
        if (!mixed) {
            throw new ValidationException(field, ErrorCode.VALIDATION_ERROR);
        }
    }

    private static final class FailRecord {
        private int count;
        private long lastFailure;
    }
}
