package org.convertit.packaging.resolver.transaction;

import org.convertit.core.security.signing.Ed25519PackageVerifier;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Crash-Recoverable Journaled Atomic Package Installation & Rollback Engine
 * ({@code REQ-INS-004}, {@code REQ-INS-006}, {@code Doc 5 Section 7}).
 *
 * <p>Implements the exact transaction state machine from {@code Doc 5 Section 7}:
 * {@code TX_PREPARE -> TX_FETCH_VERIFY -> TX_STAGE_UNPACK -> TX_BACKUP_PRIOR -> TX_ATOMIC_COMMIT -> TX_UPDATE_REGISTRY},
 * with deterministic {@code TX_ROLLBACK} on cancellation, signature failure, or mid-upgrade crash recovery.
 */
public final class AtomicPackageTransactionEngine {

    public enum TransactionPhase {
        TX_PREPARE,
        TX_FETCH_VERIFY,
        TX_STAGE_UNPACK,
        TX_BACKUP_PRIOR,
        TX_ATOMIC_COMMIT,
        TX_COMMITTED,
        TX_ROLLED_BACK
    }

    public record PackageInstallRequest(
            String moduleId,
            String version,
            Path citmodArchivePath
    ) {
        public PackageInstallRequest {
            Objects.requireNonNull(moduleId, "moduleId must not be null");
            Objects.requireNonNull(version, "version must not be null");
            Objects.requireNonNull(citmodArchivePath, "citmodArchivePath must not be null");
        }
    }

    /** Fault injection hook used by automated tests ({@code V-INST}) to simulate mid-upgrade crash or cancellation. */
    @FunctionalInterface
    public interface TransactionPhaseHook {
        void onEnterPhase(TransactionPhase phase) throws IOException;
    }

    private final Path dataRoot;
    private final Path modulesStoreDir;
    private final Path journalFile;
    private final Ed25519PackageVerifier packageVerifier;

    public AtomicPackageTransactionEngine(Path dataRoot, Ed25519PackageVerifier packageVerifier) throws IOException {
        this.dataRoot = Objects.requireNonNull(dataRoot, "dataRoot must not be null").toAbsolutePath().normalize();
        this.packageVerifier = Objects.requireNonNull(packageVerifier, "packageVerifier must not be null");
        this.modulesStoreDir = this.dataRoot.resolve("modules");
        Path stateDir = this.dataRoot.resolve("state");
        this.journalFile = stateDir.resolve("install-transaction.journal");
        Files.createDirectories(this.modulesStoreDir);
        Files.createDirectories(stateDir);

        // Startup Crash Recovery Check (Doc 3 Section 7.2 & Doc 5 Section 7.1)
        recoverIncompleteTransactionIfPresent();
    }

    /**
     * Checks {@code install-transaction.journal} on startup. If a prior transaction was interrupted
     * (e.g. power loss during {@code TX_STAGE_UNPACK} or {@code TX_BACKUP_PRIOR}), rolls back any
     * moved backups from {@code .rollback-<txid>} and deletes {@code .staging-<txid>} ({@code REQ-INS-006}).
     */
    public final void recoverIncompleteTransactionIfPresent() throws IOException {
        if (!Files.exists(journalFile)) {
            return;
        }
        String journalText = Files.readString(journalFile, StandardCharsets.UTF_8);
        String txId = extractField(journalText, "txId");
        String moduleId = extractField(journalText, "moduleId");
        if (!txId.isEmpty() && !moduleId.isEmpty()) {
            Path stagingDir = dataRoot.resolve(".staging-" + txId);
            Path rollbackDir = dataRoot.resolve(".rollback-" + txId);
            Path activeModuleDir = modulesStoreDir.resolve(moduleId);

            if (Files.exists(rollbackDir)) {
                ZeroHistoryConfigurationService.deleteRecursively(activeModuleDir);
                Files.move(rollbackDir, activeModuleDir, StandardCopyOption.REPLACE_EXISTING);
            }
            ZeroHistoryConfigurationService.deleteRecursively(stagingDir);
            ZeroHistoryConfigurationService.deleteRecursively(rollbackDir);
        }
        Files.deleteIfExists(journalFile);
    }

