package com.osplatform.platform.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

import java.util.List;

/**
 * 管理端分页响应。
 *
 * @param <T> 列表元素类型
 * @author os-platform
 */
@Getter
@Schema(description = "分页结果")
public class PageResult<T> {

    @Schema(description = "当前页数据")
    private final List<T> list;

    @Schema(description = "总条数", example = "128")
    private final int total;

    @Schema(description = "页码，从 1 起", example = "1")
    private final int pageNo;

    @Schema(description = "每页条数", example = "20")
    private final int pageSize;

    private PageResult(List<T> list, int total, int pageNo, int pageSize) {
        this.list = list;
        this.total = total;
        this.pageNo = pageNo;
        this.pageSize = pageSize;
    }

    public static <T> PageResult<T> of(List<T> list, long total, int pageNo, int pageSize) {
        return new PageResult<>(list, Math.toIntExact(total), pageNo, pageSize);
    }
}
