package com.warnomodmaker.gui.nodes;

import com.warnomodmaker.combine.Models.WarnoPaths;
import com.warnomodmaker.combine.WarnoLocator;
import com.warnomodmaker.gui.theme.WarnoTheme;
import com.warnomodmaker.nodes.ModLibrary;
import com.warnomodmaker.rules.DataModBuilder;
import com.warnomodmaker.rules.DataRule;
import com.warnomodmaker.rules.RuleLibrary;
import com.warnomodmaker.rules.RuleStore;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** The Behavior Editor: plain rules over the game's data, built into an ordinary WARNO mod. */
public final class BehaviorPanel extends JPanel {
    private record Item(Path file, String name, boolean enabled) {
    }

    private final RuleStore store;
    private final DefaultListModel<Item> model = new DefaultListModel<>();
    private final JList<Item> list = new JList<>(model);
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final RulePanel editor;
    private final JTextField warnoBox = new JTextField(34);
    private final JLabel status = new JLabel(" ");
    private final JButton addToGame = WarnoTheme.accentButton("Add to game", (char) 0);
    private final JButton removeFromGame = WarnoTheme.button("Remove from game", (char) 0);
    private boolean loading, busy;

    public BehaviorPanel() {
        this(new RuleStore());
    }

    public BehaviorPanel(RuleStore store) {
        super(new BorderLayout());
        this.store = store;
        setBackground(WarnoTheme.BACKGROUND);
        editor = new RulePanel(store, warnoBox::getText, () -> SwingUtilities.invokeLater(this::refresh));

        JLabel empty = new JLabel("<html><div style='text-align:center;width:340px'>Change what units and weapons cost, "
            + "how tough they are, how far they shoot.<br><br>Start with <b>New rule</b> or pick one from "
            + "<b>Ready-made</b>.</div></html>", SwingConstants.CENTER);
        cards.setOpaque(false);
        cards.add(empty, "empty");
        cards.add(editor, "rule");
        add(sidebar(), BorderLayout.WEST);
        add(cards, BorderLayout.CENTER);
        add(bottomBar(), BorderLayout.SOUTH);
    }

