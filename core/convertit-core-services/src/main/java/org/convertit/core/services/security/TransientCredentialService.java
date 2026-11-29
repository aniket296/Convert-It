package org.convertit.core.services.security;

import org.convertit.sdk.api.security.TransientSecret;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Job-scoped in-memory vault for transient operation passwords ({@code REQ-SAF-010}, {@code Doc 3 Section 3}).
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Secrets are keyed strictly by {@code (jobId, optionKey)} so a password entered for Job A can
 *       never be silently reused by an unrelated Job B.</li>
 *   <li>Calling {@link #destroyJobSecrets(String)} inside {@code JobOrchestratorService}'s {@code finally}
 *       block deterministically zeroizes every {@code char[]} buffer associated with that job.</li>
 *   <li>Zero persistence to disk, registry, or logs.</li>
 * </ul>
 */
public final class TransientCredentialService implements AutoCloseable {

    private final Map<String, Map<String, TransientSecret>> secretsByJobId = new ConcurrentHashMap<>();

    /** Creates an empty in-memory transient credential service. */
    public TransientCredentialService() {
    }

    /**
     * Registers a transient password for a specific {@code jobId} and {@code optionKey}.
     * The caller's {@code rawPasswordChars} array is immediately wiped with {@code '\0'}.
     */
    public void storeJobSecret(String jobId, String optionKey, char[] rawPasswordChars) {
        Objects.requireNonNull(jobId, "jobId must not be null");
        Objects.requireNonNull(optionKey, "optionKey must not be null");
        Objects.requireNonNull(rawPasswordChars, "rawPasswordChars must not be null");

        Map<String, TransientSecret> jobMap = secretsByJobId.computeIfAbsent(jobId, k -> new ConcurrentHashMap<>());
        TransientSecret previous = jobMap.put(optionKey, new TransientSecret(rawPasswordChars));
        if (previous != null) {
            previous.close();
        }
    }

    /** Retrieves the transient secret scoped to {@code (jobId, optionKey)}, if present and not yet destroyed. */
    public Optional<TransientSecret> getJobSecret(String jobId, String optionKey) {
        Objects.requireNonNull(jobId, "jobId must not be null");
        Objects.requireNonNull(optionKey, "optionKey must not be null");
        Map<String, TransientSecret> jobMap = secretsByJobId.get(jobId);
        if (jobMap == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(jobMap.get(optionKey));
    }

    /**
     * Deterministically zeroizes and removes all secrets belonging to {@code jobId}
     * ({@code REQ-SAF-010}). Always invoked in {@code JobOrchestratorService} {@code finally} blocks.
     */
    public void destroyJobSecrets(String jobId) {
        if (jobId == null) {
            return;
        }
        Map<String, TransientSecret> removed = secretsByJobId.remove(jobId);
        if (removed != null) {
            for (TransientSecret secret : removed.values()) {
                secret.close();
            }
            removed.clear();
        }
    }

    /** Returns the number of jobs currently holding active secrets in memory. */
    public int activeJobSecretCount() {
        return secretsByJobId.size();
    }

    /** Zeroizes all remaining secrets on application shutdown. */
    @Override
    public void close() {
        for (String jobId : secretsByJobId.keySet()) {
            destroyJobSecrets(jobId);
        }
        secretsByJobId.clear();
    }
}
