package org.convertit.modules.master.dev;

import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.modules.master.dev.binary.BinaryInspectModuleProvider;
import org.convertit.modules.master.dev.database.DatabaseInspectModuleProvider;
import org.convertit.modules.master.dev.devtools.DevUtilitiesModuleProvider;
import org.convertit.modules.master.dev.diskimage.DiskImageModuleProvider;
import org.convertit.packaging.installer.bootstrapper.OfficialCatalogueSeeder;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.test.harness.ModuleContractTestHarness;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Offline verification runner for Phase Impl-8 (MASTER Part 1). */
public final class PhaseImpl8SelfCheckRunner {

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("convertit-impl8-verify-");
        try {
            Path fx = root.resolve("fx");
            Files.createDirectories(fx);
            Path pe = fx.resolve("sample.exe");
            Files.write(pe, buildPe());
            Path elf = fx.resolve("sample.elf");
            Files.write(elf, buildElf());
            Path cls = fx.resolve("Sample.class");
            Files.write(cls, new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 65, 0, 0});
            Path db = fx.resolve("sample.db");
            Files.write(db, buildSqlite());
            Path iso = fx.resolve("sample.iso");
            Files.write(iso, buildIso());
            Path jwt = fx.resolve("token.txt");
            String h = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String p = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"123\"}".getBytes(StandardCharsets.UTF_8));
            Files.writeString(jwt, h + "." + p + ".sig", StandardCharsets.UTF_8);

            verifyContractHarness(fx, pe, db, jwt, iso);
            verifyEndToEnd(root.resolve("e2e"), fx, pe, elf, cls, db, iso, jwt);
            System.out.println("PHASE_IMPL_8_VERIFICATION_PASSED: Binary, Database, DevTools & DiskImage modules passed 7-Point Harness and static-analysis safety checks.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(root);
        }
    }

    private static void verifyContractHarness(Path fx, Path pe, Path db, Path jwt, Path iso) throws Exception {
        ModuleDependencyResolver resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);
        var cat = resolver.catalogueById();
        run(cat.get(BinaryInspectModuleProvider.MODULE_ID), new BinaryInspectModuleProvider(), pe, "fmt.binary.pe");
        run(cat.get(DatabaseInspectModuleProvider.MODULE_ID), new DatabaseInspectModuleProvider(), db, "fmt.db.sqlite");
        run(cat.get(DevUtilitiesModuleProvider.MODULE_ID), new DevUtilitiesModuleProvider(), jwt, "fmt.data.txt");
        run(cat.get(DiskImageModuleProvider.MODULE_ID), new DiskImageModuleProvider(), iso, "fmt.diskimage.iso");
    }

    private static void run(org.convertit.sdk.api.manifest.ModuleManifest m, ConvertItModuleProvider prov, Path fixture, String fmt)
            throws Exception {
        check(ModuleContractTestHarness.runAllSevenContractChecks(m, prov, fixture, fmt).allPassed(), m.moduleId() + " failed contract harness");
    }

    private static void verifyEndToEnd(Path dir, Path fx, Path pe, Path elf, Path cls, Path db, Path iso, Path jwt) throws Exception {
        Files.createDirectories(dir);
        try (StagingAndScratchService scratch = new StagingAndScratchService(dir.resolve("Scratch"), DecompressionBombPolicy.defaults());
             TransientCredentialService creds = new TransientCredentialService();
             JobOrchestratorService orch = new JobOrchestratorService(scratch, creds, AdaptiveResourceGovernor.withDefaults())) {

            BinaryInspectModuleProvider bin = new BinaryInspectModuleProvider();
            String peReport = runOp(orch, bin.registerOperations().get(0), pe, "fmt.binary.pe", OptionValues.empty());
            check(peReport.contains("x64") && peReport.contains("PE32+") && peReport.contains(".text") && peReport.contains(".data"), "PE report: " + peReport);
            check(peReport.contains("never executed"), "PE report must state static-only");
            check(runOp(orch, bin.registerOperations().get(0), elf, "fmt.binary.elf", OptionValues.empty()).contains("x86-64"), "ELF arch");
            check(runOp(orch, bin.registerOperations().get(0), cls, "fmt.binary.javaclass", OptionValues.empty()).contains("Java 21"), "class version");

            // Non-binary input -> clean Failure, no crash
            Path junk = fx.resolve("junk.bin");
            Files.writeString(junk, "this is not a binary at all", StandardCharsets.UTF_8);
            check(runOpResult(orch, bin.registerOperations().get(0), junk, "fmt.binary.pe", OptionValues.empty()) instanceof OperationResult.Failure,
                    "junk binary must yield Failure");

            // Hex view on a 6 MB sparse file at 5 MB offset (seekable, no full load)
            Path big = fx.resolve("big.bin");
            try (RandomAccessFile raf = new RandomAccessFile(big.toFile(), "rw")) {
                raf.setLength(6L * 1024 * 1024);
                raf.seek(5L * 1024 * 1024);
                raf.write(new byte[]{0x41, 0x42, 0x43, 0x44});
            }
            String hexReport = runOp(orch, bin.registerOperations().get(1), big, "fmt.binary.any",
                    new OptionValues(Map.of("startOffset", 5 * 1024 * 1024, "windowLength", 32)));
            check(hexReport.contains("41 42 43 44") && hexReport.contains("ABCD"), "hex window content");

            // SQLite: report, immutability, no journal/wal side files, bad magic fails
            String before = ZeroHistoryConfigurationService.sha256Hex(db);
            DatabaseInspectModuleProvider dbMod = new DatabaseInspectModuleProvider();
            String dbReport = runOp(orch, dbMod.registerOperations().get(0), db, "fmt.db.sqlite", OptionValues.empty());
            check(dbReport.contains("Page size: 4096") && dbReport.contains("users") && dbReport.contains("UTF-8"), "sqlite report: " + dbReport);
            check(dbReport.contains("trigger") && dbReport.contains("never executed"), "trigger warning");
            check(before.equals(ZeroHistoryConfigurationService.sha256Hex(db)), "sqlite file modified");
            try (var siblings = Files.list(fx)) {
                check(siblings.noneMatch(f -> f.getFileName().toString().endsWith("-wal") || f.getFileName().toString().endsWith("-journal")),
                        "inspection created sqlite side files");
            }
            Path fakeDb = fx.resolve("fake.db");
            Files.writeString(fakeDb, "NOT A SQLITE FILE ".repeat(20), StandardCharsets.UTF_8);
            check(runOpResult(orch, dbMod.registerOperations().get(0), fakeDb, "fmt.db.sqlite", OptionValues.empty()) instanceof OperationResult.Failure,
                    "fake sqlite must yield Failure");

            // Dev utilities
            DevUtilitiesModuleProvider dev = new DevUtilitiesModuleProvider();
            String jwtReport = runOp(orch, dev.registerOperations().get(0), jwt, "fmt.data.txt", OptionValues.empty());
            check(jwtReport.contains("\"sub\":\"123\"") && jwtReport.contains("NOT verified") && jwtReport.contains("alg: none"), "jwt report: " + jwtReport);
            Path b64 = fx.resolve("b64.txt");
            Files.writeString(b64, "Q29udmVydCBJdA==", StandardCharsets.UTF_8);
            check(runOp(orch, dev.registerOperations().get(0), b64, "fmt.data.txt", new OptionValues(Map.of("mode", "BASE64_DECODE"))).contains("Convert It"),
                    "base64 decode");

            // Disk image
            DiskImageModuleProvider disk = new DiskImageModuleProvider();
            String isoReport = runOp(orch, disk.registerOperations().get(0), iso, "fmt.diskimage.iso", OptionValues.empty());
            check(isoReport.contains("CONVERTIT_TEST") && isoReport.contains("README.TXT") && isoReport.contains("11 bytes") && isoReport.contains("[DIR]"),
                    "iso report: " + isoReport);
            check(runOpResult(orch, disk.registerOperations().get(0), junk, "fmt.binary.pe", OptionValues.empty()) instanceof OperationResult.Failure,
                    "junk disk image must yield Failure");
        }
    }

    private static OperationResult runOpResult(JobOrchestratorService orch, org.convertit.sdk.api.operation.OperationHandler op,
                                               Path file, String fmt, OptionValues opts) throws Exception {
        var handle = orch.submitJob(op, List.of(new ReadOnlyFileInputSource("i", file, fmt)), opts, Map.of());
        try (var session = handle.future().get(10, TimeUnit.SECONDS)) {
            return session.result();
        }
    }

    private static String runOp(JobOrchestratorService orch, org.convertit.sdk.api.operation.OperationHandler op,
                                Path file, String fmt, OptionValues opts) throws Exception {
        var handle = orch.submitJob(op, List.of(new ReadOnlyFileInputSource("i", file, fmt)), opts, Map.of());
        try (var session = handle.future().get(10, TimeUnit.SECONDS)) {
            check(session.result() instanceof OperationResult.Success, "expected Success for " + file.getFileName() + " but got " + session.result());
            return Files.readString(session.stagedArtifactPaths().get(0), StandardCharsets.UTF_8);
        }
    }

    private static byte[] buildPe() {
        ByteBuffer b = ByteBuffer.allocate(0x300).order(ByteOrder.LITTLE_ENDIAN);
        b.put(0, (byte) 'M').put(1, (byte) 'Z').putInt(0x3C, 0x80);
        b.put(0x80, (byte) 'P').put(0x81, (byte) 'E');
        b.putShort(0x84, (short) 0x8664).putShort(0x86, (short) 2).putShort(0x94, (short) 0xF0).putShort(0x98, (short) 0x20B);
        int sec = 0x80 + 24 + 0xF0;
        putAscii(b, sec, ".text");
        b.putInt(sec + 8, 4096).putInt(sec + 16, 4096);
        putAscii(b, sec + 40, ".data");
        b.putInt(sec + 48, 512).putInt(sec + 56, 512);
        putAscii(b, 0x250, "This program cannot be run in DOS mode");
        return b.array();
    }

    private static byte[] buildElf() {
        byte[] e = new byte[64];
        e[0] = 0x7F; e[1] = 'E'; e[2] = 'L'; e[3] = 'F'; e[4] = 2; e[5] = 1;
        e[18] = 0x3E;
        return e;
    }

    private static byte[] buildSqlite() {
        ByteBuffer b = ByteBuffer.allocate(8192).order(ByteOrder.BIG_ENDIAN);
        byte[] magic = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
        b.put(0, magic);
        b.putShort(16, (short) 4096).putInt(28, 2).putInt(56, 1);
        putAscii(b, 200, "CREATE TABLE users (id INTEGER PRIMARY KEY, name TEXT)");
        putAscii(b, 400, "CREATE TRIGGER trg_audit AFTER INSERT ON users BEGIN SELECT 1; END");
        return b.array();
    }

    private static byte[] buildIso() {
        int sector = 2048;
        byte[] iso = new byte[20 * sector];
        iso[16 * sector] = 1;
        putAscii(ByteBuffer.wrap(iso), 16 * sector + 1, "CD001");
        putAscii(ByteBuffer.wrap(iso), 16 * sector + 40, "CONVERTIT_TEST");
        // root directory record inside PVD at offset 156: LBA 18, length 2048
        writeRecord(iso, 16 * sector + 156, 18, 2048, 2, new byte[]{0});
        int off = 18 * sector;
        off += writeRecord(iso, off, 18, 2048, 2, new byte[]{0});
        off += writeRecord(iso, off, 18, 2048, 2, new byte[]{1});
        off += writeRecord(iso, off, 19, 11, 0, "README.TXT;1".getBytes(StandardCharsets.US_ASCII));
        writeRecord(iso, off, 19, 0, 2, "DOCS".getBytes(StandardCharsets.US_ASCII));
        return iso;
    }

    private static int writeRecord(byte[] buf, int off, int lba, int len, int flags, byte[] name) {
        int recLen = 33 + name.length + ((name.length % 2 == 0) ? 1 : 0);
        ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        buf[off] = (byte) recLen;
        b.putInt(off + 2, lba).putInt(off + 10, len);
        buf[off + 25] = (byte) flags;
        buf[off + 32] = (byte) name.length;
        System.arraycopy(name, 0, buf, off + 33, name.length);
        return recLen;
    }

    private static void putAscii(ByteBuffer b, int off, String s) {
        byte[] a = s.getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i < a.length; i++) {
            b.put(off + i, a[i]);
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("Verification failed: " + msg);
        }
    }
}
