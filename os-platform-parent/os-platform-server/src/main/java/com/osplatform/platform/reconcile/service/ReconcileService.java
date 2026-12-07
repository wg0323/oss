package com.osplatform.platform.reconcile.service;

import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.reconcile.dto.ReconcileHandleDTO;
import com.osplatform.platform.reconcile.vo.ReconcileItemVO;
import com.osplatform.platform.reconcile.vo.ReconcileSummaryVO;

import java.time.LocalDate;

/**
 * 对账编排 Service（纯接口）：每日六类检查、汇总、条目查询与人工处置。
 *
 * @author os-platform
 */
public interface ReconcileService {

    /**
     * 每日对账：六类检查写入条目（按日期去重），COMPLETING 卡死与无主会话当场处理并记已处置。
     */
    void runDaily();

    /**
     * 按日期汇总六类数量与待处理/已忽略/已处置数。
     *
     * @param taskDate 对账日期
     * @return 汇总
     */
    ReconcileSummaryVO summarize(LocalDate taskDate);

    /**
     * 对账条目分页（按类型升序、ID 升序）。
     *
     * @param taskDate 对账日期
     * @param itemType 类型筛选，可为空
     * @param status   状态筛选，可为空
     * @param pageNo   页码，从 1 起
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageResult<ReconcileItemVO> pageItems(LocalDate taskDate, Integer itemType, Integer status,
                                         int pageNo, int pageSize);

    /**
     * 处置条目：DELETE_ORPHAN / IGNORE / MARK_ABNORMAL / ABORT_SESSION，处置前校验类型与当前状态，
     * 删除孤儿前复核对象仍无 DB 记录，处置完成后写审计。
     *
     * @param itemId 条目ID
     * @param dto    处置动作与说明
     */
    void handle(Long itemId, ReconcileHandleDTO dto);
}
