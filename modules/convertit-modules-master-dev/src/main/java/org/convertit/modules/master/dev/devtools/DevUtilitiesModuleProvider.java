package org.convertit.modules.master.dev.devtools;

import org.convertit.modules.master.dev.engines.StaticInspectionEngines;
import org.convertit.modules.master.dev.support.AbstractReportModuleProvider;
import org.convertit.modules.master.dev.support.ReportOperationHandler;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.OptionVisibility;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/** {@code org.convertit.mod.dev.utilities}: offline JWT / Base64 / hex developer tools. */
public final class DevUtilitiesModuleProvider extends AbstractReportModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.dev.utilities";

    public DevUtilitiesModuleProvider() {
        super(MODULE_ID, List.of(), operations());
    }

    private static List<OperationHandler> operations() {
        StaticInspectionEngines.DevUtilities util = new StaticInspectionEngines.DevUtilities();
        OperationDescriptor desc = new OperationDescriptor(
                "op.dev.text_codec_inspect", MODULE_ID, "Developer Text Tools (JWT Decode / Base64 / Hex)",
                "Decode a JWT's structure, or Base64/hex encode and decode text, fully offline.",
                "cat.dev", "subcat.dev.codec", List.of("jwt", "base64", "hex", "decode", "encode"),
                InputMultiplicity.MULTI_FILE_BATCH, true, true, false,
                List.of(new FormatSupportEntry("fmt.data.txt", "fmt.data.markdown", SupportLevel.LIMITED,
                        "JWT signatures are decoded but not verified; X.509 inspection, regex testing and code formatting are not yet implemented.")),
                List.of(new EnumChoiceOption("mode", "Tool", "Select the developer tool", "JWT",
                        List.of(new EnumChoiceOption.ChoiceItem("JWT", "JWT structure decode", "Header and payload, signature unverified"),
                                new EnumChoiceOption.ChoiceItem("BASE64_DECODE", "Base64 decode", "UTF-8 text"),
                                new EnumChoiceOption.ChoiceItem("BASE64_ENCODE", "Base64 encode", "UTF-8 text"),
                                new EnumChoiceOption.ChoiceItem("HEX_ENCODE", "Hex encode", "UTF-8 text")),
                        OptionVisibility.ESSENTIAL, Optional.empty())));
        return List.of(new ReportOperationHandler(desc, "-devtool.md", (ctx, in) -> {
            if (in.sizeBytes() > 1024 * 1024) {
                throw new IllegalArgumentException("ERR_INPUT_TOO_LARGE: developer text tools accept up to 1 MB.");
            }
            String text;
            try (InputStream s = in.openReadStream()) {
                text = new String(s.readAllBytes(), StandardCharsets.UTF_8);
            }
            String mode = ctx.options().getString("mode", "JWT");
            return switch (mode) {
                case "BASE64_DECODE" -> "# Base64 Decoded\n\n```\n" + util.base64Decode(text) + "\n```\n";
                case "BASE64_ENCODE" -> "# Base64 Encoded\n\n```\n" + util.base64Encode(text) + "\n```\n";
                case "HEX_ENCODE" -> "# Hex Encoded\n\n```\n" + util.hexEncode(text) + "\n```\n";
                default -> util.jwtReport(text);
            };
        }));
    }
}
