package com.warnomodmaker.gui.nodes;

import com.warnomodmaker.gui.theme.WarnoTheme;
import com.warnomodmaker.rules.DataModBuilder;
import com.warnomodmaker.rules.DataRule;
import com.warnomodmaker.rules.RuleStore;
import com.warnomodmaker.rules.SimpleRule;
import com.warnomodmaker.gui.components.UnitPictureCache;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/** One data rule as a block: which file, which objects, what changes. Saves as you edit. */
final class RulePanel extends JPanel {
    private final RuleStore store;
    private final Supplier<String> warnoFolder;
    private final Runnable renamed;
    private final JTextField name = new JTextField();
    private final JComboBox<String> file = new JComboBox<>(DataRule.FILES.toArray(String[]::new));
    private final DefaultTableModel where = new DefaultTableModel(new Object[]{"Look at", "It", "Value"}, 0);
    private final DefaultTableModel changes = new DefaultTableModel(new Object[]{"Change", "Value name", "By / to"}, 0);
    private final JTextArea preview = new JTextArea();
    private final JComboBox<SimpleRule.Target> which = new JComboBox<>();
    private final JComboBox<SimpleRule.Stat> stat = new JComboBox<>();
    private final JComboBox<String> way = new JComboBox<>(SimpleRule.WAYS.toArray(String[]::new));
    private final JTextField amount = new JTextField(6);
    private final DefaultListModel<DataRule.Edit> affected = new DefaultListModel<>();
    private final JPanel details = new JPanel();
    private final JCheckBox showDetails = new JCheckBox("Show details (game names, several conditions or changes)");
    private final JPanel simple = new JPanel(new GridBagLayout());
    private JTable whereTable, changeTable;
    private Path current;
    private boolean loading;

