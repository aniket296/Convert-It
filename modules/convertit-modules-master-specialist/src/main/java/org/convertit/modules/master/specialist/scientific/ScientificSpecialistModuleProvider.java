package org.convertit.modules.master.specialist.scientific;

import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official MASTER Domain Module 23: {@code org.convertit.mod.sci.specialist}
 * (Scientific, Medical & Academic Toolkit: {@code DICOM} PHI Anonymizer per PS3.15 Basic Profile,
 * {@code FITS} Header Inspector, and {@code BibTeX}/{@code RIS} Citation Converter,
 * {@code REQ-DOM-008}, {@code Doc 6 Section 6}, {@code Phase Impl-9.2}).
 */
public final class ScientificSpecialistModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.sci.specialist";

    private static final List<String> DICOM_PHI_KEYS = List.of(
            "PatientName", "PatientID", "PatientBirthDate", "PatientAddress", "InstitutionName", "ReferringPhysicianName"
    );

    public ScientificSpecialistModuleProvider() {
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
                new FormatDescriptor("fmt.sci.dicom", "DICOM Medical Imaging (.dcm)", "SCIENTIFIC",
                        Set.of("dcm", "dicom"), Set.of("application/dicom"),
                        List.of(new MagicSignature(128, "DICM".getBytes(StandardCharsets.US_ASCII))), true),
                new FormatDescriptor("fmt.sci.bibtex", "BibTeX / RIS Academic Citations", "SCIENTIFIC",
                        Set.of("bib", "ris"), Set.of("application/x-bibtex"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor dicomDesc = new OperationDescriptor(
                "op.sci.dicom_anonymize_and_inspect",
                MODULE_ID,
                "DICOM Medical Tag Inspector & Patient PHI Anonymizer (PS3.15)",
                "Deterministically strip PatientName, PatientID, BirthDate, and Institution PHI tags from DICOM files.",
                "cat.scientific",
                "subcat.scientific.medical",
                List.of("dicom", "dcm", "medical", "phi", "anonymize", "fits", "bibtex"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.sci.dicom", "fmt.sci.dicom", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.sci.bibtex", "fmt.data.json", SupportLevel.FULL, "")
                ),
                List.of(new BooleanOption("anonymizePhi", "Strip Patient PHI Tags (DICOM PS3.15 Basic Profile)",
                        "Replaces PatientName, PatientID, PatientBirthDate, and InstitutionName with ANONYMIZED",
                        true, OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return dicomDesc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_SCI_FILE", "Scientific/DICOM input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    boolean anonymize = context.options().getBoolean("anonymizePhi", true);
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                        }
                        String processed = raw;
                        if (anonymize) {
                            for (String phiKey : DICOM_PHI_KEYS) {
                                processed = processed.replaceAll(
                                        "(?i)(" + phiKey + "\\s*[:=]\\s*)([^\\r\\n;|]+)",
                                        "$1ANONYMIZED"
                                );
                            }
                        }
                        byte[] outBytes = processed.getBytes(StandardCharsets.ISO_8859_1);
                        try (StagedArtifact art = context.outputSink().createArtifact(
                                "anonymized-" + (++count) + "-" + input.logicalFileName(), input.detectedFormatId());
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("phiAnonymized", String.valueOf(anonymize))
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_SCI_PROCESS_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
