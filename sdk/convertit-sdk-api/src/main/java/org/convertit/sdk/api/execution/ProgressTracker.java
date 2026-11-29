package org.convertit.sdk.api.execution;

/**
 * Progress reporting, cooperative cancellation, and pause/resume checkpoint contract
 * provided by {@code JobOrchestratorService} ({@code REQ-GUI-005}, {@code NFR-PERF-04}).
 */
public interface ProgressTracker {

    /**
     * Reports progress to the Core UI Shell (throttled to 30 Hz max to avoid flooding the JavaFX thread).
     *
     * @param completedUnits   items, pages, or bytes processed so far
     * @param totalUnits       total expected units (or {@code -1} if indeterminate stream)
     * @param currentItemLabel human-readable phase or sanitized item label
     */
    void reportProgress(long completedUnits, long totalUnits, String currentItemLabel);

    /**
     * Mandatory checkpoint that modules must invoke inside every page, entry, row, or chunk loop.
     *
     * <ul>
     *   <li>If the user clicked <strong>Pause</strong>, parks the worker virtual thread cleanly until Resume or Cancel.</li>
     *   <li>If the user clicked <strong>Cancel</strong>, immediately throws {@link OperationCancelledException}.</li>
     * </ul>
     *
     * @throws OperationCancelledException if cancellation has been requested
     */
    void checkCancelledAndPausePoint() throws OperationCancelledException;

    /** Returns {@code true} if the user has requested job cancellation. */
    boolean isCancelRequested();
}