    RulePanel(RuleStore store, Supplier<String> warnoFolder, Runnable renamed) {
        super(new BorderLayout(0, 10));
        this.store = store;
        this.warnoFolder = warnoFolder;
        this.renamed = renamed;
        setBackground(WarnoTheme.BACKGROUND);
        setBorder(WarnoTheme.pad(14, 18, 14, 18));

        name.setFont(WarnoTheme.semibold(16));
        name.addActionListener(e -> save());
        name.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                save();
            }
        });
        add(name, BorderLayout.NORTH);

        JPanel blocks = new com.warnomodmaker.gui.theme.ScrollColumn();
        blocks.setLayout(new BoxLayout(blocks, BoxLayout.Y_AXIS));
        blocks.setOpaque(false);
        buildSimple();
        blocks.add(left(simple));
        showDetails.setOpaque(false);
        showDetails.addActionListener(e -> details.setVisible(showDetails.isSelected()));
        blocks.add(Box.createVerticalStrut(8));
        blocks.add(left(showDetails));
        details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));
        details.setOpaque(false);
        details.setVisible(false);
        blocks.add(left(details));
        file.setEditable(true);
        file.addActionListener(e -> save());
        file.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        details.add(heading("In this file"));
        details.add(left(file));

        JComboBox<String> field = new JComboBox<>(new String[]{"name", "tag", "text", "MaxPhysicalDamages",
            "MaxSpeedInKmph", "MaximumRangeGRU", "PhysicalDamages"});
        field.setEditable(true);
        whereTable = table(where, field, new JComboBox<>(DataRule.OPS.toArray(String[]::new)));
        details.add(heading("Which: everything where ALL of these are true"));
        details.add(left(scroll(whereTable, 110)));
        details.add(buttons(whereTable, where, new Object[]{"name", "contains", ""}));

        JComboBox<String> property = new JComboBox<>(new String[]{DataRule.PRICE, "MaxPhysicalDamages",
            "MaxSpeedInKmph", "UnitConcealmentBonus", "IdentifyBaseProbability", "ProductionTime", "FuelCapacity",
            "MaximumRangeGRU", "MaximumRangeHelicopterGRU", "MaximumRangeAirplaneGRU", "PhysicalDamages",
            "SuppressDamages", "AimingTime", "TimeBetweenTwoSalvos", "ShotsCountPerSalvo", "SupplyCost"});
        property.setEditable(true);
        changeTable = table(changes, new JComboBox<>(DataRule.CHANGES.toArray(String[]::new)), property);
        details.add(heading("Do"));
        details.add(left(scroll(changeTable, 100)));
        details.add(buttons(changeTable, changes, new Object[]{"multiply", "MaxPhysicalDamages", "1.5"}));

        JButton run = WarnoTheme.button("Show what this changes", (char) 0);
        run.setBackground(WarnoTheme.ACCENT);
        run.setForeground(WarnoTheme.ACCENT_TEXT);
        run.addActionListener(e -> preview(run));
        blocks.add(Box.createVerticalStrut(8));
        blocks.add(left(run));
        blocks.add(Box.createVerticalStrut(6));
        preview.setEditable(false);
        preview.setLineWrap(true);
        preview.setWrapStyleWord(true);
        preview.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        blocks.add(left(scroll(preview, 54)));
        blocks.add(Box.createVerticalStrut(6));
        JList<DataRule.Edit> list = new JList<>(affected);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected,
                                                          boolean focus) {
                super.getListCellRendererComponent(l, value, index, selected, focus);
                DataRule.Edit edit = (DataRule.Edit) value;
                setText(plainName(edit.object()) + "     " + edit.before() + "  \u2192  " + edit.after());
                setIcon(edit.object().startsWith("Descriptor_Unit_")
                    ? UnitPictureCache.icon(edit.object(), 84, 43, l::repaint) : null);
                setIconTextGap(12);
                return this;
            }
        });
        list.setFixedCellHeight(46);
        blocks.add(left(scroll(list, 330)));
        add(new JScrollPane(blocks, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER), BorderLayout.CENTER);

        where.addTableModelListener(e -> save());
        changes.addTableModelListener(e -> save());
    }

    private static String plainName(String object) {
        return object.replaceFirst("^Descriptor_Unit_|^Ammo_", "").replace('_', ' ');
    }

    private void buildSimple() {
        simple.setOpaque(false);
        simple.setBorder(WarnoTheme.pad(12, 0, 0, 0));
        SimpleRule.targets().forEach(which::addItem);
        which.addActionListener(e -> {
            if (loading || which.getSelectedItem() == null) return;
            fillStats(((SimpleRule.Target) which.getSelectedItem()).file());
            fromSimple();
        });
        stat.addActionListener(e -> fromSimple());
        way.addActionListener(e -> fromSimple());
        amount.addActionListener(e -> fromSimple());
        amount.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                fromSimple();
            }
        });
        row(0, "Which units or weapons", which);
        row(1, "What to change", stat);
        JPanel how = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        how.setOpaque(false);
        how.add(way);
        how.add(Box.createHorizontalStrut(8));
        how.add(amount);
        row(2, "How", how);
        simple.setMaximumSize(new Dimension(Integer.MAX_VALUE, 140));
    }

    private void row(int y, String label, JComponent field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y;
        c.insets = new Insets(0, 0, 8, 14);
        c.anchor = GridBagConstraints.WEST;
        simple.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        simple.add(field, c);
    }

    private void fillStats(String path) {
        boolean was = loading;
        loading = true;
        stat.removeAllItems();
        SimpleRule.stats(path).forEach(stat::addItem);
        loading = was;
    }

    /** Writes the three plain choices into the rule's tables, which stay the thing that is saved. */
    private void fromSimple() {
        if (loading || current == null) return;
        SimpleRule.Target target = (SimpleRule.Target) which.getSelectedItem();
        SimpleRule.Stat chosen = (SimpleRule.Stat) stat.getSelectedItem();
        if (target == null || chosen == null) return;
        DataRule.Change change;
        try {
            change = SimpleRule.change(chosen, (String) way.getSelectedItem(), amount.getText());
        } catch (NumberFormatException e) {
            preview.setText("Type a number.");
            return;
        }
        loading = true;
        file.setSelectedItem(target.file());
        where.setRowCount(0);
        for (DataRule.Condition c : target.conditions()) where.addRow(new Object[]{c.field(), c.op(), c.value()});
        changes.setRowCount(0);
        changes.addRow(new Object[]{change.op(), change.property(), change.value()});
        // A name nobody typed follows the choices.
        String title = target.label() + ": " + chosen.label().toLowerCase();
        if (name.getText().isBlank() || name.getText().equals("New rule")) name.setText(title);
        affected.clear();
        loading = false;
        save();
    }

    private void toSimple(DataRule rule) {
        SimpleRule.Target target = SimpleRule.targetOf(rule);
        SimpleRule.Stat chosen = SimpleRule.statOf(rule);
        String[] how = SimpleRule.amountOf(rule);
        boolean fits = target != null && chosen != null && how != null;
        simple.setVisible(fits);
        showDetails.setSelected(!fits);
        details.setVisible(!fits);
        if (!fits) return;
        which.setSelectedItem(target);
        fillStats(target.file());
        stat.setSelectedItem(chosen);
        way.setSelectedItem(how[0]);
        amount.setText(how[1]);
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(LEFT_ALIGNMENT);
        return c;
    }

    private static JComponent heading(String text) {
        JLabel label = new JLabel(text);
        label.setBorder(WarnoTheme.pad(10, 0, 4, 0));
        return left(label);
    }

    private static JScrollPane scroll(JComponent c, int height) {
        JScrollPane pane = new JScrollPane(c);
        pane.setPreferredSize(new Dimension(600, height));
        pane.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return pane;
    }

    private static JTable table(DefaultTableModel model, JComboBox<String> first, JComboBox<String> second) {
        JTable table = new JTable(model);
        table.setRowHeight(28);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.getColumnModel().getColumn(0).setCellEditor(new DefaultCellEditor(first));
        table.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(second));
        return table;
    }

    private JComponent buttons(JTable table, DefaultTableModel model, Object[] fresh) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
        row.setOpaque(false);
        JButton add = WarnoTheme.button("Add row", (char) 0);
        add.addActionListener(e -> model.addRow(fresh.clone()));
        JButton remove = WarnoTheme.button("Remove row", (char) 0);
        remove.addActionListener(e -> {
            if (table.isEditing()) table.getCellEditor().stopCellEditing();
            if (table.getSelectedRow() >= 0) model.removeRow(table.getSelectedRow());
        });
        row.add(add);
        row.add(Box.createHorizontalStrut(6));
        row.add(remove);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        return left(row);
    }

    Path current() {
        return current;
    }

    void open(Path path) {
        save();
        loading = true;
        try {
            DataRule rule = store.load(path);
            current = path;
            name.setText(rule.name);
            file.setSelectedItem(rule.file);
            where.setRowCount(0);
            for (DataRule.Condition c : rule.conditions) where.addRow(new Object[]{c.field(), c.op(), c.value()});
            changes.setRowCount(0);
            for (DataRule.Change c : rule.changes) changes.addRow(new Object[]{c.op(), c.property(), c.value()});
            toSimple(rule);
            affected.clear();
            preview.setText(rule.problem() == null ? rule.describe() : rule.problem());
        } catch (IOException | IllegalArgumentException e) {
            current = null;
            preview.setText("Could not open this rule: " + e.getMessage());
        } finally {
            loading = false;
        }
    }

    void close() {
        save();
        current = null;
    }

    private static String cell(DefaultTableModel model, int row, int column) {
        Object value = model.getValueAt(row, column);
        return value == null ? "" : value.toString().trim();
    }

    private DataRule rule() {
        DataRule rule = new DataRule();
        rule.name = name.getText().isBlank() ? "Data rule" : name.getText().trim();
        rule.file = String.valueOf(file.getSelectedItem());
        for (int i = 0; i < where.getRowCount(); i++)
            rule.conditions.add(new DataRule.Condition(cell(where, i, 0), cell(where, i, 1), cell(where, i, 2)));
        for (int i = 0; i < changes.getRowCount(); i++)
            rule.changes.add(new DataRule.Change(cell(changes, i, 0), cell(changes, i, 1), cell(changes, i, 2)));
        return rule;
    }

    void save() {
        if (loading || current == null) return;
        try {
            DataRule edited = rule();
            store.save(current, edited);
            preview.setText(edited.problem() == null ? edited.describe() : edited.problem());
            renamed.run();
        } catch (IOException e) {
            preview.setText("Could not save: " + e.getMessage());
        }
    }

    private void preview(JButton button) {
        if (whereTable.isEditing()) whereTable.getCellEditor().stopCellEditing();
        if (changeTable.isEditing()) changeTable.getCellEditor().stopCellEditing();
        DataRule rule = rule();
        if (rule.problem() != null) {
            preview.setText(rule.problem());
            return;
        }
        button.setEnabled(false);
        affected.clear();
        preview.setText("Reading the game's data...");
        Path warno = Path.of(warnoFolder.get());
        new SwingWorker<DataRule.Result, Void>() {
            @Override
            protected DataRule.Result doInBackground() throws Exception {
                return DataModBuilder.preview(warno, List.of(rule)).get(0);
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                try {
                    DataRule.Result result = get();
                    preview.setText(result.matched() + " matched, " + result.edits().size() + " values change."
                        + (result.skipped() > 0 ? " " + result.skipped() + " skipped (not numbers)." : ""));
                    affected.addAll(result.edits());
                } catch (Exception e) {
                    preview.setText("Preview failed: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
                }
            }
        }.execute();
    }
}
