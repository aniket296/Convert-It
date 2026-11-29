package org.convertit.core.services.vfs;

import org.convertit.core.services.storage.ZeroHistoryConfigurationService;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Manages the per-session ephemeral scratch directory, NTFS user-only DACL hardening,
 * crash-recovery orphan sweep, job staging workspaces, and collision-safe output commits
 * ({@code REQ-SAF-002}, {@code REQ-SAF-003}, {@code REQ-SAF-005}, {@code Doc 7 Section 5}).
 */
public final class StagingAndScratchService implements AutoCloseable {

    /** Scoped workspace allocated for a single job execution. */
    public record JobStagingWorkspace(
            String jobId,
            Path jobRoot,
            Path jobTempDir,
            Path stagedOutputDir,
            GuardedStagingOutputSink outputSink
    ) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            ZeroHistoryConfigurationService.deleteRecursively(jobRoot);
        }
    }

    private final Path scratchRoot;
    private final String sessionId;
    private final Path sessionRoot;
    private final DecompressionBombPolicy bombPolicy;

    public StagingAndScratchService(Path scratchRoot, DecompressionBombPolicy bombPolicy) throws IOException {
        this.scratchRoot = Objects.requireNonNull(scratchRoot, "scratchRoot must not be null")
                .toAbsolutePath().normalize();
        this.bombPolicy = Objects.requireNonNull(bombPolicy, "bombPolicy must not be null");
        Files.createDirectories(this.scratchRoot);

        // Step 1 (Doc 3 Section 7.2): Sweep any leftover session-* directories from abnormal power loss
        sweepOrphanedSessions();

        // Step 2: Allocate isolated session-<uuid> folder and harden NTFS ACL to current user only
        this.sessionId = "session-" + UUID.randomUUID();
        this.sessionRoot = this.scratchRoot.resolve(this.sessionId);
        Files.createDirectories(this.sessionRoot.resolve("ipc"));
        Files.createDirectories(this.sessionRoot.resolve("jobs"));
        applyCurrentUserOnlyNtfsAcl(this.sessionRoot);
    }

    public String sessionId() {
        return sessionId;
    }

    public Path sessionRoot() {
        return sessionRoot;
    }

    /**
     * Sweeps any stale {@code session-*} directories inside {@code <scratch_root>} that do not match
     * the currently active session ({@code REQ-SAF-005}).
     */
    public void sweepOrphanedSessions() throws IOException {
        if (!Files.exists(scratchRoot)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(scratchRoot, "session-*")) {
            for (Path candidate : stream) {
                if (sessionRoot == null || !candidate.normalize().equals(sessionRoot)) {
                    ZeroHistoryConfigurationService.deleteRecursively(candidate);
                }
            }
        }
    }

    /** Allocates a new isolated {@link JobStagingWorkspace} for {@code jobId}. */
    public JobStagingWorkspace allocateJobWorkspace(String jobId, long totalInputBytes) throws IOException {
        Objects.requireNonNull(jobId, "jobId must not be null");
        Path jobRoot = sessionRoot.resolve("jobs").resolve("job-" + jobId);
        Path tmpDir = jobRoot.resolve("tmp");
        Path stagedDir = jobRoot.resolve("staged-output");
        GuardedStagingOutputSink sink = new GuardedStagingOutputSink(stagedDir, tmpDir, totalInputBytes, bombPolicy);
        return new JobStagingWorkspace(jobId, jobRoot, tmpDir, stagedDir, sink);
    }

    /**
     * Atomically commits a staged file to {@code targetDestinationFile} while strictly prohibiting
     * automatic silent overwrites ({@code REQ-SAF-003}, {@code Doc 7 Section 5.2}).
     *
     * @param stagedFile            artifact inside {@code job-<id>/staged-output/}
     * @param targetDestinationFile user-chosen target path
     * @param autoRenameOnCollision if {@code true}, renames colliding target to {@code "name (1).ext"} using {@code CREATE_NEW}
     * @param explicitOverwrite     if {@code true} (and {@code autoRenameOnCollision == false}), performs user-confirmed atomic overwrite
     * @return the final committed output {@link Path}
     */
    public Path commitStagedArtifact(
            Path stagedFile,
            Path targetDestinationFile,
            boolean autoRenameOnCollision,
            boolean explicitOverwrite
    ) throws IOException {
        Objects.requireNonNull(stagedFile, "stagedFile must not be null");
        Objects.requireNonNull(targetDestinationFile, "targetDestinationFile must not be null");
        if (!Files.exists(stagedFile)) {
            throw new IOException("Staged artifact does not exist: " + stagedFile);
        }

        Path normalizedDest = targetDestinationFile.toAbsolutePath().normalize();
        Files.createDirectories(normalizedDest.getParent());

        if (Files.exists(normalizedDest)) {
            if (autoRenameOnCollision) {
                normalizedDest = computeSafeAutoRenamePath(normalizedDest);
            } else if (!explicitOverwrite) {
                throw new IOException(
                        "REQ-SAF-003 COLLISION BLOCKED: Target file already exists ("
                                + normalizedDest.getFileName() + ") and neither auto-rename nor explicit confirmation was granted."
                );
            }
        }

        if (!Files.exists(normalizedDest)) {
            // Atomic creation via CREATE_NEW stream copy
            Files.copy(stagedFile, normalizedDest);
        } else {
            // User explicitly confirmed overwrite: stage to sibling .citcommit and ATOMIC_MOVE
            Path siblingTemp = normalizedDest.resolveSibling(normalizedDest.getFileName().toString() + ".citcommit");
            Files.copy(stagedFile, siblingTemp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(siblingTemp, normalizedDest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        return normalizedDest;
    }

    private static Path computeSafeAutoRenamePath(Path originalPath) {
        String fileName = originalPath.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        int counter = 1;
        while (true) {
            Path candidate = originalPath.resolveSibling(base + " (" + counter + ")" + ext);
            if (!Files.exists(candidate)) {
                return candidate;
            }
            counter++;
        }
    }

    /**
     * Restricts NTFS ACL on {@code directory} exclusively to the current Windows user SID
     * ({@code Doc 7 Section 5.1}).
     */
    private static void applyCurrentUserOnlyNtfsAcl(Path directory) {
        try {
            AclFileAttributeView aclView = Files.getFileAttributeView(directory, AclFileAttributeView.class);
            if (aclView != null) {
                UserPrincipal currentOwner = aclView.getOwner();
                AclEntry ownerFullControl = AclEntry.newBuilder()
                        .setType(AclEntryType.ALLOW)
                        .setPrincipal(currentOwner)
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                        .build();
                aclView.setAcl(List.of(ownerFullControl));
            }
        } catch (Exception ignored) {
            // Fallback gracefully if filesystem view does not support custom NTFS DACLs
        }
    }

    /** Wipes the entire {@code session-<uuid>} directory on application exit ({@code REQ-SAF-005}, {@code REQ-PRV-008}). */
    @Override
    public void close() throws IOException {
        ZeroHistoryConfigurationService.deleteRecursively(sessionRoot);
    }
}
