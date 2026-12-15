package com.campus.recycle.service.support;

import com.campus.recycle.dao.UserDao;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.entity.User;
import com.campus.recycle.exception.BusinessException;
import com.campus.recycle.exception.DataAccessException;
import com.campus.recycle.exception.ErrorCode;
import com.campus.recycle.exception.ValidationException;
import java.sql.Connection;

/**
 * 业务前置条件守卫：字段校验、会话所有权、管理员身份与"必需更新命中 1 行"的判定。
 * 抽取自各 Service 内重复的私有方法，保证同类规则在全系统使用同一错误码与提示。
 */
public final class Guards {
    private Guards() { }

    /**
     * 要求正整数编号。
     * @param value 待校验值 @param field 字段名，进入校验异常
     * @throws ValidationException 值不大于 0
     */
    public static void requirePositive(int value, String field) {
        if (value <= 0) { throw new ValidationException(field, ErrorCode.VALIDATION_ERROR); }
    }

    /**
     * 要求非空白文本。
     * @param value 待校验文本 @param field 字段名
     * @throws ValidationException 为 null 或空白
     */
    public static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, ErrorCode.VALIDATION_ERROR);
        }
    }

    /**
     * 要求文本非 null 且不超过给定码点数。
     * @param value 待校验文本，允许空串但不可为 null
     * @param maxCodePoints 最大码点数 @param field 字段名
     * @throws ValidationException 为 null 或超长
     */
    public static void requireLength(String value, int maxCodePoints, String field) {
        if (value == null || value.codePointCount(0, value.length()) > maxCodePoints) {
            throw new ValidationException(field, ErrorCode.VALIDATION_ERROR);
        }
    }

    /**
     * 要求整数值落在闭区间内；抽取自各 Service 重复的"上下界比较 + 抛校验异常"。
     * @param value 待校验值 @param min 下界（含） @param max 上界（含） @param field 字段名
     * @throws ValidationException 越界
     */
    public static void requireRange(int value, int min, int max, String field) {
        if (value < min || value > max) {
            throw new ValidationException(field, ErrorCode.VALIDATION_ERROR);
        }
    }

    /**
     * 要求调用方已登录；快照为空视为无权限，不向上层泄漏具体原因。
     * @param operator 会话快照，可为 null
     * @throws BusinessException 未登录
     */
    public static void requireLogin(SessionUser operator) {
        if (operator == null) { throw new BusinessException(ErrorCode.PERMISSION_DENIED); }
    }

    /**
     * 要求调用方为管理员；仅用于界面导航与快速失败，事务内仍需复核数据库角色。
     * @param operator 会话快照，可为 null
     * @throws BusinessException 非管理员或未登录
     */
    public static void requireAdmin(SessionUser operator) {
        if (operator == null || !operator.isAdmin()) {
            throw new BusinessException(ErrorCode.PERMISSION_DENIED);
        }
    }

    /**
     * 必需的单行写操作必须命中 1 行，否则视为并发或数据不一致故障。
     * @param rows 受影响行数 @param scene 场景描述，用于内部异常信息
     * @throws DataAccessException 受影响行数不等于 1
     */
    public static void requireUpdated(int rows, String scene) {
        if (rows != 1) {
            throw new DataAccessException(ErrorCode.DB_ERROR.getMessage(),
                    new IllegalStateException(scene + "预期更新 1 行，实际 " + rows + " 行"));
        }
    }

    /** 写入前在调用方事务中重新确认账号仍然存在且启用。 */
    public static User requireActiveUser(UserDao users, Connection connection, int userId) {
        return users.findById(connection, userId).filter(User::isEnabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERMISSION_DENIED));
    }
}
