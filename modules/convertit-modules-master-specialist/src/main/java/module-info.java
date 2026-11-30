/**
 * Phase Impl-9 Specialist Toolkit ({@code MASTER} Part 2 + Opt-In {@code BETA} Modules).
 *
 * <p>Provides:
 * <ul>
 *   <li>{@code org.convertit.mod.cad.3d}: 3D Mesh ({@code STL}, {@code OBJ}, {@code PLY}) and 2D {@code DXF} inspector/converter.</li>
 *   <li>{@code org.convertit.mod.gis.geospatial}: Geospatial ({@code GeoJSON}, {@code KML}, {@code GPX}, {@code WKT}) converter.</li>
 *   <li>{@code org.convertit.mod.sci.specialist}: {@code DICOM} PHI Anonymizer (PS3.15), {@code FITS} header inspector, and {@code BibTeX}/{@code RIS} converter.</li>
 *   <li>{@code org.convertit.mod.recovery.carver}: Corrupt container repair & signature file carver ({@code PARTIAL_RECOVERY}).</li>
 *   <li>{@code org.convertit.mod.image.raw.heic} & {@code org.convertit.mod.office.legacy.ole}: Opt-In {@code BETA} modules.</li>
 * </ul>
 */
module org.convertit.modules.master.specialist {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.modules.master.dev;

    exports org.convertit.modules.master.specialist.cad;
    exports org.convertit.modules.master.specialist.gis;
    exports org.convertit.modules.master.specialist.scientific;
    exports org.convertit.modules.master.specialist.recovery;
    exports org.convertit.modules.master.specialist.beta;
}
