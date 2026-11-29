package org.convertit.sdk.api.execution;

/**
 * Thrown by {@link ProgressTracker#checkCancelledAndPausePoint()} when the user cancels
 * an active or paused operation ({@code REQ-GUI-005}, {@code NFR-PERF-04}).
 */
public class OperationCancelledException extends RuntimeException {

    public OperationCancelledException() {
        super("Operation was cancelled by the user.");
    }

    public OperationCancelledException(String message) {
        super(message);
    }
}