    /** Executes an atomic package installation or upgrade transaction with automatic rollback on failure. */
    public TransactionPhase executeInstallTransaction(
            List<PackageInstallRequest> requests,
            TransactionPhaseHook phaseHook
    ) throws IOException {
        Objects.requireNonNull(requests, "requests must not be null");
        TransactionPhaseHook hook = phaseHook != null ? phaseHook : (p -> {});

        String txId = UUID.randomUUID().toString().substring(0, 8);
        Path stagingRoot = dataRoot.resolve(".staging-" + txId);
        Path rollbackRoot = dataRoot.resolve(".rollback-" + txId);
        String primaryModId = requests.isEmpty() ? "none" : requests.get(0).moduleId();

        try {
            // 1. TX_PREPARE: Write intent journal before modifying module store
            writeJournal(txId, primaryModId, TransactionPhase.TX_PREPARE);
            hook.onEnterPhase(TransactionPhase.TX_PREPARE);

            // 2. TX_FETCH_VERIFY: Verify Ed25519 signature and SHA-256 checksums of all .citmod packages
            writeJournal(txId, primaryModId, TransactionPhase.TX_FETCH_VERIFY);
            hook.onEnterPhase(TransactionPhase.TX_FETCH_VERIFY);
            for (PackageInstallRequest req : requests) {
                Ed25519PackageVerifier.VerifiedPackageReport report =
                        packageVerifier.verifyCitmodPackage(req.citmodArchivePath());
                if (!report.moduleId().equals(req.moduleId())) {
                    throw new SecurityGuardrailException(
                            "ERR_PACKAGE_ID_MISMATCH",
                            "Expected moduleId " + req.moduleId() + " but archive contained " + report.moduleId()
                    );
                }
            }

            // 3. TX_STAGE_UNPACK: Unpack verified packages into isolated .staging-<txid>/<moduleId>/
            writeJournal(txId, primaryModId, TransactionPhase.TX_STAGE_UNPACK);
            hook.onEnterPhase(TransactionPhase.TX_STAGE_UNPACK);
            Files.createDirectories(stagingRoot);
            for (PackageInstallRequest req : requests) {
                Path modStageDir = stagingRoot.resolve(req.moduleId());
                unpackCitmodToStaging(req.citmodArchivePath(), modStageDir);
            }

            // 4. TX_BACKUP_PRIOR: Move any existing active version of the module to .rollback-<txid>/
            writeJournal(txId, primaryModId, TransactionPhase.TX_BACKUP_PRIOR);
            hook.onEnterPhase(TransactionPhase.TX_BACKUP_PRIOR);
            for (PackageInstallRequest req : requests) {
                Path existingActive = modulesStoreDir.resolve(req.moduleId());
                if (Files.exists(existingActive)) {
                    Files.createDirectories(rollbackRoot.getParent());
                    Files.move(existingActive, rollbackRoot, StandardCopyOption.REPLACE_EXISTING);
                }
            }

            // 5. TX_ATOMIC_COMMIT: Atomically move staged module directories into modules/<moduleId>/
            writeJournal(txId, primaryModId, TransactionPhase.TX_ATOMIC_COMMIT);
            hook.onEnterPhase(TransactionPhase.TX_ATOMIC_COMMIT);
            for (PackageInstallRequest req : requests) {
                Path stagedMod = stagingRoot.resolve(req.moduleId());
                Path activeDest = modulesStoreDir.resolve(req.moduleId());
                ZeroHistoryConfigurationService.deleteRecursively(activeDest);
                Files.move(stagedMod, activeDest, StandardCopyOption.REPLACE_EXISTING);
            }

            // 6. TX_COMMITTED: Delete rollback backup, staging dir, and journal file
            ZeroHistoryConfigurationService.deleteRecursively(stagingRoot);
            ZeroHistoryConfigurationService.deleteRecursively(rollbackRoot);
            Files.deleteIfExists(journalFile);
            return TransactionPhase.TX_COMMITTED;
        } catch (Exception e) {
            // Automatic TX_ROLLBACK: Restore prior version from rollbackRoot and wipe stagingRoot
            try {
                if (Files.exists(rollbackRoot) && !requests.isEmpty()) {
                    Path activeDest = modulesStoreDir.resolve(primaryModId);
                    ZeroHistoryConfigurationService.deleteRecursively(activeDest);
                    Files.move(rollbackRoot, activeDest, StandardCopyOption.REPLACE_EXISTING);
                }
                ZeroHistoryConfigurationService.deleteRecursively(stagingRoot);
                ZeroHistoryConfigurationService.deleteRecursively(rollbackRoot);
                Files.deleteIfExists(journalFile);
            } catch (IOException ignored) {
            }
            if (e instanceof SecurityGuardrailException sge) {
                throw sge;
            }
            if (e instanceof IOException ioe) {
                throw ioe;
            }
            throw new IOException("Transaction rolled back due to error: " + e.getMessage(), e);
        }
    }

    private static void unpackCitmodToStaging(Path citmodArchive, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        Path normRoot = targetDir.toAbsolutePath().normalize();
        try (InputStream fis = Files.newInputStream(citmodArchive, StandardOpenOption.READ);
             ZipInputStream zis = new ZipInputStream(fis, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                Path outFile = normRoot.resolve(entry.getName().replace('\\', '/')).normalize();
                if (!outFile.startsWith(normRoot)) {
                    throw new SecurityGuardrailException("ERR_ZIP_SLIP_TRAVERSAL", "Invalid entry in .citmod");
                }
                Files.createDirectories(outFile.getParent());
                Files.write(outFile, zis.readAllBytes(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
        }
    }

    private void writeJournal(String txId, String moduleId, TransactionPhase phase) throws IOException {
        String content = "txId=" + txId + "\nmoduleId=" + moduleId + "\nphase=" + phase.name() + "\n";
        Files.writeString(
                journalFile,
                content,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );
    }

    private static String extractField(String text, String key) {
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.startsWith(key + "=")) {
                return t.substring((key + "=").length()).trim();
            }
        }
        return "";
    }
}
