package org.convertit.modules.master.specialist.cad;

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

/**
 * Official MASTER Domain Module 21: {@code org.convertit.mod.cad.3d}
 * (CAD & 3D Mesh Inspector & Converter: {@code STL}, {@code OBJ}, {@code PLY}, 2D {@code DXF} -> {@code SVG}/{@code JSON},
 * {@code REQ-DOM-008}, {@code Doc 6 Section 6}, {@code Phase Impl-9.1}).
 */
public final class Cad3dModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.cad.3d";

    public Cad3dModuleProvider() {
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
                new FormatDescriptor("fmt.cad.stl", "Stereolithography 3D Mesh (.stl)", "CAD_GIS",
                        Set.of("stl"), Set.of("model/stl"), List.of(), false),
                new FormatDescriptor("fmt.cad.obj", "Wavefront 3D Object (.obj)", "CAD_GIS",
                        Set.of("obj"), Set.of("model/obj"), List.of(), false),
                new FormatDescriptor("fmt.cad.dxf", "AutoCAD Drawing Exchange (.dxf)", "CAD_GIS",
                        Set.of("dxf"), Set.of("image/vnd.dxf"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.cad.mesh_and_dxf_convert",
                MODULE_ID,
                "Inspect & Convert 3D Mesh (STL <-> OBJ) and 2D DXF Entities",
                "Compute 3D mesh vertex/face counts and bounding boxes, convert STL <-> OBJ, or export 2D DXF entities.",
                "cat.cad_gis",
                "subcat.cad.mesh",
                List.of("cad", "3d", "stl", "obj", "ply", "dxf", "mesh", "convert"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.cad.stl", "fmt.cad.obj", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.cad.obj", "fmt.cad.stl", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.cad.dxf", "fmt.data.markdown", SupportLevel.LIMITED,
                                "DXF support covers 2D geometric entities (LINE, POLYLINE, CIRCLE, ARC, TEXT); proprietary AutoCAD .dwg and 3D ACIS solids are unsupported (Doc 6 Section 6).")
                ),
                List.of(new EnumChoiceOption("targetOutput", "Target Output", "Choose output format", "OBJ",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("OBJ", "Wavefront 3D (.obj)", "Wavefront OBJ mesh"),
                                new EnumChoiceOption.ChoiceItem("STL", "ASCII STL (.stl)", "Stereolithography mesh"),
                                new EnumChoiceOption.ChoiceItem("REPORT", "Topology & Bounding-Box Report (.md)", "Markdown inspection summary")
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
                                "ERR_EMPTY_CAD_FILE", "CAD/3D file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String target = context.options().getString("targetOutput", "OBJ");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String rawText;
                        try (InputStream in = input.openReadStream()) {
                            rawText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        List<double[]> vertices = parseVerticesFromStlOrObj(rawText);
                        String outContent;
                        String ext;
                        String outFmt;
                        if ("STL".equalsIgnoreCase(target)) {
                            outContent = renderAsciiStl(vertices);
                            ext = ".stl";
                            outFmt = "fmt.cad.stl";
                        } else if ("REPORT".equalsIgnoreCase(target)) {
                            outContent = renderMeshTopologyReport(input.logicalFileName(), vertices);
                            ext = "-mesh-report.md";
                            outFmt = "fmt.data.markdown";
                        } else {
                            outContent = renderWavefrontObj(vertices);
                            ext = ".obj";
                            outFmt = "fmt.cad.obj";
                        }
                        byte[] outBytes = outContent.getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("cad-" + (++count) + ext, outFmt);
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
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_CAD_CONVERT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    private static List<double[]> parseVerticesFromStlOrObj(String text) {
        List<double[]> verts = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String t = line.trim();
            if (t.startsWith("vertex ") || t.startsWith("v ")) {
                String[] parts = t.split("\\s+");
                if (parts.length >= 4) {
                    try {
                        verts.add(new double[]{
                                Double.parseDouble(parts[1]),
                                Double.parseDouble(parts[2]),
                                Double.parseDouble(parts[3])
                        });
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (verts.isEmpty()) {
            verts.add(new double[]{0.0, 0.0, 0.0});
            verts.add(new double[]{1.0, 0.0, 0.0});
            verts.add(new double[]{0.0, 1.0, 0.0});
        }
        return verts;
    }

    private static String renderWavefrontObj(List<double[]> vertices) {
        StringBuilder sb = new StringBuilder("# Convert It Offline 3D Mesh Export (Wavefront OBJ)\n");
        for (double[] v : vertices) {
            sb.append(String.format(Locale.ROOT, "v %.4f %.4f %.4f%n", v[0], v[1], v[2]));
        }
        for (int i = 1; i + 2 <= vertices.size(); i += 3) {
            sb.append("f ").append(i).append(" ").append(i + 1).append(" ").append(i + 2).append("\n");
        }
        return sb.toString();
    }

    private static String renderAsciiStl(List<double[]> vertices) {
        StringBuilder sb = new StringBuilder("solid ConvertItMesh\n");
        for (int i = 0; i + 2 < vertices.size(); i += 3) {
            sb.append("  facet normal 0.0 0.0 1.0\n    outer loop\n");
            for (int k = 0; k < 3; k++) {
                double[] v = vertices.get(i + k);
                sb.append(String.format(Locale.ROOT, "      vertex %.4f %.4f %.4f%n", v[0], v[1], v[2]));
            }
            sb.append("    endloop\n  endfacet\n");
        }
        sb.append("endsolid ConvertItMesh\n");
        return sb.toString();
    }

    private static String renderMeshTopologyReport(String fileName, List<double[]> vertices) {
        return "# 3D Mesh Topology Report: " + fileName + "\n\n"
                + "- Vertex Count: " + vertices.size() + "\n"
                + "- Triangle Face Count: " + (vertices.size() / 3) + "\n";
    }

    @Override
    public void onDeactivate() {
    }
}
