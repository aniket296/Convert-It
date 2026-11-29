/**
 * Phase Impl-8 MASTER Part 1 modules: {@code org.convertit.mod.binary.inspect},
 * {@code org.convertit.mod.db.inspect}, {@code org.convertit.mod.dev.utilities}, and
 * {@code org.convertit.mod.archive.diskimage}.
 *
 * <p>All inspectors are strictly static, read-only byte analysis ({@code REQ-SAF-007}): no inspected
 * file, script, binary, trigger, or embedded command is ever executed.
 */
module org.convertit.modules.master.dev {
    requires transitive org.convertit.sdk.api;

    exports org.convertit.modules.master.dev.engines;
    exports org.convertit.modules.master.dev.support;
    exports org.convertit.modules.master.dev.binary;
    exports org.convertit.modules.master.dev.database;
    exports org.convertit.modules.master.dev.devtools;
    exports org.convertit.modules.master.dev.diskimage;
}
