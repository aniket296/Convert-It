package org.convertit.sdk.api.result;

import java.util.List;
import java.util.Objects;

/**
 * Structured report produced during Stage 5 (Pre-Flight Validation, {@code FR-COR-05})
 * prior to launching Stage 6 execution.
 *
 * @param valid       {@code true} if the job can proceed to execution
 * @param issues      blocking errors or non-blocking limitation warnings discovered during pre-flight
 * @param passwordRequired {@code true} if one or more inputs are encrypted and require a transient password
 */
public record ValidationReport(
        boolean valid,
        List<ItemDiagnostic> issues,
        boolean passwordRequired
) {
    public ValidationReport {
        issues = issues == null ? List.of() : List.copyOf(issues);
    }

    public static ValidationReport ok() {
        return new ValidationReport(true, List.of(), false);
    }

    public static ValidationReport okWithWarnings(List<ItemDiagnostic> warnings) {
        return new ValidationReport(true, warnings, false);
    }

    public static ValidationReport invalid(ItemDiagnostic blockingError) {
        Objects.requireNonNull(blockingError, "blockingError must not be null");
        boolean pwdNeeded = blockingError.category() == ErrorCategory.PASSWORD_REQUIRED_OR_WRONG;
        return new ValidationReport(false, List.of(blockingError), pwdNeeded);
    }
}
