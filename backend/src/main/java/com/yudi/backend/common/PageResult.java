package com.yudi.backend.common;

import com.baomidou.mybatisplus.core.metadata.IPage;

import java.util.Collections;
import java.util.List;

/**
 * 统一分页响应结构。
 *
 * @param records 当前页数据列表
 * @param total   总记录数
 * @param current 当前页码（从 1 开始）
 * @param size    每页条数
 * @param pages   总页数
 * @param <T>     记录元素类型
 */
public record PageResult<T>(
        List<T> records,
        long total,
        long current,
        long size,
        long pages
) {

    /**
     * 从 MyBatis-Plus 分页对象构造。
     */
    public static <T> PageResult<T> of(IPage<T> page) {
        if (page == null) {
            return empty(1L, 10L);
        }
        List<T> list = page.getRecords() == null ? Collections.emptyList() : page.getRecords();
        return new PageResult<>(list, page.getTotal(), page.getCurrent(), page.getSize(), page.getPages());
    }

    /**
     * 从已有分页元数据与转换后的记录列表构造。
     */
    public static <T> PageResult<T> of(List<T> records, long total, long current, long size) {
        long safeSize = Math.max(size, 1L);
        long pages = (total + safeSize - 1) / safeSize;
        List<T> list = records == null ? Collections.emptyList() : records;
        return new PageResult<>(list, total, current, safeSize, pages);
    }

    /**
     * 空分页结果。
     */
    public static <T> PageResult<T> empty(long current, long size) {
        return new PageResult<>(Collections.emptyList(), 0L, current, size, 0L);
    }
}
