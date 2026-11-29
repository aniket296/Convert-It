/**
 * Phase Impl-7 Expanded Productivity Toolkit ({@code PRO} Installation Profile).
 *
 * <p>Provides:
 * <ul>
 *   <li>3 Pro Shared Processing Engines: {@code org.convertit.engine.image},
 *       {@code org.convertit.engine.media.native}, and {@code org.convertit.engine.ocr.native}.</li>
 *   <li>10 Official PRO Domain Modules: {@code org.convertit.mod.pdf.security},
 *       {@code org.convertit.mod.ocr.tesseract}, {@code org.convertit.mod.office.present.ebook},
 *       {@code org.convertit.mod.data.structured}, {@code org.convertit.mod.image.core},
 *       {@code org.convertit.mod.media.converter}, {@code org.convertit.mod.diff.duplicate},
 *       {@code org.convertit.mod.crypto.vault}, {@code org.convertit.mod.search.metadata},
 *       and {@code org.convertit.mod.workflow.engine}.</li>
 * </ul>
 */
module org.convertit.modules.pro {
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.modules.basic;
    requires java.desktop;
    requires java.xml;

    exports org.convertit.modules.pro.engines;
    exports org.convertit.modules.pro.pdf;
    exports org.convertit.modules.pro.office;
    exports org.convertit.modules.pro.media;
    exports org.convertit.modules.pro.analysis;
}
