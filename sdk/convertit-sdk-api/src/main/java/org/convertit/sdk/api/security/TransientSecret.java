package org.convertit.sdk.api.security;

import java.util.Arrays;
import java.util.Objects;

/**
 * Zeroizable in-memory container for transient operation passwords ({@code REQ-SAF-010}).
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Never converts the password into an immutable {@link String} on the JVM heap.</li>
 *   <li>Zeroizes the source array passed to the constructor immediately upon copying.</li>
 *   <li>Wipes its internal {@code char[]} buffer with {@code '\0'} inside {@link #close()}.</li>
 *   <li>Never serializes or prints the secret in {@link #toString()}.</li>
 * </ul>
 */
public final class TransientSecret implements AutoCloseable {

    private final char[] secretChars;
    private volatile boolean destroyed;

    /**
     * Copies {@code source} into an isolated internal buffer and immediately overwrites {@code source} with {@code '\0'}.
     *
     * @param source caller-supplied character array containing the transient password
     */
    public TransientSecret(char[] source) {
        Objects.requireNonNull(source, "source char[] must not be null");
        this.secretChars = Arrays.copyOf(source, source.length);
        Arrays.fill(source, '\0');
        this.destroyed = false;
    }

    /**
     * Borrows the live character array for immediate decryption/encryption key derivation.
     *
     * @return the underlying character array
     * @throws IllegalStateException if this secret has already been closed/zeroized
     */
    public char[] borrowChars() {
        if (destroyed) {
            throw new IllegalStateException("TransientSecret has already been zeroized and cannot be reused.");
        }
        return secretChars;
    }

    /** Returns the length in characters of the secret while active, or {@code 0} once destroyed. */
    public int length() {
        return destroyed ? 0 : secretChars.length;
    }

    /** Returns {@code true} if {@link #close()} has been invoked and the buffer has been zeroized. */
    public boolean isDestroyed() {
        return destroyed;
    }

    @Override
    public void close() {
        Arrays.fill(secretChars, '\0');
        destroyed = true;
    }

    @Override
    public String toString() {
        return "TransientSecret[REDACTED, destroyed=" + destroyed + "]";
    }
}
