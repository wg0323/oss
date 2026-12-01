package com.osplatform.platform.file.job;

import com.osplatform.platform.file.service.ObjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 回收站物理回收任务：每日 03:00 执行，ShedLock 保证双实例单执行。
 *
 * @author os-platform
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PurgeRecycleJob {

    private final ObjectService objectService;

    @Scheduled(cron = "0 0 3 * * ?")
    @SchedulerLock(name = "os:job:purge-recycle", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purge() {
        try {
            int purged = objectService.purgeReclaimed();
            log.info("回收站物理回收任务完成 purged={}", purged);
        } catch (RuntimeException ex) {
            log.error("回收站物理回收任务失败", ex);
        }
    }
}
