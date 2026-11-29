package org.convertit.sdk.api.execution;

import org.convertit.sdk.api.result.ErrorCategory;

import java.util.Objects;

/**
 * Checked exception thrown by {@code OperationHandler.execute(ExecutionContext)} on unrecoverable
 * operational failure.
 */
public class OperationExecutionException extends Exception {

    private final ErrorCategory category;
    private final String errorCode;

    public OperationExecutionException(ErrorCategory category, String errorCode, String message) {
        super(message);
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    public OperationExecutionException(ErrorCategory category, String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    public ErrorCategory category() {
        return category;
    }

    public String errorCode() {
        return errorCode;
    }
}
