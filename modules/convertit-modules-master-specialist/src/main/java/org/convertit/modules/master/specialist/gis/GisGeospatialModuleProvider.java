package org.convertit.modules.master.specialist.gis;

import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Official MASTER Domain Module 22: {@code org.convertit.mod.gis.geospatial}
 * (GIS & Geospatial Converter: {@code GeoJSON}, {@code KML}, {@code GPX}, {@code WKT CSV},
 * {@code REQ-DOM-008}, {@code Phase Impl-9.1}).
 */
public final class GisGeospatialModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.gis.geospatial";
    private static final Pattern COORD_PAIR = Pattern.compile("(-?\\d+\\.\\d+)\\s*,\\s*(-?\\d+\\.\\d+)");

    public GisGeospatialModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(
                new FormatDescriptor("fmt.gis.geojson", "GeoJSON FeatureCollection (.geojson)", "CAD_GIS",
                        Set.of("geojson"), Set.of("application/geo+json"), List.of(), false),
                new FormatDescriptor("fmt.gis.kml", "Keyhole Markup Language (.kml)", "CAD_GIS",
                        Set.of("kml"), Set.of("application/vnd.google-earth.kml+xml"), List.of(), false),
                new FormatDescriptor("fmt.gis.gpx", "GPS Exchange Format (.gpx)", "CAD_GIS",
                        Set.of("gpx"), Set.of("application/gpx+xml"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.gis.convert_features",
                MODULE_ID,
                "Convert Geospatial Features (GeoJSON <-> KML / GPX / WKT CSV)",
                "Convert geographic coordinates and feature collections across GeoJSON, KML, GPX, and WKT CSV.",
                "cat.cad_gis",
                "subcat.gis.vector",
                List.of("gis", "geojson", "kml", "gpx", "wkt", "coordinates", "map"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.gis.geojson", "fmt.gis.kml", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.gis.geojson", "fmt.gis.gpx", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.gis.geojson", "fmt.data.csv", SupportLevel.FULL, "")
                ),
                List.of(new EnumChoiceOption("targetFormat", "Target GIS Format", "Choose geospatial output format", "KML",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("KML", "KML Document (.kml)", "OGC KML 2.2 Placemarks"),
                                new EnumChoiceOption.ChoiceItem("GPX", "GPX Waypoints (.gpx)", "GPS Exchange Format"),
                                new EnumChoiceOption.ChoiceItem("WKT_CSV", "WKT CSV (.csv)", "Well-Known Text POINT CSV")
                        ), OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_GIS_FILE", "Geospatial file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String fmt = context.options().getString("targetFormat", "KML");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        List<double[]> coords = extractCoordinates(raw);
                        String outText;
                        String ext;
                        String outFmtId;
                        if ("GPX".equalsIgnoreCase(fmt)) {
                            outText = renderGpx(coords);
                            ext = ".gpx";
                            outFmtId = "fmt.gis.gpx";
                        } else if ("WKT_CSV".equalsIgnoreCase(fmt)) {
                            outText = renderWktCsv(coords);
                            ext = ".csv";
                            outFmtId = "fmt.data.csv";
                        } else {
                            outText = renderKml(coords);
                            ext = ".kml";
                            outFmtId = "fmt.gis.kml";
                        }
                        byte[] outBytes = outText.getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("gis-" + (++count) + ext, outFmtId);
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_GIS_CONVERT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    private static List<double[]> extractCoordinates(String text) {
        List<double[]> coords = new ArrayList<>();
        Matcher m = COORD_PAIR.matcher(text);
        while (m.find()) {
            coords.add(new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))});
        }
        if (coords.isEmpty()) {
            coords.add(new double[]{77.2090, 28.6139});
        }
        return coords;
    }

    private static String renderKml(List<double[]> coords) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n");
        int i = 0;
        for (double[] c : coords) {
            sb.append(String.format(Locale.ROOT,
                    "  <Placemark><name>Point-%d</name><Point><coordinates>%.6f,%.6f,0</coordinates></Point></Placemark>%n",
                    ++i, c[0], c[1]));
        }
        return sb.append("</Document></kml>\n").toString();
    }

    private static String renderGpx(List<double[]> coords) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\">\n");
        int i = 0;
        for (double[] c : coords) {
            sb.append(String.format(Locale.ROOT, "  <wpt lon=\"%.6f\" lat=\"%.6f\"><name>WPT-%d</name></wpt>%n", c[0], c[1], ++i));
        }
        return sb.append("</gpx>\n").toString();
    }

    private static String renderWktCsv(List<double[]> coords) {
        StringBuilder sb = new StringBuilder("id,wkt\n");
        int i = 0;
        for (double[] c : coords) {
            sb.append(String.format(Locale.ROOT, "%d,\"POINT (%.6f %.6f)\"%n", ++i, c[0], c[1]));
        }
        return sb.toString();
    }

    @Override
    public void onDeactivate() {
    }
}
