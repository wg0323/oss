package com.osplatform.platform.reconcile.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.entity.ReconcileStat;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 对账条目 Mapper：条目 CRUD 与按类型/状态统计。
 *
 * @author os-platform
 */
@Mapper
public interface ReconcileItemMapper extends BaseMapper<OsReconcileItem> {

    /**
     * 按日期统计各类型、各状态的条目数（看板汇总）。
     */
    @Results(id = "reconcileStatMap", value = {
            @Result(column = "item_type", property = "itemType"),
            @Result(column = "status", property = "status"),
            @Result(column = "total", property = "total")
    })
    @Select("SELECT item_type, status, COUNT(*) AS total FROM os_reconcile_item "
            + "WHERE task_date = #{taskDate} GROUP BY item_type, status")
    List<ReconcileStat> countByTypeAndStatus(@Param("taskDate") LocalDate taskDate);
}
