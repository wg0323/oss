package com.osplatform.platform.quota.job;

import com.osplatform.platform.app.entity.OsApp;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.service.QuotaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 配额校准任务：每日 05:00 按文件记录重算用量，差异超过 1% 记 WARN（一期只告警不阻断）。
 *
 * @author os-platform
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuotaCalibrateJob {

    private final AppService appService;

    private final QuotaService quotaService;

    @Scheduled(cron = "0 0 5 * * ?")
    @SchedulerLock(name = "os:job:calibrate-quota", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void calibrate() {
        for (OsApp app : appService.list()) {
            try {
                OsQuotaUsage before = quotaService.getByAppId(app.getId());
                quotaService.recalibrate(app.getId());
                warnIfDiverged(app.getId(), before, quotaService.getByAppId(app.getId()));
            } catch (RuntimeException ex) {
                log.warn("配额校准失败 appId={}", app.getId(), ex);
            }
        }
    }

    private void warnIfDiverged(Long appId, OsQuotaUsage before, OsQuotaUsage after) {
        if (before == null || after == null) {
            return;
        }
        if (exceededOnePercent(before.getUsedBytes(), after.getUsedBytes())
                || exceededOnePercent(before.getReservedBytes(), after.getReservedBytes())) {
            log.warn("配额校准差异超过 1% appId={} usedBytes {}->{} reservedBytes {}->{}",
                    appId, before.getUsedBytes(), after.getUsedBytes(),
                    before.getReservedBytes(), after.getReservedBytes());
        }
    }

    private boolean exceededOnePercent(long before, long after) {
        if (before == after) {
            return false;
        }
        long base = Math.max(Math.abs(before), 1L);
        return Math.abs(after - before) * 100L / base > 1L;
    }
}
