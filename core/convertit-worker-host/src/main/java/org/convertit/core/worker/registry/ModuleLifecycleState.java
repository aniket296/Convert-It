package org.convertit.core.worker.registry;

/**
 * Authoritative 8-state module lifecycle state machine ({@code Doc 4 Section 3}).
 */
public enum ModuleLifecycleState {
    DISCOVERED,
    VERIFIED,
    REJECTED,
    INSTALLED_INACTIVE,
    ACTIVATING,
    ACTIVE,
    FAULTED,
    DRAINING,
    UNINSTALLED
}
