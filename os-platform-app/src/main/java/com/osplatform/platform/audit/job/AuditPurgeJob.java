package com.osplatform.platform.audit.job;

import com.osplatform.platform.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 审计清理任务：每日 05:30 删除超保留期审计，ShedLock 保证双实例单执行。
 *
 * @author os-platform
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditPurgeJob {

    private final AuditService auditService;

    @Scheduled(cron = "0 30 5 * * ?")
    @SchedulerLock(name = "os:job:purge-audit", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purge() {
        try {
            int deleted = auditService.purgeExpired();
            log.info("审计清理任务完成 deleted={}", deleted);
        } catch (RuntimeException ex) {
            log.error("审计清理任务失败", ex);
        }
    }
}
