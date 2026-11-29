/**
 * Automated Module SDK Contract Testing Framework ({@code Phase Impl-4.4}, {@code REQ-MOD-005}, {@code Doc 4 Section 10.2}).
 *
 * <p>Provides {@code ModuleContractTestHarness} which verifies all 7 mandatory invariants on every
 * official Convert It module prior to catalogue publication.
 */
module org.convertit.sdk.test {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.core.services;

    exports org.convertit.sdk.test.harness;
}
