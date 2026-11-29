/**
 * Shared Dependency DAG Resolver, Disk-Space Gate, Journaled Atomic Transaction Engine,
 * and In-App Module Manager backend for Convert It ({@code Phase Impl-5.1 & Impl-5.2}).
 */
module org.convertit.packaging.resolver {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.core.security;
    requires transitive org.convertit.core.services;

    exports org.convertit.packaging.resolver.dag;
    exports org.convertit.packaging.resolver.disk;
    exports org.convertit.packaging.resolver.manager;
    exports org.convertit.packaging.resolver.transaction;
}
