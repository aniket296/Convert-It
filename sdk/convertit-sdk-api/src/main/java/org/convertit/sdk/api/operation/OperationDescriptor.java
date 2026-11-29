package org.convertit.sdk.api.operation;

import org.convertit.sdk.api.options.OptionDescriptor;

import java.util.List;
import java.util.Objects;

/**
 * Immutable metadata descriptor registering an operation in the Convert It Operation Catalogue ({@code Doc 4 Section 5.1}).
 */
public record OperationDescriptor(
        String operationId,
        String moduleId,
        String title,
        String shortSummary,
        String categoryId,
        String subcategoryId,
        List<String> searchKeywords,
        InputMultiplicity multiplicity,
        boolean supportsStreaming,
        boolean supportsPauseResume,
        boolean requiresConfirmation,
        List<FormatSupportEntry> supportedFormats,
        List<OptionDescriptor<?>> options
) {
    public OperationDescriptor {
        Objects.requireNonNull(operationId, "operationId must not be null");
        if (!operationId.matches("^op\\.[a-z0-9]+(\\.[a-z0-9_]+)+$")) {
            throw new IllegalArgumentException("Invalid operationId pattern (expected op.<domain>.<verb>): " + operationId);
        }
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        if (!moduleId.matches("^org\\.convertit\\.mod\\.[a-z0-9]+(\\.[a-z0-9]+)*$")) {
            throw new IllegalArgumentException("Invalid moduleId pattern: " + moduleId);
        }
        Objects.requireNonNull(title, "title must not be null");
        if (title.isBlank()) throw new IllegalArgumentException("title must not be blank");
        Objects.requireNonNull(shortSummary, "shortSummary must not be null");
        if (shortSummary.isBlank()) throw new IllegalArgumentException("shortSummary must not be blank");
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(subcategoryId, "subcategoryId must not be null");
        searchKeywords = searchKeywords == null ? List.of() : List.copyOf(searchKeywords);
        Objects.requireNonNull(multiplicity, "multiplicity must not be null");
        Objects.requireNonNull(supportedFormats, "supportedFormats must not be null");
        if (supportedFormats.isEmpty()) {
            throw new IllegalArgumentException("OperationDescriptor must declare at least one FormatSupportEntry");
        }
        supportedFormats = List.copyOf(supportedFormats);
        options = options == null ? List.of() : List.copyOf(options);
    }
}
