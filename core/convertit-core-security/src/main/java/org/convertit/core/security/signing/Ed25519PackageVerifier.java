package org.convertit.core.security.signing;

import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Cryptographic Ed25519 (RFC 8032) {@code .citmod} Package & Catalogue Verifier and Packager
 * ({@code REQ-MOD-001}, {@code REQ-MOD-002}, {@code REQ-INS-004}, {@code Doc 4 Section 2}, {@code Doc 8 Section 4}).
 *
 * <p>Verification Pipeline:
 * <ol>
 *   <li>Checks {@link RevocationList} for revoked signing key IDs or revoked {@code moduleId@version}.</li>
 *   <li>Reads {@code META-INF/module-manifest.json}, {@code META-INF/contents.sha256}, and {@code META-INF/module.sig}.</li>
 *   <li>Verifies the detached <strong>Ed25519</strong> signature over {@code (module-manifest.json || "\n" || contents.sha256)}
 *       against the pinned release public key.</li>
 *   <li>Computes the live SHA-256 digest of every entry inside the {@code .citmod} ZIP archive and asserts an exact
 *       1:1 match with {@code META-INF/contents.sha256} (no missing entries, no extra unsigned entries, no modified bytes).</li>
 * </ol>
 */
public final class Ed25519PackageVerifier {

    public static final String MANIFEST_ENTRY = "META-INF/module-manifest.json";
    public static final String CHECKSUMS_ENTRY = "META-INF/contents.sha256";
    public static final String SIGNATURE_ENTRY = "META-INF/module.sig";

    /** Verified package metadata returned upon passing all 4 cryptographic gates. */
    public record VerifiedPackageReport(
            String moduleId,
            String version,
            String signingKeyId,
            String archiveSha256Hex,
            Map<String, String> verifiedEntryDigests
    ) {}

    private final Map<String, PublicKey> trustedPublicKeys = new LinkedHashMap<>();
    private RevocationList revocationList = RevocationList.empty();

    /** Creates an Ed25519 package verifier initialized with a primary pinned public key. */
    public Ed25519PackageVerifier(String keyId, PublicKey pinnedRootOrModulePublicKey) {
        registerTrustedPublicKey(keyId, pinnedRootOrModulePublicKey);
    }

    /** Registers a primary or rotated operational Ed25519 public key ({@code Doc 8 Section 4.2}). */
    public void registerTrustedPublicKey(String keyId, PublicKey publicKey) {
        Objects.requireNonNull(keyId, "keyId must not be null");
        Objects.requireNonNull(publicKey, "publicKey must not be null");
        trustedPublicKeys.put(keyId, publicKey);
    }

    /** Updates the active signed revocation list, rejecting any downgrade sequence number. */
    public void updateRevocationList(RevocationList updatedList) {
        Objects.requireNonNull(updatedList, "updatedList must not be null");
        if (updatedList.sequenceNumber() < this.revocationList.sequenceNumber()) {
            throw new SecurityGuardrailException(
                    "ERR_REVOCATION_REPLAY_DOWNGRADE",
                    "Rejected revocation list with older sequence number: " + updatedList.sequenceNumber()
            );
        }
        this.revocationList = updatedList;
    }

