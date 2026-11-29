package org.convertit.sdk.api.format;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable metadata descriptor registering a file format in the Convert It registry.
 *
 * @param formatId          permanent unique format identifier (e.g. {@code "fmt.pdf"}, {@code "fmt.archive.7z"})
 * @param displayName       human-readable format title
 * @param category          top-level format category (e.g. {@code "DOCUMENTS"}, {@code "ARCHIVES"})
 * @param extensions        lowercase file extensions without leading dot (e.g. {@code "pdf"}, {@code "7z"})
 * @param mimeTypes         canonical IANA or vendor MIME types
 * @param signatures        magic-byte signatures used for header identification
 * @param isContainerFormat {@code true} if the format encapsulates inner entries or streams
 */
public record FormatDescriptor(
        String formatId,
        String displayName,
        String category,
        Set<String> extensions,
        Set<String> mimeTypes,
        List<MagicSignature> signatures,
        boolean isContainerFormat
) {
    public FormatDescriptor {
        Objects.requireNonNull(formatId, "formatId must not be null");
        if (!formatId.matches("^fmt\\.[a-z0-9]+(\\.[a-z0-9_]+)*$")) {
            throw new IllegalArgumentException("Invalid formatId pattern (expected fmt.<domain>.<name>): " + formatId);
        }
        Objects.requireNonNull(displayName, "displayName must not be null");
        if (displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        Objects.requireNonNull(category, "category must not be null");
        if (category.isBlank()) {
            throw new IllegalArgumentException("category must not be blank");
        }
        Objects.requireNonNull(extensions, "extensions must not be null");
        if (extensions.isEmpty()) {
            throw new IllegalArgumentException("extensions must contain at least one file extension");
        }
        extensions = extensions.stream()
                .map(ext -> ext.startsWith(".") ? ext.substring(1) : ext)
                .map(ext -> ext.toLowerCase(Locale.ROOT).trim())
                .filter(ext -> !ext.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        mimeTypes = mimeTypes == null ? Set.of() : Set.copyOf(mimeTypes);
        signatures = signatures == null ? List.of() : List.copyOf(signatures);
    }
}
