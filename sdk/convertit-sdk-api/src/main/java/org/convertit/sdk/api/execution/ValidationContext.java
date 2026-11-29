package org.convertit.sdk.api.execution;

import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagingOutputSink;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.security.TransientSecret;

import java.util.List;
import java.util.Optional;

/**
 * Context passed to {@code OperationHandler.validate(ValidationContext)} during Stage 5
 * Pre-Flight Validation ({@code FR-COR-05}).
 */
public interface ValidationContext {

    /** Unique job correlation ID. */
    String jobId();

    /** Read-only input sources selected by the user. */
    List<InputSource> inputs();

    /** User-configured option values. */
    OptionValues options();

    /** Borrows a transient secret (if supplied by the user) to verify encrypted header unlocking. */
    Optional<TransientSecret> peekSecret(String optionKey);

    /** Acquires a declared Shared Processing Engine contract registered in the module's manifest. */
    <E> E acquireSharedEngine(Class<E> engineContractClass);
}
