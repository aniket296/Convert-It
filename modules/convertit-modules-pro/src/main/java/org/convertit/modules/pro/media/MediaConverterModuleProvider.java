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
 * Official PRO Domain Module 12: {@code org.convertit.mod.media.converter}
 * (Audio & Video Transcoder, Remuxer, Audio/Subtitle Extractor, {@code REQ-DOM-005}, {@code Phase Impl-7.4}).
 */
public final class MediaConverterModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.media.converter";

    private ProSharedEngines.MediaTranscodeEngine mediaEngine = new ProSharedEngines.DefaultMediaTranscodeEngine();

    public MediaConverterModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(ProSharedEngines.MediaTranscodeEngine.class).ifPresent(e -> this.mediaEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(
                new FormatDescriptor("fmt.media.mp4", "MP4 / MKV Video Container", "MEDIA",
                        Set.of("mp4", "mkv", "mov", "webm"), Set.of("video/mp4"), List.of(), true),
                new FormatDescriptor("fmt.media.audio", "Audio Stream (MP3 / FLAC / WAV / OGG)", "MEDIA",
                        Set.of("mp3", "flac", "wav", "ogg"), Set.of("audio/mpeg", "audio/flac"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.media.remux_extract",
                MODULE_ID,
                "Remux Audio/Video Container & Extract Audio or Subtitles (MP4/MKV/FLAC/WAV/SRT)",
                "Remux unencrypted media containers or extract audio/subtitle streams via isolated worker.",
                "cat.media",
                "subcat.media.av",
                List.of("video", "audio", "mp4", "mkv", "mp3", "flac", "wav", "srt", "remux", "transcode"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.media.mp4", "fmt.media.audio", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.media.mp4", "fmt.media.drm", SupportLevel.UNSUPPORTED,
                                "DRM-protected media streams (Widevine, PlayReady, FairPlay) are explicitly unsupported.")
                ),
                List.of(new EnumChoiceOption("targetStream", "Target Output Container / Track",
                        "Choose target format", "WAV",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("WAV", "PCM Audio (.wav)", "Lossless audio track"),
                                new EnumChoiceOption.ChoiceItem("MKV", "Matroska Container (.mkv)", "Remuxed video"),
                                new EnumChoiceOption.ChoiceItem("SRT", "SubRip Subtitles (.srt)", "Extracted subtitle track")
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
                                "ERR_EMPTY_MEDIA_FILE", "Media file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String target = context.options().getString("targetStream", "WAV");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        byte[] outBytes = mediaEngine.extractOrRemuxStream(raw, target);
                        String ext = "." + target.toLowerCase();
                        try (StagedArtifact art = context.outputSink().createArtifact("media-" + (++count) + ext, "fmt.media.audio");
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_MEDIA_REMUX_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
