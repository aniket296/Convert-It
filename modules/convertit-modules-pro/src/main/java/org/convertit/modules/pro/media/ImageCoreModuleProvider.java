package org.convertit.modules.pro.media;

import org.convertit.modules.pro.engines.ProSharedEngines;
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
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official PRO Domain Module 11: {@code org.convertit.mod.image.core}
 * (Batch Image Converter, Resizer, SVG Rasterizer & EXIF/XMP Sanitizer, {@code REQ-DOM-005}, {@code Phase Impl-7.4}).
 */
public final class ImageCoreModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.image.core";

    private ProSharedEngines.ImageProcessingEngine imageEngine = new ProSharedEngines.DefaultImageProcessingEngine();

    public ImageCoreModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(ProSharedEngines.ImageProcessingEngine.class).ifPresent(e -> this.imageEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(
                new FormatDescriptor("fmt.image.png", "PNG Image", "MEDIA", Set.of("png"), Set.of("image/png"), List.of(), false),
                new FormatDescriptor("fmt.image.jpeg", "JPEG Image", "MEDIA", Set.of("jpg", "jpeg"), Set.of("image/jpeg"), List.of(), false),
                new FormatDescriptor("fmt.image.svg", "SVG Vector Image", "MEDIA", Set.of("svg"), Set.of("image/svg+xml"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.image.convert_sanitize",
                MODULE_ID,
                "Batch Convert, Resize & Strip EXIF Metadata (PNG / JPEG / BMP / GIF / SVG)",
                "Convert images between raster formats, resize dimensions, and strip all EXIF/GPS metadata.",
                "cat.media",
                "subcat.media.image",
                List.of("image", "png", "jpg", "jpeg", "bmp", "svg", "resize", "exif", "strip"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.image.png", "fmt.image.jpeg", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.image.jpeg", "fmt.image.png", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.image.svg", "fmt.image.png", SupportLevel.LIMITED,
                                "Embedded <script> tags and external network references inside SVG files are blocked for security.")
                ),
                List.of(
                        new EnumChoiceOption("targetFormat", "Target Image Format", "Output raster format", "png",
                                List.of(
                                        new EnumChoiceOption.ChoiceItem("png", "PNG (.png)", "Lossless raster"),
                                        new EnumChoiceOption.ChoiceItem("jpg", "JPEG (.jpg)", "Compressed photo"),
                                        new EnumChoiceOption.ChoiceItem("bmp", "BMP (.bmp)", "Uncompressed bitmap")
                                ), OptionVisibility.ESSENTIAL, Optional.empty()),
                        new IntRangeOption("maxDimensionPx", "Max Width/Height (px)", "Bounding box dimension",
                                1024, 16, 8192, 16, "px", OptionVisibility.ADVANCED, Optional.empty())
                )
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_IMAGE_FILE", "Image file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String fmt = context.options().getString("targetFormat", "png");
                    int maxDim = context.options().getInt("maxDimensionPx", 1024);
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        byte[] cleanBytes = imageEngine.convertAndResizeCleanImage(
                                raw, input.detectedFormatId(), fmt, maxDim
                        );
                        try (StagedArtifact art = context.outputSink().createArtifact("image-" + (++count) + "." + fmt, "fmt.image." + fmt);
                             OutputStream out = art.openOutputStream()) {
                            out.write(cleanBytes);
                            totalBytes += cleanBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("exifStripped", "true")
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_IMAGE_CONVERT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
