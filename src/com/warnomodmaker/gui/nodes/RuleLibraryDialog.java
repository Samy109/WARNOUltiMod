package com.warnomodmaker.gui.nodes;

import com.warnomodmaker.rules.RuleLibrary;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** The ready-made rules of one kind, in folders, with a search box. */
final class RuleLibraryDialog {
    private record Leaf(RuleLibrary.Entry entry) {
        @Override
        public String toString() {
            return entry.title();
        }
    }

    /** Returns the chosen entry, or null. {@code data} picks game data rules, otherwise match behaviour. */
    static RuleLibrary.Entry pick(Component parent, boolean data) {
        JTextField find = new JTextField();
        find.putClientProperty("JTextField.placeholderText",
            data ? "Search, e.g. tank price, artillery, range" : "Search, e.g. attack, air strike, flank");
        JTree tree = new JTree();
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        JTextArea about = new JTextArea(4, 30);
        about.setEditable(false);
        about.setLineWrap(true);
        about.setWrapStyleWord(true);

        Runnable fill = () -> {
            String[] words = find.getText().trim().toLowerCase().split("\\s+");
            DefaultMutableTreeNode root = new DefaultMutableTreeNode();
            Map<String, DefaultMutableTreeNode> folders = new LinkedHashMap<>();
            for (RuleLibrary.Entry entry : RuleLibrary.entries()) {
                String text = (entry.folder() + " " + entry.title()).toLowerCase();
                if (entry.isData() != data || !Arrays.stream(words).allMatch(text::contains)) continue;
                DefaultMutableTreeNode at = root;
                String path = "";
                // The first level only says which kind it is.
                String[] parts = entry.folder().split("/");
                for (int i = 1; i < parts.length; i++) {
                    path += "/" + parts[i];
                    DefaultMutableTreeNode folder = folders.get(path);
                    if (folder == null) {
                        folder = new DefaultMutableTreeNode(parts[i]);
                        at.add(folder);
                        folders.put(path, folder);
                    }
                    at = folder;
                }
                at.add(new DefaultMutableTreeNode(new Leaf(entry)));
            }
            tree.setModel(new DefaultTreeModel(root));
            if (words[0].isEmpty())
                for (int i = root.getChildCount() - 1; i >= 0; i--) tree.expandRow(i);
            else
                for (int row = 0; row < tree.getRowCount() && row < 200; row++) tree.expandRow(row);
        };
        find.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                fill.run();
            }

            public void removeUpdate(DocumentEvent e) {
                fill.run();
            }

            public void changedUpdate(DocumentEvent e) {
                fill.run();
            }
        });
        fill.run();
        tree.addTreeSelectionListener(e -> {
            RuleLibrary.Entry entry = chosen(tree);
            about.setText(entry == null ? "" : entry.description());
        });
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(find, BorderLayout.NORTH);
        panel.add(new JScrollPane(tree), BorderLayout.CENTER);
        panel.add(new JScrollPane(about), BorderLayout.SOUTH);
        panel.setPreferredSize(new Dimension(520, 520));
        Object[] buttons = {"Add", "Close"};
        while (JOptionPane.showOptionDialog(parent, panel, "Ready-made", JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[0]) == 0) {
            RuleLibrary.Entry entry = chosen(tree);
            if (entry != null) return entry;
        }
        return null;
    }

    private static RuleLibrary.Entry chosen(JTree tree) {
        TreePath path = tree.getSelectionPath();
        Object value = path == null ? null : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return value instanceof Leaf leaf ? leaf.entry() : null;
    }

    private RuleLibraryDialog() {
    }
}
