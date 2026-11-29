package org.convertit.sdk.api.result;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Sealed result hierarchy returned by {@code OperationHandler.execute(ExecutionContext)} ({@code Doc 4 Section 7.2}).
 *
 * <p>Enforces honest reporting of full success, partial extraction/recovery with item-level diagnostics
 * ({@code REQ-SAF-009}), and structured failure.
 */
public sealed interface OperationResult
        permits OperationResult.Success,
                OperationResult.PartialSuccess,
                OperationResult.Failure {

    /** Indicates 100% of items were processed cleanly without warnings or skipped items. */
    record Success(
            int processedItemCount,
            long totalBytesProduced,
            Duration elapsed,
            Map<String, String> summaryMetrics
    ) implements OperationResult {
        public Success {
            if (processedItemCount < 0) throw new IllegalArgumentException("processedItemCount must be >= 0");
            if (totalBytesProduced < 0) throw new IllegalArgumentException("totalBytesProduced must be >= 0");
            Objects.requireNonNull(elapsed, "elapsed must not be null");
            summaryMetrics = summaryMetrics == null ? Map.of() : Map.copyOf(summaryMetrics);
        }
    }

    /**
     * Returned when a subset of items or archive entries succeeded while one or more items
     * encountered corruption, password mismatch, or format limitations ({@code REQ-SAF-009}).
     */
    record PartialSuccess(
            int succeededItemCount,
            int failedOrSkippedItemCount,
            long totalBytesProduced,
            Duration elapsed,
            List<ItemDiagnostic> itemDiagnostics,
            Map<String, String> summaryMetrics
    ) implements OperationResult {
        public PartialSuccess {
            if (succeededItemCount < 0) throw new IllegalArgumentException("succeededItemCount must be >= 0");
            if (failedOrSkippedItemCount <= 0) {
                throw new IllegalArgumentException("PartialSuccess requires failedOrSkippedItemCount > 0");
            }
            if (totalBytesProduced < 0) throw new IllegalArgumentException("totalBytesProduced must be >= 0");
            Objects.requireNonNull(elapsed, "elapsed must not be null");
            Objects.requireNonNull(itemDiagnostics, "itemDiagnostics must not be null");
            if (itemDiagnostics.isEmpty()) {
                throw new IllegalArgumentException("PartialSuccess must include at least one ItemDiagnostic");
            }
            itemDiagnostics = List.copyOf(itemDiagnostics);
            summaryMetrics = summaryMetrics == null ? Map.of() : Map.copyOf(summaryMetrics);
        }
    }

    /** Returned when the operation could not produce valid output. */
    record Failure(
            ErrorCategory primaryCategory,
            String errorCode,
            String userMessage,
            String remediationHint,
            List<ItemDiagnostic> details
    ) implements OperationResult {
        public Failure {
            Objects.requireNonNull(primaryCategory, "primaryCategory must not be null");
            Objects.requireNonNull(errorCode, "errorCode must not be null");
            if (errorCode.isBlank()) throw new IllegalArgumentException("errorCode must not be blank");
            Objects.requireNonNull(userMessage, "userMessage must not be null");
            remediationHint = remediationHint == null ? "" : remediationHint;
            details = details == null ? List.of() : List.copyOf(details);
        }
    }
}
