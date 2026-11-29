package org.convertit.sdk.api.format;

import java.util.Arrays;
import java.util.Objects;

/**
 * Deterministic magic-byte signature at a specific byte offset used by {@code FormatDetectionService}
 * to verify file headers prior to trusting file extensions ({@code FR-COR-05}).
 *
 * @param byteOffset non-negative byte offset from the start of the stream
 * @param magicBytes expected magic byte sequence (defensively copied)
 * @param mask       optional bitmask of equal length to {@code magicBytes}, or {@code null} for exact match
 */
public record MagicSignature(
        int byteOffset,
        byte[] magicBytes,
        byte[] mask
) {
    public MagicSignature {
        if (byteOffset < 0) {
            throw new IllegalArgumentException("byteOffset must be >= 0, got: " + byteOffset);
        }
        Objects.requireNonNull(magicBytes, "magicBytes must not be null");
        if (magicBytes.length == 0) {
            throw new IllegalArgumentException("magicBytes must not be empty");
        }
        magicBytes = Arrays.copyOf(magicBytes, magicBytes.length);
        if (mask != null) {
            if (mask.length != magicBytes.length) {
                throw new IllegalArgumentException("mask length must match magicBytes length");
            }
            mask = Arrays.copyOf(mask, mask.length);
        }
    }

    /** Convenience constructor for an exact-match magic signature with no bitmask. */
    public MagicSignature(int byteOffset, byte[] magicBytes) {
        this(byteOffset, magicBytes, null);
    }

    @Override
    public byte[] magicBytes() {
        return Arrays.copyOf(magicBytes, magicBytes.length);
    }

    @Override
    public byte[] mask() {
        return mask == null ? null : Arrays.copyOf(mask, mask.length);
    }

    /**
     * Checks whether the provided header buffer matches this magic signature.
     *
     * @param headerBuffer leading bytes read from an input file
     * @return {@code true} if {@code headerBuffer} is long enough and matches at {@code byteOffset}
     */
    public boolean matches(byte[] headerBuffer) {
        if (headerBuffer == null || headerBuffer.length < byteOffset + magicBytes.length) {
            return false;
        }
        for (int i = 0; i < magicBytes.length; i++) {
            byte actual = headerBuffer[byteOffset + i];
            byte expected = magicBytes[i];
            if (mask != null) {
                if ((actual & mask[i]) != (expected & mask[i])) {
                    return false;
                }
            } else if (actual != expected) {
                return false;
            }
        }
        return true;
    }
}
