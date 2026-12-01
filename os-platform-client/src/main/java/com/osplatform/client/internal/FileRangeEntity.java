package com.osplatform.client.internal;

import org.apache.hc.core5.function.Supplier;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 文件区间实体：可重复读取、长度已知并上报进度，用于普通 PUT 与分片 PUT。
 *
 * @author os-platform
 */
final class FileRangeEntity implements HttpEntity {

    private static final int COPY_BUFFER_SIZE = 8192;

    private final Path file;

    private final long offset;

    private final long length;

    private final ProgressTracker progress;

    FileRangeEntity(Path file, long offset, long length, ProgressTracker progress) {
        this.file = file;
        this.offset = offset;
        this.length = length;
        this.progress = progress;
    }

    @Override
    public boolean isRepeatable() {
        return true;
    }

    @Override
    public InputStream getContent() throws IOException {
        return new RangeInputStream(file, offset, length, progress);
    }

    @Override
    public void writeTo(OutputStream outStream) throws IOException {
        InputStream input = getContent();
        try {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                outStream.write(buffer, 0, read);
            }
        } finally {
            input.close();
        }
    }

    @Override
    public boolean isStreaming() {
        return true;
    }

    @Override
    public Supplier<List<? extends Header>> getTrailers() {
        return null;
    }

    @Override
    public long getContentLength() {
        return length;
    }

    @Override
    public String getContentType() {
        return null;
    }

    @Override
    public String getContentEncoding() {
        return null;
    }

    @Override
    public boolean isChunked() {
        return false;
    }

    @Override
    public Set<String> getTrailerNames() {
        return Collections.emptySet();
    }

    @Override
    public void close() {
    }

    /**
     * 文件区间输入流，读取时累加进度。
     */
    private static final class RangeInputStream extends InputStream {

        private final RandomAccessFile randomAccessFile;

        private final ProgressTracker progress;

        private long remaining;

        RangeInputStream(Path file, long offset, long length, ProgressTracker progress) throws IOException {
            this.randomAccessFile = new RandomAccessFile(file.toFile(), "r");
            this.randomAccessFile.seek(offset);
            this.remaining = length;
            this.progress = progress;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int value = randomAccessFile.read();
            if (value != -1) {
                remaining--;
                if (progress != null) {
                    progress.add(1);
                }
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int toRead = (int) Math.min(length, remaining);
            int read = randomAccessFile.read(buffer, offset, toRead);
            if (read > 0) {
                remaining -= read;
                if (progress != null) {
                    progress.add(read);
                }
            }
            return read;
        }

        @Override
        public void close() throws IOException {
            randomAccessFile.close();
        }
    }
}
