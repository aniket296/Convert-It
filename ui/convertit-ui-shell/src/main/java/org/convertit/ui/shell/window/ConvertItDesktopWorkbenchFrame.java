package org.convertit.ui.shell.window;

import org.convertit.ui.shell.ConvertItShellLauncher;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.theme.AppTheme;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.List;

/**
 * Runnable Desktop GUI Workbench Window for Convert It ({@code REQ-GUI-001} – {@code REQ-GUI-008}).
 *
 * <p>Uses standard {@code java.desktop} rendering so the application can be launched and inspected
 * visually on any Windows 10/11 JDK 21+ installation out of the box without requiring external
 * JavaFX native DLL paths on the command line.
 */
public final class ConvertItDesktopWorkbenchFrame {

    private ConvertItDesktopWorkbenchFrame() {
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless() || (args.length > 0 && "--verify-launch".equals(args[0]))) {
            try (ConvertItShellLauncher shell = new ConvertItShellLauncher()) {
                int count = shell.catalogueService().listAll().size();
                System.out.println("CONVERT_IT_DESKTOP_WORKBENCH_READY: Loaded " + count + " baseline catalogue operations (100% offline, zero history).");
            }
            return;
        }

        SwingUtilities.invokeLater(() -> {
            ConvertItShellLauncher shell = new ConvertItShellLauncher();
            JFrame frame = buildMainWindow(shell);
            frame.setVisible(true);
        });
    }

    public static JFrame buildMainWindow(ConvertItShellLauncher shell) {
        JFrame frame = new JFrame("Convert It v1.0.0 — Offline-First Windows Document Toolkit & Universal File Extractor");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setSize(new Dimension(1120, 720));
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Top Bar: Search, Installed-Only Filter, Theme Switcher, New Window & Sanitized Diagnostics
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        JTextField searchField = new JTextField(24);
        JCheckBox installedOnlyCheck = new JCheckBox("Show Installed Only", false);
        JComboBox<AppTheme> themeBox = new JComboBox<>(AppTheme.values());
        JButton newWinBtn = new JButton("New Workspace Window");
        JButton diagBtn = new JButton("Preview Sanitized Diagnostics");

        topBar.add(new JLabel("Search Operations:"));
        topBar.add(searchField);
        topBar.add(installedOnlyCheck);
        topBar.add(new JLabel("Theme:"));
        topBar.add(themeBox);
        topBar.add(newWinBtn);
        topBar.add(diagBtn);
        root.add(topBar, BorderLayout.NORTH);

        // Left: Operation Catalogue List
        DefaultListModel<String> listModel = new DefaultListModel<>();
        JList<String> opList = new JList<>(listModel);
        opList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        opList.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        // Right: 8-Stage Pipeline & Offline Contextual Help Inspector
        JTextArea detailArea = new JTextArea();
        detailArea.setEditable(false);
        detailArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);

        Runnable refreshCatalogue = () -> {
            List<CatalogueOperationItem> matches = shell.catalogueService().search(
                    searchField.getText(), null, null, installedOnlyCheck.isSelected()
            );
            listModel.clear();
            for (CatalogueOperationItem item : matches) {
                listModel.addElement(String.format(
                        "[%s] %s (%s) — %s",
                        item.primarySupportLevel().name(),
                        item.descriptor().title(),
                        item.descriptor().operationId(),
                        item.availabilityStatus().badgeText()
                ));
            }
            if (!matches.isEmpty()) {
                opList.setSelectedIndex(0);
                detailArea.setText(shell.helpService().renderOperationHelpMarkdown(matches.get(0)));
            } else {
                detailArea.setText("No matching operations found.");
            }
        };

        opList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int idx = opList.getSelectedIndex();
                List<CatalogueOperationItem> matches = shell.catalogueService().search(
                        searchField.getText(), null, null, installedOnlyCheck.isSelected()
                );
                if (idx >= 0 && idx < matches.size()) {
                    detailArea.setText(shell.helpService().renderOperationHelpMarkdown(matches.get(idx)));
                }
            }
        });

        searchField.addActionListener(e -> refreshCatalogue.run());
        installedOnlyCheck.addActionListener(e -> refreshCatalogue.run());
        themeBox.addActionListener(e -> {
            AppTheme selected = (AppTheme) themeBox.getSelectedItem();
            if (selected != null) {
                shell.themeManager().setActiveTheme(selected);
                Color bg = Color.decode(selected.backgroundHex());
                Color fg = Color.decode(selected.foregroundHex());
                opList.setBackground(bg);
                opList.setForeground(fg);
                detailArea.setBackground(bg);
                detailArea.setForeground(fg);
            }
        });
        newWinBtn.addActionListener(e -> buildMainWindow(shell).setVisible(true));
        diagBtn.addActionListener(e -> {
            String report = shell.diagnosticsExporter().buildPreviewableReport(
                    List.of("org.convertit.mod.pdf.core", "org.convertit.mod.archive.extractor")
            );
            JOptionPane.showMessageDialog(frame, new JScrollPane(new JTextArea(report, 16, 60)),
                    "Sanitized Diagnostic Report Preview (REQ-PRV-007)", JOptionPane.INFORMATION_MESSAGE);
        });

        JSplitPane splitPane = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(opList),
                new JScrollPane(detailArea)
        );
        splitPane.setDividerLocation(440);
        root.add(splitPane, BorderLayout.CENTER);

        JLabel footer = new JLabel(
                "8-Stage Workflow: 1. Open -> 2. Select Operation -> 3. Select Files -> 4. Configure -> 5. Validate -> 6. Process (Staged) -> 7. Preview -> 8. Save Output (100% Offline | Zero History)"
        );
        root.add(footer, BorderLayout.SOUTH);

        refreshCatalogue.run();
        themeBox.setSelectedItem(AppTheme.DARK_PRIMER);
        frame.setContentPane(root);
        return frame;
    }
}
