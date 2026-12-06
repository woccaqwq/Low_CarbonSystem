package com.campus.recycle.service.support;

import com.campus.recycle.entity.OperationLog;
import java.util.Objects;

/**
 * 业务审计日志工厂：统一动作码来源，并保证摘要不含口令、哈希、盐或原始表单。
 * 调用方只提供已脱敏的编号与固定说明。
 */
public final class AuditLog {
    private AuditLog() { }

    /**
     * 构造待写入的业务日志。
     * @param userId 操作人编号 @param action 动作码 @param detail 已脱敏的安全摘要
     * @return 未持久化的日志对象
     */
    public static OperationLog of(Integer userId, LogAction action, String detail) {
        Objects.requireNonNull(action, "action");
        return new OperationLog(userId, action.code(), detail == null ? "" : detail);
    }

    /**
     * 以"某某编号=值"的形式构造安全的编号摘要。
     * @param label 摘要标签 @param identity 业务编号
     * @return 安全摘要文本
     */
    public static String reference(String label, Object identity) {
        return label + "=" + identity;
    }
}
