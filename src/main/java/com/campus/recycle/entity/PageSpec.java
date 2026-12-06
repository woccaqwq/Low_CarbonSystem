package com.campus.recycle.entity;

/** 分页参数归一化结果，集中分页边界常量，避免各处重复出现 1、10、100 等魔法值。 */
public final class PageSpec {
    /** 每页最小条数，与 DAO 约定一致 */
    public static final int MIN_PAGE_SIZE = 10;
    /** 每页最大条数，与 DAO 约定一致 */
    public static final int MAX_PAGE_SIZE = 100;
    /** 界面默认每页条数 */
    public static final int DEFAULT_PAGE_SIZE = 20;

    private final int pageNo;
    private final int pageSize;

    private PageSpec(int pageNo, int pageSize) {
        this.pageNo = pageNo;
        this.pageSize = pageSize;
    }

    /**
     * 归一化界面传入的分页参数：页码至少为 1，每页条数限制在约定区间内。
     * @param pageNo 请求页码 @param pageSize 请求每页条数
     * @return 可直接传给 DAO 的分页参数
     */
    public static PageSpec normalize(int pageNo, int pageSize) {
        int safePage = Math.max(1, pageNo);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(MIN_PAGE_SIZE, pageSize));
        return new PageSpec(safePage, safeSize);
    }

    /** @return 归一化后的页码 */
    public int getPageNo() { return pageNo; }

    /** @return 归一化后的每页条数 */
    public int getPageSize() { return pageSize; }
}
