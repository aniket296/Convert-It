/**
 * Phase Impl-6 Practical MVP Toolkit ({@code BASIC} Installation Profile).
 *
 * <p>Provides:
 * <ul>
 *   <li>4 Shared Processing Engines: {@code org.convertit.engine.pdf}, {@code org.convertit.engine.office},
 *       {@code org.convertit.engine.crypto}, and {@code org.convertit.engine.archive.native}.</li>
 *   <li>6 Official BASIC Domain Modules: {@code org.convertit.mod.pdf.core}, {@code org.convertit.mod.office.word},
 *       {@code org.convertit.mod.office.sheet}, {@code org.convertit.mod.archive.extractor},
 *       {@code org.convertit.mod.data.tabular}, and {@code org.convertit.mod.crypto.hash}.</li>
 * </ul>
 */
module org.convertit.modules.basic {
    requires transitive org.convertit.sdk.api;
    requires java.xml;

    exports org.convertit.modules.basic.engines;
    exports org.convertit.modules.basic.pdf;
    exports org.convertit.modules.basic.office;
    exports org.convertit.modules.basic.archive;
    exports org.convertit.modules.basic.data;
    exports org.convertit.modules.basic.crypto;
}
