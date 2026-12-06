package com.campus.recycle.service;

import com.campus.recycle.entity.Category;
import com.campus.recycle.entity.SessionUser;
import com.campus.recycle.exception.BusinessException;
import java.util.List;

/**
 * 分类业务：检索可选分类（发布表单与筛选）与管理员维护（增改、启停、删除）。
 * 启停与父级可用性由数据层触发器共同保证，删除受物品引用保护。
 */
public interface CategoryService {
    /**
     * 查询当前可用分类：自身启用且父分类启用，供发布表单与检索筛选使用。
     * @return 可用分类，按排序号与编号升序
     */
    List<Category> listEnabled();

    /**
     * 查询全部分类，含停用分类，仅供管理员维护。
     * @param admin 操作人快照 @return 全部分类
     * @throws BusinessException 非管理员
     */
    List<Category> listAll(SessionUser admin) throws BusinessException;

    /**
     * 新增分类。
     * @param name 名称 1–20 字 @param parentId 父分类编号，null 表示一级分类
     * @param sortNo 排序号，不小于 0 @param admin 操作人
     * @return 新分类编号
     * @throws BusinessException 非管理员、父分类不存在、层级超过二级或同级重名
     */
    int create(String name, Integer parentId, int sortNo, SessionUser admin) throws BusinessException;

    /**
     * 修改分类名称、父级与排序号。
     * @param categoryId 分类编号 @param name 新名称 @param parentId 新父分类或 null
     * @param sortNo 排序号 @param admin 操作人
     * @throws BusinessException 非管理员、分类不存在、层级非法或同级重名
     */
    void update(int categoryId, String name, Integer parentId, int sortNo, SessionUser admin)
            throws BusinessException;

    /**
     * 启用或停用分类；停用后该分类不再出现在可选列表中，已发布物品保留原分类。
     * @param categoryId 分类编号 @param enabled true 启用 / false 停用 @param admin 操作人
     * @throws BusinessException 非管理员或分类不存在
     */
    void setEnabled(int categoryId, boolean enabled, SessionUser admin) throws BusinessException;

    /**
     * 删除分类；被物品引用时拒绝删除。
     * @param categoryId 分类编号 @param admin 操作人
     * @throws BusinessException 非管理员、分类不存在或仍被物品引用
     */
    void delete(int categoryId, SessionUser admin) throws BusinessException;
}
