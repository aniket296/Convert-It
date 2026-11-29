package org.convertit.sdk.api.operation;

import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationExecutionException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;

/**
 * Primary execution contract for every operation registered by a Convert It module ({@code Doc 4 Section 5.1}).
 */
public interface OperationHandler {

    /** Returns the immutable metadata, format support matrix, and option descriptors for this operation. */
    OperationDescriptor descriptor();

    /**
     * Stage 5: Pre-Flight Validation ({@code FR-COR-05}).
     *
     * <p>Verifies option consistency, input count/format compatibility, and whether a transient password
     * is required prior to launching the job worker.
     */
    ValidationReport validate(ValidationContext context);

    /**
     * Stage 6: Core Execution into Managed Staging ({@code FR-COR-06}).
     *
     * <p>Implementations must:
     * <ul>
     *   <li>Read inputs exclusively through {@code context.inputs()} read-only streams/channels.</li>
     *   <li>Write outputs exclusively through {@code context.outputSink()}.</li>
     *   <li>Invoke {@code context.progress().checkCancelledAndPausePoint()} inside processing loops.</li>
     *   <li>Perform zero network calls and zero writes to persistent user history.</li>
     * </ul>
     */
    OperationResult execute(ExecutionContext context) throws OperationExecutionException;
}
