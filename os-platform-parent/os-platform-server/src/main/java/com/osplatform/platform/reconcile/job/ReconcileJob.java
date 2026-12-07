package com.osplatform.platform.reconcile.job;

import com.osplatform.platform.reconcile.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日对账任务：每日 04:00 执行，ShedLock 保证双实例单执行。
 *
 * @author os-platform
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReconcileJob {

    private final ReconcileService reconcileService;

    @Scheduled(cron = "0 0 4 * * ?")
    @SchedulerLock(name = "os:job:reconcile-daily", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void run() {
        try {
            reconcileService.runDaily();
        } catch (RuntimeException ex) {
            log.error("每日对账任务失败", ex);
        }
    }
}