    private JComponent sidebar() {
        JPanel side = new JPanel(new BorderLayout(0, 8));
        side.setBackground(WarnoTheme.SIDEBAR);
        side.setBorder(WarnoTheme.pad(14, 14, 14, 14));
        side.setPreferredSize(new Dimension(290, 100));
        JPanel title = new JPanel(new GridLayout(0, 1));
        title.setOpaque(false);
        JLabel heading = new JLabel("Behavior Editor");
        heading.setFont(WarnoTheme.semibold(16));
        title.add(heading);
        title.add(WarnoTheme.caption("Units and weapons"));
        title.add(WarnoTheme.sectionLabel("Your rules (ticked ones go in)"));
        side.add(title, BorderLayout.NORTH);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, value, index, selected, focus) -> {
            JCheckBox box = new JCheckBox(value.name(), value.enabled());
            box.setOpaque(true);
            box.setBackground(selected ? l.getSelectionBackground() : l.getBackground());
            box.setForeground(selected ? l.getSelectionForeground() : l.getForeground());
            return box;
        });
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !loading && list.getSelectedValue() != null)
                show(list.getSelectedValue().file());
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index < 0 || e.getX() >= 28) return;
                try {
                    store.setEnabled(model.get(index).file(), !model.get(index).enabled());
                    refresh();
                } catch (IOException x) {
                    error(x.getMessage());
                }
            }
        });
        side.add(new JScrollPane(list), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(0, 2, 6, 6));
        buttons.setOpaque(false);
        buttons.add(button("New rule", () -> {
            DataRule rule = new DataRule();
            rule.name = "New rule";
            rule.conditions.add(new DataRule.Condition("tag", "is", "Char_Standard"));
            rule.changes.add(new DataRule.Change("multiply", "MaxPhysicalDamages", "1.5"));
            addRule(rule);
        }));
        buttons.add(button("Ready-made", () -> {
            RuleLibrary.Entry entry = RuleLibraryDialog.pick(this, true);
            if (entry != null) addRule(entry.data().get());
        }));
        buttons.add(button("Import", this::importRules));
        buttons.add(button("Export", this::exportRules));
        buttons.add(button("Delete", this::delete));
        side.add(buttons, BorderLayout.SOUTH);
        return side;
    }

    private static JButton button(String text, Runnable action) {
        JButton button = WarnoTheme.button(text, (char) 0);
        button.addActionListener(e -> action.run());
        return button;
    }

    private JComponent bottomBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(WarnoTheme.SIDEBAR);
        bar.setBorder(WarnoTheme.pad(10, 14, 10, 14));
        warnoBox.setEditable(false);
        JPanel left = new JPanel(new BorderLayout(8, 0));
        left.setOpaque(false);
        left.add(warnoBox, BorderLayout.CENTER);
        left.add(button("Folder...", this::chooseFolder), BorderLayout.EAST);
        bar.add(left, BorderLayout.WEST);
        bar.add(status, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        removeFromGame.addActionListener(e -> run(paths -> {
            DataModBuilder.switchOff(paths, this::tell);
            tell("Switched off. WARNO starts without these rules.");
        }));
        addToGame.setBackground(WarnoTheme.ACCENT);
        addToGame.setForeground(WarnoTheme.ACCENT_TEXT);
        addToGame.addActionListener(e -> addToGame());
        right.add(removeFromGame);
        right.add(addToGame);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    public void activate() {
        if (warnoBox.getText().isEmpty()) {
            WarnoPaths found = new WarnoLocator().locate();
            if (found != null) warnoBox.setText(found.warnoRoot.toString());
        }
        refresh();
        if (editor.current() == null && !model.isEmpty()) list.setSelectedIndex(0);
    }

    public boolean isBusy() {
        return busy;
    }

    public void shutdown() {
        editor.save();
    }

    private void refresh() {
        loading = true;
        Path selected = editor.current();
        model.clear();
        for (Path file : store.list()) {
            String name = file.getFileName().toString();
            try {
                name = store.load(file).name;
            } catch (IOException | IllegalArgumentException ignored) {
                // Listed by file name so it can still be deleted.
            }
            model.addElement(new Item(file, name, store.isEnabled(file)));
            if (file.equals(selected)) list.setSelectedIndex(model.size() - 1);
        }
        loading = false;
    }

    void show(Path file) {
        editor.open(file);
        cardLayout.show(cards, "rule");
    }

    private void addRule(DataRule rule) {
        try {
            editor.save();
            Path file = store.add(rule);
            show(file);
            refresh();
        } catch (IOException e) {
            error("Could not create the rule: " + e.getMessage());
        }
    }

    private void delete() {
        Item item = list.getSelectedValue();
        if (item == null || JOptionPane.showConfirmDialog(this, "Delete \"" + item.name() + "\"?", "Delete rule",
            JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            editor.close();
            store.delete(item.file());
            cardLayout.show(cards, "empty");
            refresh();
        } catch (IOException e) {
            error(e.getMessage());
        }
    }

    private void importRules() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Rules (*.zip, *.wmlrules)", "zip", "wmlrules"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            List<String> added = importFrom(chooser.getSelectedFile().toPath());
            refresh();
            if (added.isEmpty()) error("There are no rules in that file.");
            else status.setText("Imported " + String.join(", ", added) + ".");
        } catch (IOException | IllegalArgumentException e) {
            error("Could not import: " + e.getMessage());
        }
    }

    /** Takes a rule file, or the rules inside a zip. Other kinds of mod in the zip are left alone. */
    private List<String> importFrom(Path source) throws IOException {
        List<String> added = new ArrayList<>();
        List<byte[]> found = new ArrayList<>();
        com.warnomodmaker.nodes.Integrity.file(source);
        if (source.toString().toLowerCase().endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(source.toFile())) {
                for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                    if (!entry.getName().toLowerCase().endsWith(RuleStore.EXTENSION)) continue;
                    try (InputStream in = zip.getInputStream(entry)) {
                        found.add(in.readNBytes(1 << 20));
                    }
                }
            }
        } else {
            if (Files.size(source) > 1 << 20) throw new IOException("That file is too large to be a rule.");
            found.add(Files.readAllBytes(source));
        }
        for (byte[] bytes : found) {
            DataRule rule = DataRule.read(new String(bytes, StandardCharsets.UTF_8));
            store.add(rule);
            added.add(rule.name);
        }
        return added;
    }

    private void exportRules() {
        editor.save();
        List<Path> files = store.list().stream().filter(store::isEnabled).toList();
        if (files.isEmpty()) {
            error("Tick the rules you want to export.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.isDirectory()) chooser.setCurrentDirectory(downloads);
        chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), "My WARNO rules.zip"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path zip = chooser.getSelectedFile().toPath();
        if (!zip.getFileName().toString().toLowerCase().endsWith(".zip"))
            zip = zip.resolveSibling(zip.getFileName() + ".zip");
        if (Files.exists(zip) && JOptionPane.showConfirmDialog(this, "Replace " + zip.getFileName() + "?", "Export",
            JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Path file : files) {
                com.warnomodmaker.nodes.Integrity.file(file);
                out.putNextEntry(new ZipEntry(file.getFileName().toString()));
                Files.copy(file, out);
            }
            status.setText("Saved " + zip + " with " + files.size() + " rule(s).");
        } catch (IOException e) {
            error("Could not export: " + e.getMessage());
        }
    }

    private void chooseFolder() {
        JFileChooser chooser = new JFileChooser(warnoBox.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File folder = chooser.getSelectedFile();
        if (new File(folder, "WARNO.exe").isFile()) warnoBox.setText(folder.getAbsolutePath());
        else error("WARNO.exe is not in that folder.");
    }

    private void addToGame() {
        editor.save();
        List<DataRule> rules;
        try {
            rules = store.enabled();
        } catch (IOException | IllegalArgumentException e) {
            error("A rule could not be read: " + e.getMessage());
            return;
        }
        if (rules.isEmpty()) {
            error("Tick at least one rule.");
            return;
        }
        run(paths -> {
            DataModBuilder.build(paths, rules, this::tell);
            tell("Done. Start WARNO from Steam; the mod \"" + DataModBuilder.MOD_NAME + "\" is switched on.");
        });
    }

    private interface Work {
        void run(WarnoPaths paths) throws Exception;
    }

    private void tell(String message) {
        SwingUtilities.invokeLater(() -> status.setText(message));
    }

    private void run(Work work) {
        if (busy) return;
        if (warnoBox.getText().isEmpty()) {
            error("Choose the WARNO folder first.");
            return;
        }
        if (com.warnomodmaker.nodes.LoaderInstaller.isGameRunning()) {
            error("Close WARNO first.");
            return;
        }
        String warno = warnoBox.getText();
        busy = true;
        addToGame.setEnabled(false);
        removeFromGame.setEnabled(false);
        Thread thread = new Thread(() -> {
            try {
                work.run(new WarnoLocator().fromWarnoRoot(warno));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> error(e.getMessage()));
            } finally {
                SwingUtilities.invokeLater(() -> {
                    busy = false;
                    addToGame.setEnabled(true);
                    removeFromGame.setEnabled(true);
                });
            }
        }, "add-rules-to-game");
        thread.setDaemon(true);
        thread.start();
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Behavior Editor", JOptionPane.WARNING_MESSAGE);
    }
}
