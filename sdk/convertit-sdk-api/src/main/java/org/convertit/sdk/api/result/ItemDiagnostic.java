package org.convertit.sdk.api.result;

import java.util.Objects;

/**
 * Item-level diagnostic entry explaining why a specific page, archive entry, table, or file
 * was skipped, partially recovered, or rejected ({@code REQ-SAF-009}).
 *
 * @param itemIdentifier logical item name (e.g. {@code "page-14"} or {@code "docs/invoice.pdf"})
 * @param category       structured error category
 * @param errorCode      deterministic machine code (e.g. {@code "ERR_ARC_CRC_MISMATCH"})
 * @param userMessage    clear, honest explanation displayed to the user
 * @param remediationHint actionable guidance for resolving the issue
 */
public record ItemDiagnostic(
        String itemIdentifier,
        ErrorCategory category,
        String errorCode,
        String userMessage,
        String remediationHint
) {
    public ItemDiagnostic {
        Objects.requireNonNull(itemIdentifier, "itemIdentifier must not be null");
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(errorCode, "errorCode must not be null");
        if (errorCode.isBlank()) throw new IllegalArgumentException("errorCode must not be blank");
        Objects.requireNonNull(userMessage, "userMessage must not be null");
        remediationHint = remediationHint == null ? "" : remediationHint;
    }
}
