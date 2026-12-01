package com.osplatform.client.internal;

import com.osplatform.client.ProgressListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 聚合进度：并发分片共享，按 1MiB 步长节流回调。
 *
 * @author os-platform
 */
final class ProgressTracker {

    private static final Logger LOG = LoggerFactory.getLogger(ProgressTracker.class);

    private static final long REPORT_STEP_BYTES = 1024L * 1024;

    private final long total;

    private final ProgressListener listener;

    private final AtomicLong transferred = new AtomicLong();

    private long lastReported;

    ProgressTracker(long total, ProgressListener listener) {
        this.total = total;
        this.listener = listener;
    }

    synchronized void reset(long value) {
        transferred.set(value);
        lastReported = value;
        notifyListener(value);
    }

    synchronized void add(long delta) {
        long current = transferred.addAndGet(delta);
        if (current >= total || current - lastReported >= REPORT_STEP_BYTES) {
            lastReported = current;
            notifyListener(Math.min(current, total));
        }
    }

    private void notifyListener(long value) {
        if (listener == null) {
            return;
        }
        try {
            listener.onProgress(Math.min(value, total), total);
        } catch (RuntimeException ex) {
            LOG.warn("进度回调异常，已忽略", ex);
        }
    }
}
