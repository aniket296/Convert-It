package org.convertit.core.services.orchestrator;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.util.concurrent.Semaphore;

/**
 * Adaptive Resource Governor ({@code REQ-OPS-001}, {@code Doc 3 Section 3}, {@code UDP-004}).
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Bounds concurrent heavy jobs across windows via a fair concurrency permit semaphore.</li>
 *   <li>Monitors live JVM heap utilization via {@link MemoryMXBean}.</li>
 *   <li>Determines dynamically whether a job buffer of size {@code estimatedBytes} should be processed
 *       in memory or spilled to disk-backed streaming inside {@code job-<id>/tmp/}.</li>
 * </ul>
 */
public final class AdaptiveResourceGovernor {

    public enum ProcessingStrategy {
        IN_MEMORY_DIRECT,
        DISK_BACKED_STREAMING
    }

    private final int maxConcurrentJobs;
    private final long baseInMemoryThresholdBytes;
    private final Semaphore jobConcurrencyPermits;
    private final MemoryMXBean memoryBean;

    public AdaptiveResourceGovernor(int maxConcurrentJobs, long baseInMemoryThresholdBytes) {
        if (maxConcurrentJobs <= 0) throw new IllegalArgumentException("maxConcurrentJobs must be > 0");
        if (baseInMemoryThresholdBytes <= 0) {
            throw new IllegalArgumentException("baseInMemoryThresholdBytes must be > 0");
        }
        this.maxConcurrentJobs = maxConcurrentJobs;
        this.baseInMemoryThresholdBytes = baseInMemoryThresholdBytes;
        this.jobConcurrencyPermits = new Semaphore(maxConcurrentJobs, true);
        this.memoryBean = ManagementFactory.getMemoryMXBean();
    }

    /** Creates a governor with default settings (4 concurrent jobs, 64 MB in-memory threshold per {@code UDP-004}). */
    public static AdaptiveResourceGovernor withDefaults() {
        int cores = Runtime.getRuntime().availableProcessors();
        int concurrency = Math.max(2, Math.min(4, cores / 2));
        return new AdaptiveResourceGovernor(concurrency, 64L * 1024 * 1024);
    }

    public int maxConcurrentJobs() {
        return maxConcurrentJobs;
    }

    public long baseInMemoryThresholdBytes() {
        return baseInMemoryThresholdBytes;
    }

    /**
     * Decides whether a payload of {@code payloadSizeBytes} can safely remain in memory or must stream
     * via disk-backed staging ({@code REQ-OPS-001}).
     */
    public ProcessingStrategy decideStrategy(long payloadSizeBytes) {
        if (payloadSizeBytes < 0 || payloadSizeBytes > effectiveInMemoryThresholdBytes()) {
            return ProcessingStrategy.DISK_BACKED_STREAMING;
        }
        return ProcessingStrategy.IN_MEMORY_DIRECT;
    }

    /**
     * Computes the effective in-memory cutoff in bytes, automatically scaling down by 50% if free JVM heap
     * drops below 30% ({@code UDP-004}).
     */
    public long effectiveInMemoryThresholdBytes() {
        MemoryUsage heap = memoryBean.getHeapMemoryUsage();
        long max = heap.getMax() > 0 ? heap.getMax() : Runtime.getRuntime().maxMemory();
        long used = heap.getUsed();
        double freeRatio = (double) Math.max(0L, max - used) / (double) Math.max(1L, max);
        if (freeRatio < 0.30) {
            return Math.max(4L * 1024 * 1024, baseInMemoryThresholdBytes / 2);
        }
        return baseInMemoryThresholdBytes;
    }

    public void acquireJobPermit() throws InterruptedException {
        jobConcurrencyPermits.acquire();
    }

    public void releaseJobPermit() {
        jobConcurrencyPermits.release();
    }
}
