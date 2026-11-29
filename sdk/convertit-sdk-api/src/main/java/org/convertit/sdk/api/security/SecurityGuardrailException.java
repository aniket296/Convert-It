package org.convertit.sdk.api.security;

/**
 * Thrown when an operation trips a mandatory file-safety or parser security guardrail
 * ({@code REQ-SAF-006}), such as Zip-Slip path traversal, symlink escape, decompression bomb ratio
 * violation, XML external entity (XXE) reference, or reserved Windows device name collision.
 */
public class SecurityGuardrailException extends RuntimeException {

    private final String guardrailCode;

    public SecurityGuardrailException(String guardrailCode, String message) {
        super(message);
        this.guardrailCode = guardrailCode == null ? "ERR_SECURITY_GUARDRAIL" : guardrailCode;
    }

    public SecurityGuardrailException(String guardrailCode, String message, Throwable cause) {
        super(message, cause);
        this.guardrailCode = guardrailCode == null ? "ERR_SECURITY_GUARDRAIL" : guardrailCode;
    }

    /** Returns the deterministic security guardrail code (e.g. {@code "ERR_ZIP_SLIP_TRAVERSAL"}). */
    public String guardrailCode() {
        return guardrailCode;
    }
}
