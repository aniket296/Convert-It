package org.convertit.sdk.api.execution;

import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagingOutputSink;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.security.TransientSecret;

import java.util.List;
import java.util.Optional;

/**
 * Isolated runtime context passed to {@code OperationHandler.execute(ExecutionContext)} during
 * Stage 6 execution ({@code Doc 4 Section 7.1}).
 */
public interface ExecutionContext {

    /** Unique job correlation ID. */
    String jobId();

    /** Strictly read-only input file sources ({@code REQ-SAF-001}). */
    List<InputSource> inputs();

    /** User-configured option values. */
    OptionValues options();

    /** Guardrail-enforced staging output and scratch buffer allocator ({@code REQ-SAF-002}, {@code REQ-SAF-006}). */
    StagingOutputSink outputSink();

    /** Progress reporter and cooperative pause/cancel checkpoint tracker ({@code REQ-GUI-005}). */
    ProgressTracker progress();

    /**
     * Retrieves the transient zeroizable password entered by the user for {@code optionKey} ({@code REQ-SAF-010}).
     * The Core Host automatically closes/zeroizes all secrets in a {@code finally} block when {@code execute()} returns.
     */
    Optional<TransientSecret> consumeSecret(String optionKey);

    /** Acquires a declared Shared Processing Engine contract registered in the module's manifest. */
    <E> E acquireSharedEngine(Class<E> engineContractClass);
}
