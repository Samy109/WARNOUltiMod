package com.warnomodmaker.gui.nodes;

import com.warnomodmaker.combine.Models.WarnoPaths;
import com.warnomodmaker.gui.theme.RoundedPanel;
import com.warnomodmaker.gui.theme.WarnoTheme;
import com.warnomodmaker.nodes.GraphStore;
import com.warnomodmaker.nodes.GraphTemplates;
import com.warnomodmaker.nodes.LoaderInstaller;
import com.warnomodmaker.nodes.ModLibrary;
import com.warnomodmaker.nodes.EasyBuilder;
import com.warnomodmaker.combine.WarnoLocator;
import com.warnomodmaker.rules.RuleLibrary;
import com.warnomodmaker.rules.RuleStore;
import com.warnomodmaker.nodes.NodeCatalog;
import com.warnomodmaker.nodes.NodeCatalog.NodeType;
import com.warnomodmaker.nodes.NodeGraph;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Node Editor workspace: build WARNO behaviour mods by wiring nodes, then play with them. */
public final class NodesPanel extends JPanel {
    private static final char ICON_ADD = '', ICON_DELETE = '',
        ICON_UNDO = '', ICON_REDO = '', ICON_FIT = '', ICON_PLAY = '', ICON_LOG = '',
        ICON_FOLDER = '', ICON_NODES = '';

    private record Entry(Path file, String name, boolean enabled, int problems) {
    }

    private final GraphStore store;
    private final ModLibrary library = new ModLibrary();
    private final RuleStore ruleStore;
    private final LoaderInstaller installer = new LoaderInstaller().withMods(library);
    private final GraphCanvas canvas = new GraphCanvas();
    private final DefaultListModel<Entry> graphModel = new DefaultListModel<>();
    private final JList<Entry> graphList = new JList<>(graphModel);
    private final JTextField search = new JTextField();
    private final JTree palette = new JTree();
    private final JTextField nameBox = new JTextField();
    private final JLabel hint = WarnoTheme.caption(" ");
    private final JPanel inspector = column();
    private final JTextArea summary = WarnoTheme.wrappingCaption("");
    private final JPanel problems = column();
    private final JTextField warnoBox = new JTextField();
    private final JButton playButton = WarnoTheme.accentButton("Add to game", ICON_PLAY);
    private final JButton logButton = WarnoTheme.button("Game log", ICON_LOG);
    private final JLabel status = WarnoTheme.caption("");
    private final Timer saver = new Timer(400, e -> save());

    private Path current;
    private boolean loading;
    private boolean started;
    private volatile boolean playing;
    private volatile boolean cancelled;

    public NodesPanel() {
        this(new GraphStore());
    }

