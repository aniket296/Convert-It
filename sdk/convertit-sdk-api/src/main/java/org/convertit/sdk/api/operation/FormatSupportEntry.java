package org.convertit.sdk.api.operation;

import org.convertit.sdk.api.format.SupportLevel;

import java.util.Objects;

/**
 * Declares the exact {@link SupportLevel} and mandatory limitation disclosure for an
 * {@code (inputFormatId -> outputFormatId)} pair handled by an operation ({@code REQ-OPS-004}, Rule 7.A).
 *
 * @param inputFormatId        canonical input format ID (e.g. {@code "fmt.pdf"})
 * @param outputFormatId       canonical output format ID (same as {@code inputFormatId} for read-only inspection)
 * @param supportLevel         one of the 6 authoritative support levels
 * @param limitationDisclosure mandatory non-blank user disclosure whenever {@code supportLevel != SupportLevel.FULL}
 */
public record FormatSupportEntry(
        String inputFormatId,
        String outputFormatId,
        SupportLevel supportLevel,
        String limitationDisclosure
) {
    public FormatSupportEntry {
        Objects.requireNonNull(inputFormatId, "inputFormatId must not be null");
        if (inputFormatId.isBlank()) throw new IllegalArgumentException("inputFormatId must not be blank");
        Objects.requireNonNull(outputFormatId, "outputFormatId must not be null");
        if (outputFormatId.isBlank()) throw new IllegalArgumentException("outputFormatId must not be blank");
        Objects.requireNonNull(supportLevel, "supportLevel must not be null");
        limitationDisclosure = limitationDisclosure == null ? "" : limitationDisclosure.trim();
        if (supportLevel.requiresLimitationDisclosure() && limitationDisclosure.isEmpty()) {
            throw new IllegalArgumentException(
                    "SupportLevel." + supportLevel + " for (" + inputFormatId + " -> " + outputFormatId
                            + ") requires a non-empty limitationDisclosure (Rule 7.A)."
            );
        }
    }
}
