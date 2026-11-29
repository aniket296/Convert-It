/**
 * Authoritative Core SDK API module for Convert It.
 *
 * <p>Exposes strictly versioned, UI-decoupled contracts for installable domain modules
 * ({@code org.convertit.mod.*}) and shared processing engines ({@code org.convertit.engine.*}).
 * Contains zero references to JavaFX UI classes, network clients, or printing APIs.
 */
module org.convertit.sdk.api {
    exports org.convertit.sdk.api;
    exports org.convertit.sdk.api.execution;
    exports org.convertit.sdk.api.format;
    exports org.convertit.sdk.api.io;
    exports org.convertit.sdk.api.manifest;
    exports org.convertit.sdk.api.operation;
    exports org.convertit.sdk.api.options;
    exports org.convertit.sdk.api.result;
    exports org.convertit.sdk.api.security;
}