    /** Generates a new Ed25519 key pair using JDK 21 standard {@code KeyPairGenerator.getInstance("Ed25519")}. */
    public static KeyPair generateEd25519KeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("Ed25519");
            return kpg.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ed25519 unavailable in JDK runtime", e);
        }
    }

    /**
     * Packages and signs a deterministic {@code .citmod} archive for testing or build packaging.
     *
     * @param outputCitmodFile target {@code .citmod} file path
     * @param manifest         validated {@link ModuleManifest}
     * @param payloadEntries   relative entry path -> raw bytes (e.g. {@code "lib/mod.jar"}, {@code "docs/help-en.md"})
     * @param signingKeyId     operational signing key identifier
     * @param signingKey       Ed25519 private key
     */
    public static void createSignedCitmodArchive(
            Path outputCitmodFile,
            ModuleManifest manifest,
            Map<String, byte[]> payloadEntries,
            String signingKeyId,
            PrivateKey signingKey
    ) throws IOException {
        Objects.requireNonNull(outputCitmodFile, "outputCitmodFile must not be null");
        Objects.requireNonNull(manifest, "manifest must not be null");
        Objects.requireNonNull(payloadEntries, "payloadEntries must not be null");
        Objects.requireNonNull(signingKeyId, "signingKeyId must not be null");
        Objects.requireNonNull(signingKey, "signingKey must not be null");

        String manifestJson = serializeCanonicalManifestJson(manifest);
        Map<String, byte[]> sortedEntries = new TreeMap<>(payloadEntries);

        StringBuilder sha256Manifest = new StringBuilder();
        for (Map.Entry<String, byte[]> entry : sortedEntries.entrySet()) {
            String path = entry.getKey();
            if (path.startsWith("META-INF/")) {
                throw new IllegalArgumentException("Payload entries must not overwrite META-INF/: " + path);
            }
            String hex = sha256Hex(entry.getValue());
            sha256Manifest.append(hex).append(" *").append(path).append("\n");
        }
        String contentsSha256Text = sha256Manifest.toString();

        // Sign canonical bundle: keyId + "\n" + manifestJson + "\n" + contentsSha256Text
        byte[] signedMaterial = buildSignedMaterial(signingKeyId, manifestJson, contentsSha256Text);
        String base64Sig = signEd25519Base64(signedMaterial, signingKey);
        String sigFileText = "keyId=" + signingKeyId + "\nsignature=" + base64Sig + "\n";

        Files.createDirectories(outputCitmodFile.toAbsolutePath().normalize().getParent());
        try (OutputStream fos = Files.newOutputStream(
                outputCitmodFile,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE);
             ZipOutputStream zos = new ZipOutputStream(fos, StandardCharsets.UTF_8)) {

            writeZipEntry(zos, MANIFEST_ENTRY, manifestJson.getBytes(StandardCharsets.UTF_8));
            writeZipEntry(zos, CHECKSUMS_ENTRY, contentsSha256Text.getBytes(StandardCharsets.UTF_8));
            writeZipEntry(zos, SIGNATURE_ENTRY, sigFileText.getBytes(StandardCharsets.UTF_8));

            for (Map.Entry<String, byte[]> entry : sortedEntries.entrySet()) {
                writeZipEntry(zos, entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * Executes the complete 4-Stage Cryptographic Verification Pipeline on a {@code .citmod} file.
     *
     * @throws SecurityGuardrailException if the package is tampered with, unsigned, corrupted, or revoked
     */
    public VerifiedPackageReport verifyCitmodPackage(Path citmodFile) throws IOException {
        Objects.requireNonNull(citmodFile, "citmodFile must not be null");
        if (!Files.isRegularFile(citmodFile)) {
            throw new SecurityGuardrailException("ERR_PACKAGE_NOT_FOUND", "Package file does not exist: " + citmodFile);
        }

        String archiveSha256 = sha256Hex(Files.readAllBytes(citmodFile));
        String manifestJson = null;
        String contentsSha256Text = null;
        String sigFileText = null;
        Map<String, String> actualPayloadDigests = new TreeMap<>();

        try (InputStream fis = Files.newInputStream(citmodFile, StandardOpenOption.READ);
             ZipInputStream zis = new ZipInputStream(fis, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().replace('\\', '/');
                if (name.contains("..") || name.startsWith("/")) {
                    throw new SecurityGuardrailException("ERR_ZIP_SLIP_TRAVERSAL", "Malicious path in .citmod: " + name);
                }
                byte[] entryBytes = readBoundedEntryBytes(zis, 128 * 1024 * 1024);
                switch (name) {
                    case MANIFEST_ENTRY -> manifestJson = new String(entryBytes, StandardCharsets.UTF_8);
                    case CHECKSUMS_ENTRY -> contentsSha256Text = new String(entryBytes, StandardCharsets.UTF_8);
                    case SIGNATURE_ENTRY -> sigFileText = new String(entryBytes, StandardCharsets.UTF_8);
                    default -> actualPayloadDigests.put(name, sha256Hex(entryBytes));
                }
            }
        }

        if (manifestJson == null || contentsSha256Text == null || sigFileText == null) {
            throw new SecurityGuardrailException(
                    "ERR_PACKAGE_METADATA_MISSING",
                    ".citmod package is missing required META-INF/module-manifest.json, contents.sha256, or module.sig"
            );
        }

        // 1. Parse keyId and signature from META-INF/module.sig
        String keyId = extractProperty(sigFileText, "keyId");
        String signatureB64 = extractProperty(sigFileText, "signature");
        if (revocationList.isKeyRevoked(keyId)) {
            throw new SecurityGuardrailException(
                    "ERR_SIGNING_KEY_REVOKED",
                    "Signing key '" + keyId + "' has been revoked in the official revocation list."
            );
        }
        PublicKey trustedKey = trustedPublicKeys.get(keyId);
        if (trustedKey == null) {
            throw new SecurityGuardrailException(
                    "ERR_UNTRUSTED_SIGNING_KEY",
                    "Unknown or untrusted signing keyId: " + keyId
            );
        }

        // 2. Verify detached Ed25519 signature over (keyId + manifestJson + contentsSha256Text)
        byte[] signedMaterial = buildSignedMaterial(keyId, manifestJson, contentsSha256Text);
        if (!verifyEd25519Base64(signedMaterial, signatureB64, trustedKey)) {
            throw new SecurityGuardrailException(
                    "ERR_SIGNATURE_INVALID",
                    "Ed25519 cryptographic signature verification failed for " + citmodFile.getFileName()
            );
        }

        // 3. Extract moduleId & version from verified manifest and check module revocation list
        String moduleId = extractJsonStringField(manifestJson, "moduleId");
        String version = extractJsonStringField(manifestJson, "version");
        if (revocationList.isModuleVersionRevoked(moduleId, version)) {
            throw new SecurityGuardrailException(
                    "ERR_MODULE_VERSION_REVOKED",
                    "Module release " + moduleId + "@" + version + " has been revoked due to a security advisory."
            );
        }

        // 4. Verify every single payload entry's SHA-256 against contents.sha256 (1:1 exact match)
        Map<String, String> declaredDigests = parseContentsSha256(contentsSha256Text);
        if (!declaredDigests.equals(actualPayloadDigests)) {
            throw new SecurityGuardrailException(
                    "ERR_PAYLOAD_CHECKSUM_MISMATCH",
                    "Payload entry SHA-256 digests inside .citmod do not match signed META-INF/contents.sha256"
            );
        }

        return new VerifiedPackageReport(moduleId, version, keyId, archiveSha256, Map.copyOf(actualPayloadDigests));
    }

    private static byte[] buildSignedMaterial(String keyId, String manifestJson, String contentsSha256) {
        String combined = keyId + "\n" + manifestJson + "\n---\n" + contentsSha256;
        return combined.getBytes(StandardCharsets.UTF_8);
    }

    private static String signEd25519Base64(byte[] data, PrivateKey privateKey) {
        try {
            Signature sig = Signature.getInstance("Ed25519");
            sig.initSign(privateKey);
            sig.update(data);
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ed25519 signing failed", e);
        }
    }

    private static boolean verifyEd25519Base64(byte[] data, String base64Signature, PublicKey publicKey) {
        try {
            byte[] sigBytes = Base64.getDecoder().decode(base64Signature);
            Signature sig = Signature.getInstance("Ed25519");
            sig.initVerify(publicKey);
            sig.update(data);
            return sig.verify(sigBytes);
        } catch (Exception e) {
            return false;
        }
    }

    private static String serializeCanonicalManifestJson(ModuleManifest m) {
        return "{\n"
                + "  \"moduleId\": \"" + m.moduleId() + "\",\n"
                + "  \"kind\": \"" + m.kind().name() + "\",\n"
                + "  \"displayName\": \"" + m.displayName() + "\",\n"
                + "  \"version\": \"" + m.version() + "\",\n"
                + "  \"channel\": \"" + m.channel().name() + "\",\n"
                + "  \"license\": \"" + m.license() + "\",\n"
                + "  \"executionMode\": \"" + m.executionMode().name() + "\",\n"
                + "  \"entryPointClass\": \"" + m.entryPointClass() + "\",\n"
                + "  \"installSizeBytes\": " + m.installSizeBytes() + "\n"
                + "}";
    }

    private static Map<String, String> parseContentsSha256(String text) {
        Map<String, String> map = new TreeMap<>();
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            int idx = trimmed.indexOf(" *");
            if (idx <= 0) {
                throw new SecurityGuardrailException("ERR_MALFORMED_CHECKSUM_FILE", "Invalid contents.sha256 line");
            }
            String hash = trimmed.substring(0, idx).trim();
            String path = trimmed.substring(idx + 2).trim();
            map.put(path, hash);
        }
        return map;
    }

    private static String extractProperty(String text, String key) {
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(key + "=")) {
                return trimmed.substring((key + "=").length()).trim();
            }
        }
        throw new SecurityGuardrailException("ERR_MALFORMED_SIGNATURE_FILE", "Missing property: " + key);
    }

    private static String extractJsonStringField(String json, String fieldName) {
        String token = "\"" + fieldName + "\":";
        int idx = json.indexOf(token);
        if (idx < 0) {
            throw new SecurityGuardrailException("ERR_MANIFEST_FIELD_MISSING", "Missing field: " + fieldName);
        }
        int firstQuote = json.indexOf('"', idx + token.length());
        int secondQuote = json.indexOf('"', firstQuote + 1);
        if (firstQuote < 0 || secondQuote < 0) {
            throw new SecurityGuardrailException("ERR_MANIFEST_FIELD_MALFORMED", "Malformed field: " + fieldName);
        }
        return json.substring(firstQuote + 1, secondQuote);
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(1795900000000L); // Reproducible fixed timestamp
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }

    private static byte[] readBoundedEntryBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int r;
        while ((r = in.read(buf)) != -1) {
            total += r;
            if (total > maxBytes) {
                throw new SecurityGuardrailException("ERR_BOMB_SINGLE_ENTRY_SIZE_EXCEEDED", ".citmod entry too large");
            }
            out.write(buf, 0, r);
        }
        return out.toByteArray();
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
