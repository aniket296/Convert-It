/**
 * Native Windows Installer Bootstrapper ({@code ConvertItSetup.exe}), {@code jlink}/{@code jpackage}
 * runtime descriptor, Windows Explorer Shell Integration, and Default-Data-Preserving Uninstaller
 * ({@code Phase Impl-5.3 & Impl-5.4}, {@code Doc 5}, {@code Doc 9}).
 */
module org.convertit.packaging.installer {
    requires transitive java.desktop;
    requires transitive org.convertit.sdk.api;
    requires transitive org.convertit.core.security;
    requires transitive org.convertit.core.services;
    requires transitive org.convertit.packaging.resolver;

    exports org.convertit.packaging.installer.bootstrapper;
    exports org.convertit.packaging.installer.explorer;
    exports org.convertit.packaging.installer.ui;
    exports org.convertit.packaging.installer.uninstall;
}
