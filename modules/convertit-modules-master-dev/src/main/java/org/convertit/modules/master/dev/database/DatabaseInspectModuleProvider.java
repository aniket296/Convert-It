package org.convertit.modules.master.dev.database;

import org.convertit.modules.master.dev.engines.StaticInspectionEngines;
import org.convertit.modules.master.dev.support.AbstractReportModuleProvider;
import org.convertit.modules.master.dev.support.ReportOperationHandler;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/** {@code org.convertit.mod.db.inspect}: read-only SQLite inspector ({@code REQ-DOM-007}). */
public final class DatabaseInspectModuleProvider extends AbstractReportModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.db.inspect";

    public DatabaseInspectModuleProvider() {
        super(MODULE_ID, formats(), operations());
    }

    private static List<FormatDescriptor> formats() {
        return List.of(new FormatDescriptor("fmt.db.sqlite", "SQLite 3 Database", "DATABASE",
                Set.of("sqlite", "sqlite3", "db"), Set.of("application/vnd.sqlite3"),
                List.of(new MagicSignature(0, "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII))), true));
    }

    private static List<OperationHandler> operations() {
        StaticInspectionEngines.SqliteInspector inspector = new StaticInspectionEngines.SqliteInspector();
        OperationDescriptor desc = new OperationDescriptor(
                "op.db.inspect_sqlite", MODULE_ID, "Inspect SQLite Database (Read-Only)",
                "Report SQLite header facts and stored schema without executing SQL, triggers, or extensions.",
                "cat.database", "subcat.database.inspect", List.of("sqlite", "database", "schema", "tables"),
                InputMultiplicity.MULTI_FILE_BATCH, true, true, false,
                List.of(new FormatSupportEntry("fmt.db.sqlite", "fmt.data.markdown", SupportLevel.READ_ONLY,
                        "Header and schema-text inspection only; row export, DuckDB, Parquet, DBF and Access are not yet implemented, "
                                + "and encrypted (SQLCipher) databases are reported as unsupported.")),
                List.of());
        return List.of(new ReportOperationHandler(desc, "-sqlite-report.md", (ctx, in) -> inspector.inspect(in)));
    }
}
