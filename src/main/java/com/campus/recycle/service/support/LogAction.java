package com.campus.recycle.service.support;

/**
 * 操作日志动作代码。取值与历史数据、管理员筛选保持一致，新增动作只能追加。
 * 集中定义替代各处散落的字面量，避免动作码拼写不一致。
 */
public enum LogAction {
    /** 登录成功 */
    USER_LOGIN,
    /** 账号注册成功 */
    USER_REGISTER,
    /** 修改口令 */
    PASSWORD_CHANGE,
    /** 发布物品 */
    ITEM_PUBLISH,
    /** 修改物品 */
    ITEM_UPDATE,
    /** 本人下架物品 */
    ITEM_OFFLINE,
    /** 确认成交 */
    FLOW_CONFIRM,
    /** 取消意向 */
    FLOW_CANCEL,
    /** 提交评价 */
    REVIEW_SUBMIT,
    /** 管理员违规下架 */
    ADMIN_OFFLINE,
    /** 管理员启停账号 */
    ADMIN_TOGGLE_USER,
    /** 管理员新增分类 */
    CATEGORY_CREATE,
    /** 管理员修改分类 */
    CATEGORY_UPDATE,
    /** 管理员启停分类 */
    CATEGORY_TOGGLE,
    /** 管理员删除分类 */
    CATEGORY_DELETE;

    /** @return 写入 operation_log.action 的代码值 */
    public String code() { return name(); }
}