    public NodesPanel(GraphStore store) {
        super(new BorderLayout());
        this.store = store;
        this.ruleStore = new RuleStore(store.folder().resolveSibling("rules"));
        setBackground(WarnoTheme.BACKGROUND);
        saver.setRepeats(false);
        add(buildSidebar(), BorderLayout.WEST);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildInspector(), BorderLayout.EAST);
        add(buildPlayBar(), BorderLayout.SOUTH);
        canvas.setListeners(this::edited, this::showSelection, message -> hint.setText(message == null ? helpLine() : message));
        hint.setText(helpLine());
    }

    private static String helpLine() {
        return "Right-click: add node  ·  drag pin to pin: wire  ·  right-click a pin: unwire  ·  wheel: zoom  ·  F: fit  ·  Ctrl+Z: undo";
    }

    /** Called when the workspace is shown. */
    public void activate() {
        if (started) return;
        started = true;
        locate();
        refreshList(null);
        if (graphModel.isEmpty()) {
            SwingUtilities.invokeLater(() -> {
                showEasyBuilder();
                if (graphModel.isEmpty()) newGraph("My first graph", new NodeGraph());
            });
        } else graphList.setSelectedIndex(0);
        SwingUtilities.invokeLater(canvas::frameAll);
    }

    /** Pick a goal, answer a question or two, and get a working graph. */
    private void showEasyBuilder() {
        java.util.List<EasyBuilder.Recipe> recipes = EasyBuilder.recipes();
        JList<String> list = new JList<>(recipes.stream()
            .map(r -> r.title() + (r.experimental() ? "  (experimental)" : "")).toArray(String[]::new));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(30);
        JPanel right = new JPanel();
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        right.setBorder(WarnoTheme.pad(0, 14, 0, 0));
        java.util.List<java.util.function.IntSupplier> answers = new ArrayList<>();
        list.addListSelectionListener(e -> {
            EasyBuilder.Recipe recipe = recipes.get(Math.max(0, list.getSelectedIndex()));
            right.removeAll();
            answers.clear();
            JLabel about = new JLabel("<html><div style=\"width:260px\">" + recipe.description() + "</div></html>");
            about.setAlignmentX(Component.LEFT_ALIGNMENT);
            right.add(about);
            for (EasyBuilder.Option option : recipe.options()) {
                right.add(Box.createVerticalStrut(14));
                JLabel label = new JLabel(option.label());
                label.setAlignmentX(Component.LEFT_ALIGNMENT);
                right.add(label);
                right.add(Box.createVerticalStrut(4));
                JComponent field;
                if (option.choices().isEmpty()) {
                    JSpinner spinner = new JSpinner(
                        new SpinnerNumberModel(option.value(), option.min(), option.max(), 1));
                    answers.add(() -> (Integer) spinner.getValue());
                    field = spinner;
                } else {
                    JComboBox<String> box = new JComboBox<>(option.choices().toArray(String[]::new));
                    answers.add(box::getSelectedIndex);
                    field = box;
                }
                field.setAlignmentX(Component.LEFT_ALIGNMENT);
                field.setMaximumSize(new Dimension(240, 30));
                right.add(field);
            }
            right.add(Box.createVerticalGlue());
            right.revalidate();
            right.repaint();
        });
        list.setSelectedIndex(0);
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JLabel("What do you want to change?"), BorderLayout.NORTH);
        panel.add(new JScrollPane(list), BorderLayout.WEST);
        panel.add(right, BorderLayout.CENTER);
        panel.setPreferredSize(new Dimension(640, 320));
        Object[] buttons = {"Make this mod", "Cancel"};
        if (JOptionPane.showOptionDialog(this, panel, "Make a mod the easy way", JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[0]) != 0) return;
        EasyBuilder.Recipe recipe = recipes.get(Math.max(0, list.getSelectedIndex()));
        java.util.List<Integer> values = answers.stream().map(java.util.function.IntSupplier::getAsInt).toList();
        newGraph(recipe.title(), recipe.build().apply(values));
        SwingUtilities.invokeLater(canvas::frameAll);
        status.setText("Made \"" + recipe.title() + "\". It is ticked: press Add to game to try it.");
    }

    /** At start-up: take out a loader that an interrupted play session left in the game. */
    public void removeLeftoverLoader() {
        Thread thread = new Thread(() -> {
            try {
                if (installer.removeLeftover())
                    SwingUtilities.invokeLater(() -> status.setText("Removed the mod loader left from your last session."));
            } catch (IOException | RuntimeException e) {
                SwingUtilities.invokeLater(() ->
                    status.setText("Could not remove the mod loader left in WARNO: " + e.getMessage()));
            }
        }, "remove-leftover-loader");
        thread.setDaemon(true);
        thread.start();
    }

    public boolean isBusy() {
        return playing;
    }

    public void shutdown() {
        cancelled = true;
        if (saver.isRunning()) save();
    }

    // ───────────── Layout ─────────────

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    /** Wrapped text at the side panel's width, so it is never cut off. */
    private static JLabel paragraph(String text) {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        JLabel label = new JLabel("<html><body style='width:200px'>" + safe + "</body></html>");
        label.setFont(WarnoTheme.ui(12));
        label.setForeground(WarnoTheme.MUTED);
        return label;
    }

    private static void put(JPanel column, JComponent component, int gapAfter) {
        component.setAlignmentX(LEFT_ALIGNMENT);
        column.add(component);
        if (gapAfter > 0) column.add(Box.createVerticalStrut(gapAfter));
    }

    private JComponent buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 12));
        sidebar.setBackground(WarnoTheme.SIDEBAR);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 0, 1, WarnoTheme.BORDER), WarnoTheme.pad(18, 14, 10, 14)));
        sidebar.setPreferredSize(new Dimension(290, 10));

        JPanel top = column();
        JPanel brand = new JPanel(new BorderLayout(12, 0));
        brand.setOpaque(false);
        RoundedPanel mark = new RoundedPanel(new BorderLayout(), WarnoTheme.ACCENT_SOFT, WarnoTheme.ACCENT_SOFT_BORDER, 10);
        mark.setPreferredSize(new Dimension(40, 40));
        mark.add(WarnoTheme.icon(ICON_NODES, 18, WarnoTheme.ACCENT));
        brand.add(mark, BorderLayout.WEST);
        JPanel brandText = column();
        put(brandText, WarnoTheme.title("Node Editor", 19), 0);
        put(brandText, WarnoTheme.caption("Match behaviour: when, if, do"), 0);
        brand.add(brandText, BorderLayout.CENTER);
        put(top, brand, 16);

        put(top, WarnoTheme.sectionLabel("Your graphs (ticked ones are played)"), 6);
        graphList.setCellRenderer(new EntryRenderer());
        graphList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        graphList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !loading && graphList.getSelectedValue() != null)
                open(graphList.getSelectedValue().file());
        });
        graphList.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int index = graphList.locationToIndex(e.getPoint());
                Rectangle cell = index >= 0 ? graphList.getCellBounds(index, index) : null;
                if (cell != null && cell.contains(e.getPoint()) && e.getX() < 28) toggle(graphModel.get(index));
            }
        });
        JScrollPane graphs = new JScrollPane(graphList);
        graphs.setPreferredSize(new Dimension(260, 150));
        graphs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
        put(top, graphs, 6);

        JButton ready = WarnoTheme.button("Ready-made", (char) 0);
        ready.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        ready.addActionListener(e -> {
            RuleLibrary.Entry entry = RuleLibraryDialog.pick(this, false);
            if (entry == null) return;
            NodeGraph graph = entry.graph().get();
            newGraph(graph.name, graph);
            SwingUtilities.invokeLater(canvas::frameAll);
        });
        put(top, ready, 6);

        JButton easy = WarnoTheme.button("Easy builder", ICON_ADD);
        easy.addActionListener(e -> showEasyBuilder());
        easy.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        put(top, easy, 6);

        JPanel sharing = new JPanel(new GridLayout(1, 2, 6, 0));
        sharing.setOpaque(false);
        sharing.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        JButton bringIn = WarnoTheme.button("Import", (char) 0);
        bringIn.addActionListener(e -> importMod());
        JButton share = WarnoTheme.button("Export", (char) 0);
        share.addActionListener(e -> showImportMenu(share));
        sharing.add(bringIn);
        sharing.add(share);
        put(top, sharing, 6);

        JPanel buttons = new JPanel(new BorderLayout(6, 0));
        buttons.setOpaque(false);
        JPanel makers = new JPanel(new GridLayout(1, 2, 6, 0));
        makers.setOpaque(false);
        JButton create = WarnoTheme.button("New", ICON_ADD);
        create.addActionListener(e -> newGraph("New graph", new NodeGraph()));
        JButton template = WarnoTheme.button("Examples", (char) 0);
        template.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            GraphTemplates.all().forEach((label, builder) -> {
                JMenuItem item = new JMenuItem(label);
                item.addActionListener(a -> {
                    NodeGraph graph = builder.get();
                    newGraph(graph.name, graph);
                });
                menu.add(item);
            });
            menu.show(template, 0, template.getHeight());
        });
        JButton delete = WarnoTheme.iconButton(ICON_DELETE, "Delete this graph");
        delete.addActionListener(e -> deleteCurrent());
        makers.add(create);
        makers.add(template);
        buttons.add(makers, BorderLayout.CENTER);
        buttons.add(delete, BorderLayout.EAST);
        buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        put(top, buttons, 14);

        put(top, WarnoTheme.sectionLabel("Nodes (" + NodeCatalog.all().size() + ")"), 6);
        WarnoTheme.placeholder(search, "Search, e.g. attack, damage, variable");
        search.getDocument().addDocumentListener(new GraphCanvas.OnChange(this::fillPalette));
        everyNode.setOpaque(false);
        everyNode.addActionListener(e -> {
            fillPalette();
            canvas.setAdvanced(everyNode.isSelected());
        });
        search.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        put(top, search, 0);
        put(top, everyNode, 4);
        sidebar.add(top, BorderLayout.NORTH);

        palette.setRootVisible(false);
        palette.setShowsRootHandles(true);
        palette.setBackground(WarnoTheme.SIDEBAR);
        palette.setRowHeight(22);
        palette.setCellRenderer(new PaletteRenderer());
        ToolTipManager.sharedInstance().registerComponent(palette);
        palette.setDragEnabled(true);
        palette.setTransferHandler(new TransferHandler() {
            @Override
            public int getSourceActions(JComponent c) {
                return COPY;
            }

            @Override
            protected Transferable createTransferable(JComponent c) {
                NodeType type = selectedPaletteType();
                return type == null ? null : new StringSelection(type.id());
            }
        });
        palette.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                NodeType type = selectedPaletteType();
                if (e.getClickCount() == 2 && type != null) canvas.addCentered(type.id());
            }
        });
        fillPalette();
        JScrollPane tree = new JScrollPane(palette);
        tree.setBorder(BorderFactory.createEmptyBorder());
        sidebar.add(tree, BorderLayout.CENTER);
        return sidebar;
    }

    private NodeType selectedPaletteType() {
        TreePath path = palette.getSelectionPath();
        if (path == null) return null;
        Object value = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return value instanceof NodeType type ? type : null;
    }

    /** The nodes most mods need; the rest appear with "Show every node" or in a search. */
    private static final java.util.Set<String> COMMON = java.util.Set.of(
        "on_Mission_UpdateRunning", "on_Mission_Launch", "on_Mission_Initialize", "if_check", "if_mission", "cooldown",
        "do_once", "cancel_mission", "order_nearest_enemy", "do_flank", "repeat_mission", "log_text",
        "simple_more_attacks", "simple_wait_for", "simple_ban", "simple_damage", "simple_caution", "simple_command");

    private final JCheckBox everyNode = new JCheckBox("Show every node (advanced)");

    private void fillPalette() {
        String query = search.getText().trim();
        Map<String, DefaultMutableTreeNode> categories =
            everyNode.isSelected() || !query.isEmpty() ? new LinkedHashMap<>() : new java.util.TreeMap<>();
        for (NodeType type : NodeCatalog.all())
            if (GraphCanvas.matches(type, query)
                && (everyNode.isSelected() || !query.isEmpty() || COMMON.contains(type.id())))
                categories.computeIfAbsent(type.category(), DefaultMutableTreeNode::new).add(new DefaultMutableTreeNode(type));
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        categories.values().forEach(root::add);
        palette.setModel(new DefaultTreeModel(root));
        for (int i = 0; i < root.getChildCount(); i++) {
            DefaultMutableTreeNode category = (DefaultMutableTreeNode) root.getChildAt(i);
            if (!query.isEmpty() || !everyNode.isSelected() || category.toString().equals(NodeCatalog.RULES))
                palette.expandPath(new TreePath(category.getPath()));
        }
    }

    private JComponent buildCenter() {
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(WarnoTheme.BACKGROUND);
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(WarnoTheme.PANEL);
        bar.setBorder(WarnoTheme.pad(10, 16, 10, 12));
        nameBox.setFont(WarnoTheme.semibold(16));
        nameBox.addActionListener(e -> rename());
        nameBox.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                rename();
            }
        });
        bar.add(nameBox, BorderLayout.CENTER);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        tools.setOpaque(false);
        JButton undo = WarnoTheme.iconButton(ICON_UNDO, "Undo (Ctrl+Z)");
        undo.addActionListener(e -> canvas.undo());
        JButton redo = WarnoTheme.iconButton(ICON_REDO, "Redo (Ctrl+Y)");
        redo.addActionListener(e -> canvas.redo());
        JButton fit = WarnoTheme.iconButton(ICON_FIT, "Show the whole graph (F)");
        fit.addActionListener(e -> canvas.frameAll());
        tools.add(undo);
        tools.add(redo);
        tools.add(fit);
        bar.add(tools, BorderLayout.EAST);
        center.add(bar, BorderLayout.NORTH);
        center.add(canvas, BorderLayout.CENTER);
        hint.setBorder(WarnoTheme.pad(4, 16, 4, 16));
        center.add(hint, BorderLayout.SOUTH);
        return center;
    }

    private JComponent buildInspector() {
        JPanel content = column();
        content.setBorder(WarnoTheme.pad(18, 16, 16, 16));
        put(content, WarnoTheme.sectionLabel("What this graph does"), 8);
        put(content, summary, 18);
        put(content, WarnoTheme.sectionLabel("Check"), 8);
        put(content, problems, 18);
        put(content, WarnoTheme.sectionLabel("Selected node"), 8);
        put(content, inspector, 0);
        JPanel holder = new JPanel(new BorderLayout());
        holder.setBackground(WarnoTheme.PANEL);
        holder.add(content, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(holder);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, WarnoTheme.BORDER));
        scroll.setPreferredSize(new Dimension(310, 10));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private JComponent buildPlayBar() {
        JPanel bar = new JPanel(new BorderLayout(14, 0));
        bar.setBackground(WarnoTheme.PANEL);
        bar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, WarnoTheme.BORDER), WarnoTheme.pad(10, 14, 10, 14)));
        JPanel left = new JPanel(new BorderLayout(8, 0));
        left.setOpaque(false);
        warnoBox.setEditable(false);
        warnoBox.setColumns(34);
        left.add(warnoBox, BorderLayout.CENTER);
        JButton browse = WarnoTheme.iconButton(ICON_FOLDER, "Choose the WARNO folder");
        browse.addActionListener(e -> browse());
        left.add(browse, BorderLayout.EAST);
        bar.add(left, BorderLayout.WEST);
        status.setText("Single player only. Add to game, then start WARNO from Steam.");
        bar.add(status, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        logButton.addActionListener(e -> openLog());
        playButton.setBackground(WarnoTheme.ACCENT);
        playButton.addActionListener(e -> addToGame());
        right.add(logButton);
        JButton takeOut = WarnoTheme.button("Remove from game", (char) 0);
        takeOut.addActionListener(e -> removeFromGame());
        right.add(takeOut);
        right.add(playButton);
        bar.add(right, BorderLayout.EAST);
        if (!LoaderInstaller.loaderAvailable()) {
            playButton.setEnabled(false);
            status.setText("This copy of UltiMod was built without the mod loader files.");
        }
        return bar;
    }

    // ───────────── Graphs ─────────────

    private void refreshList(Path select) {
        loading = true;
        graphModel.clear();
        try {
            for (Path file : store.list()) {
                String name = file.getFileName().toString().replace(GraphStore.EXTENSION, "");
                int count = 1;
                try {
                    NodeGraph graph = store.load(file);
                    name = graph.name;
                    count = graph.problems().size();
                } catch (IOException | RuntimeException unreadable) {
                    // listed anyway, so it can be deleted
                }
                graphModel.addElement(new Entry(file, name, store.isEnabled(file), count));
            }
        } catch (IOException e) {
            error("Could not read your graphs: " + e.getMessage());
        }
        if (select != null)
            for (int i = 0; i < graphModel.size(); i++)
                if (graphModel.get(i).file().equals(select)) graphList.setSelectedIndex(i);
        loading = false;
    }

    private void newGraph(String name, NodeGraph graph) {
        if (saver.isRunning()) save();
        graph.name = name;
        Path file = store.fileFor(name);
        try {
            store.save(file, graph);
        } catch (IOException e) {
            error("Could not create the graph: " + e.getMessage());
            return;
        }
        refreshList(file);
        open(file);
    }

    private void open(Path file) {
        if (file.equals(current)) return;
        if (saver.isRunning()) save();
        try {
            NodeGraph graph = store.load(file);
            current = file;
            loading = true;
            nameBox.setText(graph.name);
            canvas.setGraph(graph);
            loading = false;
            showResults();
        } catch (IOException | RuntimeException e) {
            error("Could not open " + file.getFileName() + ": " + e.getMessage());
        }
    }

    private void rename() {
        String name = nameBox.getText().trim();
        if (loading || current == null || name.isEmpty() || name.equals(canvas.graph().name)) return;
        canvas.remember();
        canvas.graph().name = name;
        canvas.changed();
    }

    private void toggle(Entry entry) {
        try {
            store.setEnabled(entry.file(), !entry.enabled());
        } catch (IOException e) {
            error("Could not save that: " + e.getMessage());
        }
        refreshList(current);
    }

    private void deleteCurrent() {
        if (current == null) return;
        int choice = JOptionPane.showConfirmDialog(this, "Delete the graph \"" + canvas.graph().name + "\"?",
            "Delete graph", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) return;
        saver.stop();
        try {
            store.delete(current);
        } catch (IOException e) {
            error("Could not delete it: " + e.getMessage());
        }
        current = null;
        nameBox.setText("");
        canvas.setGraph(new NodeGraph());
        refreshList(null);
        if (!graphModel.isEmpty()) graphList.setSelectedIndex(0);
    }

    private void edited() {
        if (loading || current == null) return;
        if (!nameBox.getText().equals(canvas.graph().name)) nameBox.setText(canvas.graph().name);
        saver.restart();
        showResults();
    }

    private void save() {
        saver.stop();
        if (current == null) return;
        try {
            store.save(current, canvas.graph());
        } catch (IOException e) {
            error("Could not save: " + e.getMessage());
        }
        refreshList(current);
    }

    // ───────────── Inspector ─────────────

    private void showResults() {
        List<String> sentences = canvas.graph().describe();
        summary.setText(sentences.isEmpty() ? "Nothing yet." : "• " + String.join("\n\n• ", sentences));
        problems.removeAll();
        List<NodeGraph.Problem> found = canvas.graph().problems();
        if (found.isEmpty()) {
            JLabel ok = WarnoTheme.caption("Ready to play.");
            ok.setForeground(WarnoTheme.SUCCESS);
            put(problems, ok, 0);
        }
        for (NodeGraph.Problem problem : found.stream().limit(12).toList()) {
            JLabel line = paragraph(problem.message());
            line.setForeground(WarnoTheme.WARNING);
            if (problem.node() != 0) {
                line.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                line.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        canvas.reveal(problem.node());
                    }
                });
            }
            put(problems, line, 6);
        }
        problems.revalidate();
        problems.repaint();
    }

    private void showSelection() {
        inspector.removeAll();
        List<NodeGraph.Node> selected = canvas.selected();
        if (selected.size() != 1) {
            put(inspector, paragraph(selected.isEmpty()
                ? "Click a node to see what it does. Click a value on a node to change it."
                : selected.size() + " nodes selected."), 0);
        } else {
            NodeType type = selected.get(0).type;
            put(inspector, WarnoTheme.title(type.title(), 15), 4);
            put(inspector, WarnoTheme.caption(type.category()), 8);
            put(inspector, paragraph(type.help()), 10);
            if (!type.outputs().isEmpty() && type.kind() == NodeCatalog.Kind.EVENT) {
                List<String> gives = new ArrayList<>();
                type.outputs().forEach(p -> gives.add(p.label() + " (" + p.type().label + ")"));
                put(inspector, paragraph("Gives: " + String.join(", ", gives)), 0);
            }
        }
        inspector.revalidate();
        inspector.repaint();
    }

    // ───────────── Playing ─────────────

    private void locate() {
        new SwingWorker<WarnoPaths, Void>() {
            @Override
            protected WarnoPaths doInBackground() {
                return new WarnoLocator().locate();
            }

            @Override
            protected void done() {
                try {
                    WarnoPaths found = get();
                    if (found != null && warnoBox.getText().isEmpty()) warnoBox.setText(found.warnoRoot.toString());
                    else if (found == null) status.setText("WARNO was not found: choose its folder.");
                } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
                    status.setText("WARNO was not found: choose its folder.");
                }
            }
        }.execute();
    }

    private void browse() {
        JFileChooser chooser = new JFileChooser(warnoBox.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setDialogTitle("Choose the WARNO folder");
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File folder = chooser.getSelectedFile();
        if (new File(folder, "WARNO.exe").isFile()) warnoBox.setText(folder.getAbsolutePath());
        else error("That folder has no WARNO.exe.");
    }

    private void showImportMenu(JButton from) {
        JPopupMenu menu = new JPopupMenu();
        Entry current = graphList.getSelectedValue();
        JMenuItem one = new JMenuItem("Export this graph...");
        one.setEnabled(current != null);
        one.addActionListener(e -> export(current.name(), List.of(current.file()), List.of()));
        menu.add(one);
        JMenuItem ticked = new JMenuItem("Export everything ticked...");
        ticked.addActionListener(e -> {
                        List<Path> files = new ArrayList<>();
            for (int i = 0; i < graphModel.size(); i++)
                if (graphModel.get(i).enabled()) files.add(graphModel.get(i).file());
            if (files.isEmpty() && library.codeMods().isEmpty()) error("Tick at least one graph first.");
            else export("My WARNO mods", files, library.codeMods());
        });
        menu.add(ticked);
        for (Path dll : library.codeMods()) {
            JMenuItem send = new JMenuItem("Export code mod: " + ModLibrary.nameOf(dll) + "...");
            send.addActionListener(e -> export(ModLibrary.nameOf(dll), List.of(), List.of(dll)));
            menu.add(send);
        }
        menu.addSeparator();
        JMenuItem add = new JMenuItem("Import a shared mod (.zip, .dll, .wmlgraph or .wmlrules)...");
        add.addActionListener(e -> importMod());
        menu.add(add);
        for (Path dll : library.codeMods()) {
            JMenuItem remove = new JMenuItem("Remove code mod: " + ModLibrary.nameOf(dll));
            remove.addActionListener(e -> {
                try {
                    library.remove(dll);
                    status.setText("Removed " + ModLibrary.nameOf(dll) + ".");
                } catch (IOException x) {
                    error(x.getMessage());
                }
            });
            menu.add(remove);
        }
        menu.show(from, 0, from.getHeight());
    }

    private void export(String name, List<Path> graphFiles, List<Path> dlls) {
        if (saver.isRunning()) save();
        JFileChooser chooser = new JFileChooser();
        java.io.File downloads = new java.io.File(System.getProperty("user.home"), "Downloads");
        if (downloads.isDirectory()) chooser.setCurrentDirectory(downloads);
        chooser.setSelectedFile(new java.io.File(chooser.getCurrentDirectory(),
            name.replaceAll("[\\\\/:*?\"<>|]", "") + ".zip"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path zip = chooser.getSelectedFile().toPath();
        if (!zip.getFileName().toString().toLowerCase().endsWith(".zip"))
            zip = zip.resolveSibling(zip.getFileName() + ".zip");
        if (Files.exists(zip) && JOptionPane.showConfirmDialog(this, "Replace " + zip.getFileName() + "?", "Export",
            JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            library.export(zip, graphFiles, dlls);
            JOptionPane.showMessageDialog(this, "Saved " + zip + "\n\nSend that file to whoever should have it.",
                "Exported", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException x) {
            error("Could not export: " + x.getMessage());
        }
    }

    private void importMod() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
            "Mods (*.zip, *.dll, *.wmlgraph, *.wmlrules)", "zip", "dll", "wmlgraph", "wmlrules"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        try {
            if (ModLibrary.containsCode(file) && JOptionPane.showConfirmDialog(this,
                "This contains a code mod. It runs inside the game with the same access to your PC as you have.\n"
                    + "Only continue if you trust the person who made it.",
                "Import a code mod", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION)
                return;
            ModLibrary.Imported got = library.importFile(file, store, ruleStore);
                refreshList(current);
            if (got.isEmpty()) error("There was no mod in that file.");
            else JOptionPane.showMessageDialog(this,
                (got.codeMods().isEmpty() ? "" : "Code mods: " + String.join(", ", got.codeMods()) + "\n")
                    + (got.graphs().isEmpty() ? "" : "Graphs and rules: " + String.join(", ", got.graphs()) + "\n")
                    + "\nThey are used the next time you press Add to game.",
                "Imported", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException | RuntimeException x) {
            error("Could not import: " + x.getMessage());
        }
    }

    private void addToGame() {
        if (playing) return;
        if (saver.isRunning()) save();
        if (warnoBox.getText().isEmpty()) {
            error("Choose the WARNO folder first.");
            return;
        }
        List<Path> chosen = new ArrayList<>();
        List<String> unfinished = new ArrayList<>();
        for (int i = 0; i < graphModel.size(); i++) {
            Entry entry = graphModel.get(i);
            if (!entry.enabled()) continue;
            if (entry.problems() > 0) unfinished.add(entry.name());
            else chosen.add(entry.file());
        }
        if (!unfinished.isEmpty() && JOptionPane.showConfirmDialog(this,
            "These ticked graphs are unfinished and will be left out:\n  " + String.join("\n  ", unfinished) + "\n\nContinue?",
            "Unfinished graphs", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        if (chosen.isEmpty() && library.codeMods().isEmpty()) {
            error("Tick at least one finished graph.");
            return;
        }
        try {
            installer.addToGame(Path.of(warnoBox.getText()), chosen);
            status.setText("Added. Start WARNO from Steam. Single player only: remove before playing online.");
        } catch (IOException | RuntimeException e) {
            error(e.getMessage());
        }
    }

    private void removeFromGame() {
        if (warnoBox.getText().isEmpty()) {
            error("Choose the WARNO folder first.");
            return;
        }
        try {
            installer.uninstall(Path.of(warnoBox.getText()));
            status.setText("Removed. WARNO starts without behaviour mods.");
        } catch (IOException | RuntimeException e) {
            error(e.getMessage());
        }
    }

    private void openLog() {
        if (warnoBox.getText().isEmpty()) {
            error("Choose the WARNO folder first.");
            return;
        }
        Path log = Path.of(warnoBox.getText(), "wml", "wml.log");
        if (!Files.isRegularFile(log)) {
            error("There is no log yet. Add to game and play once first.");
            return;
        }
        try {
            JTextArea text = new JTextArea(String.join("\n", Files.readAllLines(log,
                java.nio.charset.StandardCharsets.ISO_8859_1).stream().filter(line -> !line.contains(" DEBUG ")).toList()));
            text.setEditable(false);
            text.setFont(WarnoTheme.mono(12));
            JScrollPane scroll = new JScrollPane(text);
            scroll.setPreferredSize(new Dimension(900, 520));
            JOptionPane.showMessageDialog(this, scroll, "Game log from the last run", JOptionPane.PLAIN_MESSAGE);
        } catch (IOException e) {
            error("Could not read the log: " + e.getMessage());
        }
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Node Editor", JOptionPane.WARNING_MESSAGE);
    }

    // ───────────── Renderers ─────────────

    private static final class EntryRenderer extends JCheckBox implements ListCellRenderer<Entry> {
        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> list, Entry entry, int index,
                                                      boolean selected, boolean focus) {
            setText(entry.name() + (entry.problems() > 0 ? "  (unfinished)" : ""));
            setSelected(entry.enabled());
            setOpaque(true);
            setBackground(selected ? WarnoTheme.SELECTION : list.getBackground());
            setForeground(entry.problems() > 0 ? WarnoTheme.WARNING : WarnoTheme.TEXT);
            setBorder(WarnoTheme.pad(3, 4, 3, 4));
            return this;
        }
    }

    private static final class PaletteRenderer extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded,
                                                      boolean leaf, int row, boolean focus) {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focus);
            Object content = ((DefaultMutableTreeNode) value).getUserObject();
            setBackgroundNonSelectionColor(WarnoTheme.SIDEBAR);
            if (content instanceof NodeType type) {
                setText(type.title());
                setIcon(new GraphCanvas.Swatch(GraphCanvas.accent(type)));
                setToolTipText("<html><body style='width:260px'>" + type.help() + "<br><i>Double-click or drag to add.</i></body></html>");
            } else {
                setIcon(null);
                setToolTipText(null);
                setFont(WarnoTheme.semibold(12));
                return this;
            }
            setFont(WarnoTheme.ui(12));
            return this;
        }
    }
}
