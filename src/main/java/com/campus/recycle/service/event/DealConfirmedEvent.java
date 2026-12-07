package com.campus.recycle.service.event;

/**
 * 成交已确认事件：成交结算在完成状态迁移后发布，承载后续联动所需的全部事实，
 * 监听方不再回头查询流转或物品表，避免结算代码与附加业务互相耦合。
 *
 * @param flowId 流转编号
 * @param itemId 物品编号
 * @param sellerId 卖家编号
 * @param buyerId 买家编号
 */
public record DealConfirmedEvent(int flowId, int itemId, int sellerId, int buyerId) {
}
