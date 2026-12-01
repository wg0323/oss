package com.osplatform.platform.upload.job;

import com.osplatform.platform.upload.service.UploadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 超时上传清理任务：每 10 分钟执行，ShedLock 保证双实例单执行。
 *
 * @author os-platform
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UploadCleanupJob {

    private final UploadService uploadService;

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    @SchedulerLock(name = "os:job:expire-sessions", lockAtMostFor = "PT9M", lockAtLeastFor = "PT30S")
    public void cleanup() {
        try {
            uploadService.cleanupExpired();
        } catch (RuntimeException ex) {
            log.error("超时上传清理任务失败", ex);
        }
    }
}
