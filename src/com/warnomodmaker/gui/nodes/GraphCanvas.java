package com.warnomodmaker.gui.nodes;

import com.warnomodmaker.gui.theme.WarnoTheme;
import com.warnomodmaker.nodes.NodeCatalog;
import com.warnomodmaker.nodes.NodeCatalog.Kind;
import com.warnomodmaker.nodes.NodeCatalog.NodeType;
import com.warnomodmaker.nodes.NodeCatalog.Param;
import com.warnomodmaker.nodes.NodeCatalog.ParamKind;
import com.warnomodmaker.nodes.NodeCatalog.Port;
import com.warnomodmaker.nodes.NodeCatalog.PortType;
import com.warnomodmaker.nodes.NodeGraph;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The drawing board. White arrows carry execution (what happens next); coloured dots carry values. Drag the
 * background to move around, use the wheel to zoom, right-click to add a node, click a value to change it.
 */
public final class GraphCanvas extends JComponent {
    private static final int WIDTH = 236, HEADER = 28, ROW = 24, PIN = 6;

    private NodeGraph graph = new NodeGraph();
    private final Set<Integer> selection = new LinkedHashSet<>();
    private final Set<Integer> broken = new HashSet<>();
    private final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    private double zoom = 1, panX = 40, panY = 40;
    private Point lastScreen;
    private Point2D dragStart, wireEnd;
    private boolean panning, moving, moved;
    private Rectangle2D band;
    private Pin dragging;

    private Runnable onChange = () -> { };
    private Runnable onSelect = () -> { };
    private Consumer<String> onHint = hint -> { };

    private enum Side { EXEC_IN, EXEC_OUT, DATA_IN, DATA_OUT }

    private record Pin(int node, Side side, String name) {
        boolean isOutput() {
            return side == Side.EXEC_OUT || side == Side.DATA_OUT;
        }
    }

    public GraphCanvas() {
        setFocusable(true);
        setToolTipText("");
        Mouse mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        bind("DELETE", this::deleteSelection);
        bind("BACK_SPACE", this::deleteSelection);
        bind("control Z", this::undo);
        bind("control Y", this::redo);
        bind("control shift Z", this::redo);
        bind("control D", this::duplicateSelection);
        bind("control A", this::selectAll);
        bind("F", this::frameAll);
        setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(DataFlavor.stringFlavor);
            }

            @Override
            public boolean importData(TransferSupport support) {
                try {
                    String id = (String) support.getTransferable().getTransferData(DataFlavor.stringFlavor);
                    if (NodeCatalog.get(id) == null) return false;
                    addAt(id, toWorld(support.getDropLocation().getDropPoint()));
                    return true;
                } catch (java.awt.datatransfer.UnsupportedFlavorException | java.io.IOException e) {
                    return false;
                }
            }
        });
    }

    private void bind(String key, Runnable action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    public void setListeners(Runnable change, Runnable select, Consumer<String> hint) {
        onChange = change;
        onSelect = select;
        onHint = hint;
    }

    public NodeGraph graph() {
        return graph;
    }

    public void setGraph(NodeGraph graph) {
        this.graph = graph;
        selection.clear();
        undo.clear();
        redo.clear();
        refreshProblems();
        frameAll();
        onSelect.run();
    }

    public List<NodeGraph.Node> selected() {
        return selection.stream().map(graph::node).filter(n -> n != null).toList();
    }

    public void select(int id) {
        selection.clear();
        if (graph.node(id) != null) selection.add(id);
        repaint();
        onSelect.run();
    }

    /** Bring a node into view and select it. */
    public void reveal(int id) {
        NodeGraph.Node node = graph.node(id);
        if (node == null) return;
        panX = getWidth() / 2.0 - (node.x + WIDTH / 2.0) * zoom;
        panY = getHeight() / 2.0 - (node.y + height(node.type) / 2.0) * zoom;
        select(id);
    }

    // ───────────── Editing ─────────────

    /** Call before changing the graph, so the change can be undone. */
    public void remember() {
        String state = graph.write();
        if (!state.equals(undo.peek())) undo.push(state);
        while (undo.size() > 100) undo.removeLast();
        redo.clear();
    }

    /** Call after changing the graph. */
    public void changed() {
        selection.removeIf(id -> graph.node(id) == null);
        refreshProblems();
        repaint();
        onChange.run();
    }

    private void refreshProblems() {
        broken.clear();
        graph.problems().forEach(p -> broken.add(p.node()));
    }

    public NodeGraph.Node addAt(String typeId, Point2D world) {
        remember();
        NodeGraph.Node node = graph.add(typeId, world.getX(), world.getY());
        selection.clear();
        selection.add(node.id);
        changed();
        onSelect.run();
        return node;
    }

    /** Add in the middle of the view, stepping aside so nodes do not stack exactly. */
    public void addCentered(String typeId) {
        Point2D at = toWorld(new Point(getWidth() / 2, getHeight() / 2));
        double x = at.getX() - WIDTH / 2.0, y = at.getY() - HEADER;
        for (boolean taken = true; taken; ) {
            double testX = x, testY = y;
            taken = graph.nodes().stream().anyMatch(n -> Math.abs(n.x - testX) < 30 && Math.abs(n.y - testY) < 30);
            if (taken) {
                x += 34;
                y += 34;
            }
        }
        addAt(typeId, new Point2D.Double(x, y));
        requestFocusInWindow();
    }

    public void deleteSelection() {
        if (selection.isEmpty()) return;
        remember();
        new ArrayList<>(selection).forEach(graph::remove);
        selection.clear();
        changed();
        onSelect.run();
    }

    public void duplicateSelection() {
        if (selection.isEmpty()) return;
        remember();
        Map<Integer, Integer> copies = new HashMap<>();
        for (NodeGraph.Node node : selected()) {
            NodeGraph.Node copy = graph.add(node.type.id(), node.x + 40, node.y + 40);
            copy.values.clear();
            copy.values.putAll(node.values);
            copies.put(node.id, copy.id);
        }
        for (NodeGraph.Link link : graph.links())
            if (copies.containsKey(link.from()) && copies.containsKey(link.to()))
                graph.connect(copies.get(link.from()), link.output(), copies.get(link.to()), link.input());
        selection.clear();
        selection.addAll(copies.values());
        changed();
        onSelect.run();
    }

    private void selectAll() {
        graph.nodes().forEach(n -> selection.add(n.id));
        repaint();
        onSelect.run();
    }

    public void undo() {
        restore(undo, redo);
    }

    public void redo() {
        restore(redo, undo);
    }

    private void restore(Deque<String> from, Deque<String> to) {
        if (from.isEmpty()) return;
        to.push(graph.write());
        graph = NodeGraph.read(from.pop());
        changed();
        onSelect.run();
    }

    // ───────────── Geometry ─────────────
    // Left column: execution in, then inputs, then settings. Right column: execution outs, then outputs.

    private static int leftRows(NodeType type) {
        return (type.execIn() ? 1 : 0) + type.inputs().size() + type.params().size();
    }

    /** Data pins on the When nodes: shown for advanced work, or when a graph already uses them. */
    private static boolean showEventData;
    private boolean advanced;

    void setAdvanced(boolean on) {
        advanced = on;
        repaint();
    }

    private void updateEventData() {
        showEventData = advanced || graph.links().stream().anyMatch(link -> {
            NodeGraph.Node from = graph.node(link.from());
            return from != null && from.type.category().equals(NodeCatalog.WHEN)
                && from.type.outputs().stream().anyMatch(p -> p.name().equals(link.output()));
        });
    }

    private static java.util.List<NodeCatalog.Port> outputs(NodeType type) {
        return !showEventData && type.category().equals(NodeCatalog.WHEN) ? java.util.List.of() : type.outputs();
    }

    private static int rows(NodeType type) {
        return Math.max(1, Math.max(leftRows(type), type.execOut().size() + outputs(type).size()));
    }

    private static int height(NodeType type) {
        return HEADER + rows(type) * ROW + 8;
    }

    private static Rectangle2D bounds(NodeGraph.Node node) {
        return new Rectangle2D.Double(node.x, node.y, WIDTH, height(node.type));
    }

    private static double rowY(NodeGraph.Node node, int row) {
        return node.y + HEADER + 4 + row * ROW + ROW / 2.0;
    }

    private static Point2D pinPoint(NodeGraph.Node node, Side side, String name) {
        NodeType type = node.type;
        int row = 0;
        switch (side) {
            case EXEC_IN -> row = 0;
            case DATA_IN -> row = (type.execIn() ? 1 : 0) + Math.max(0, indexOf(type.inputs(), name));
            case EXEC_OUT -> row = Math.max(0, type.execOut().indexOf(name));
            case DATA_OUT -> row = type.execOut().size() + Math.max(0, indexOf(type.outputs(), name));
        }
        boolean left = side == Side.EXEC_IN || side == Side.DATA_IN;
        return new Point2D.Double(left ? node.x : node.x + WIDTH, rowY(node, row));
    }

    private static int indexOf(List<Port> ports, String name) {
        for (int i = 0; i < ports.size(); i++) if (ports.get(i).name().equals(name)) return i;
        return -1;
    }

    private static List<Pin> pins(NodeGraph.Node node) {
        List<Pin> pins = new ArrayList<>();
        if (node.type.execIn()) pins.add(new Pin(node.id, Side.EXEC_IN, NodeGraph.EXEC));
        node.type.inputs().forEach(p -> pins.add(new Pin(node.id, Side.DATA_IN, p.name())));
        node.type.execOut().forEach(o -> pins.add(new Pin(node.id, Side.EXEC_OUT, o)));
        outputs(node.type).forEach(p -> pins.add(new Pin(node.id, Side.DATA_OUT, p.name())));
        return pins;
    }

    /** The box showing a typed value: an unwired input, or one of the node's settings. */
    private static Rectangle2D inputBox(NodeGraph.Node node, int input) {
        Point2D p = pinPoint(node, Side.DATA_IN, node.type.inputs().get(input).name());
        return new Rectangle2D.Double(node.x + 84, p.getY() - 9, 74, 18);
    }

    private static Rectangle2D paramBox(NodeGraph.Node node, int param) {
        int row = (node.type.execIn() ? 1 : 0) + node.type.inputs().size() + param;
        double width = outputs(node.type).isEmpty() ? WIDTH - 20 : WIDTH - 60;
        return new Rectangle2D.Double(node.x + 10, rowY(node, row) - 9, width, 19);
    }

    private Point2D toWorld(Point screen) {
        return new Point2D.Double((screen.x - panX) / zoom, (screen.y - panY) / zoom);
    }

    public void frameAll() {
        List<NodeGraph.Node> nodes = graph.nodes();
        zoom = 1;
        panX = 40;
        panY = 40;
        if (!nodes.isEmpty() && getWidth() > 100) {
            Rectangle2D all = bounds(nodes.get(0));
            for (NodeGraph.Node node : nodes) all = all.createUnion(bounds(node));
            zoom = Math.max(0.4, Math.min(1, Math.min((getWidth() - 60) / all.getWidth(), (getHeight() - 60) / all.getHeight())));
            panX = getWidth() / 2.0 - all.getCenterX() * zoom;
            panY = getHeight() / 2.0 - all.getCenterY() * zoom;
        }
        repaint();
    }

    // ───────────── Painting ─────────────

    static Color color(PortType type) {
        return switch (type) {
            case NUMBER -> WarnoTheme.INFO;
            case BOOL -> WarnoTheme.CAUTION;
            case TEXT -> WarnoTheme.WARNING;
        };
    }

    static Color accent(NodeType type) {
        if (type.kind() == Kind.EVENT) return WarnoTheme.hex("#6E2F33");
        if (type.kind() == Kind.RULE) return WarnoTheme.hex("#3C5E2C");
        if (type.kind() == Kind.FLOW) return WarnoTheme.hex("#4A5161");
        if (type.kind() == Kind.ACTION)
            return type.category().equals(NodeCatalog.VARIABLES) ? WarnoTheme.hex("#4E3A63") : WarnoTheme.hex("#2E4668");
        if (type.category().equals(NodeCatalog.VARIABLES)) return WarnoTheme.hex("#4E3A63");
        if (type.category().equals(NodeCatalog.FACTS)) return WarnoTheme.hex("#24505A");
        return WarnoTheme.STRONG_BORDER;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        updateEventData();
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(WarnoTheme.BACKGROUND);
        g.fillRect(0, 0, getWidth(), getHeight());

        double step = 24 * zoom;
        if (step > 9) {
            g.setColor(WarnoTheme.BORDER);
            for (double x = ((panX % step) + step) % step; x < getWidth(); x += step)
                for (double y = ((panY % step) + step) % step; y < getHeight(); y += step)
                    g.fillRect((int) x, (int) y, 2, 2);
        }
        AffineTransform screen = g.getTransform();
        g.translate(panX, panY);
        g.scale(zoom, zoom);

        for (NodeGraph.Link link : graph.links()) {
            NodeGraph.Node from = graph.node(link.from()), to = graph.node(link.to());
            if (link.isExec())
                wire(g, pinPoint(from, Side.EXEC_OUT, link.output()), pinPoint(to, Side.EXEC_IN, NodeGraph.EXEC),
                    WarnoTheme.TEXT, 2.8f);
            else
                wire(g, pinPoint(from, Side.DATA_OUT, link.output()), pinPoint(to, Side.DATA_IN, link.input()),
                    color(from.type.output(link.output()).type()), 2f);
        }
        if (dragging != null && wireEnd != null) {
            NodeGraph.Node node = graph.node(dragging.node());
            Point2D start = pinPoint(node, dragging.side(), dragging.name());
            Color paint = switch (dragging.side()) {
                case EXEC_IN, EXEC_OUT -> WarnoTheme.TEXT;
                case DATA_IN -> color(node.type.input(dragging.name()).type());
                case DATA_OUT -> color(node.type.output(dragging.name()).type());
            };
            if (dragging.isOutput()) wire(g, start, wireEnd, paint, 2f);
            else wire(g, wireEnd, start, paint, 2f);
        }
        for (NodeGraph.Node node : graph.nodes()) paintNode(g, node);

        if (band != null) {
            g.setColor(new Color(WarnoTheme.ACCENT.getRed(), WarnoTheme.ACCENT.getGreen(), WarnoTheme.ACCENT.getBlue(), 40));
            g.fill(band);
            g.setColor(WarnoTheme.ACCENT);
            g.setStroke(new BasicStroke((float) (1 / zoom)));
            g.draw(band);
        }
        g.setTransform(screen);
        if (graph.nodes().isEmpty()) {
            String[] lines = {"Start with a red event (something happens) or a green rule (something changes).",
                "Right-click to add a node, or drag one in from the list on the left."};
            g.setColor(WarnoTheme.MUTED);
            g.setFont(WarnoTheme.ui(14));
            for (int i = 0; i < lines.length; i++)
                g.drawString(lines[i], (getWidth() - g.getFontMetrics().stringWidth(lines[i])) / 2, getHeight() / 2 + i * 24);
        }
        g.dispose();
    }

    private static void wire(Graphics2D g, Point2D a, Point2D b, Color color, float width) {
        double bend = Math.max(40, Math.min(160, Math.abs(b.getX() - a.getX()) / 2 + Math.abs(b.getY() - a.getY()) / 6));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color);
        g.draw(new CubicCurve2D.Double(a.getX(), a.getY(), a.getX() + bend, a.getY(),
            b.getX() - bend, b.getY(), b.getX(), b.getY()));
    }

    private void paintNode(Graphics2D g, NodeGraph.Node node) {
        NodeType type = node.type;
        Rectangle2D r = bounds(node);
        RoundRectangle2D box = new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 12, 12);
        g.setColor(new Color(0, 0, 0, 90));
        g.fill(new RoundRectangle2D.Double(r.getX() + 2, r.getY() + 4, r.getWidth(), r.getHeight(), 12, 12));
        g.setColor(WarnoTheme.RAISED);
        g.fill(box);
        Shape clip = g.getClip();
        g.clip(box);
        g.setColor(accent(type));
        g.fill(new Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), HEADER));
        g.setClip(clip);

        boolean selected = selection.contains(node.id), wrong = broken.contains(node.id);
        g.setColor(selected ? WarnoTheme.ACCENT_HOVER : wrong ? WarnoTheme.DANGER : WarnoTheme.STRONG_BORDER);
        g.setStroke(new BasicStroke(selected || wrong ? 2f : 1f));
        g.draw(box);

        g.setColor(WarnoTheme.TEXT);
        g.setFont(WarnoTheme.semibold(12.5f));
        text(g, type.title(), r.getX() + 11, r.getY() + 19, WIDTH - 22);

        g.setFont(WarnoTheme.ui(11.5f));
        for (Pin pin : pins(node)) {
            Point2D p = pinPoint(node, pin.side(), pin.name());
            boolean wired = isWired(pin);
            switch (pin.side()) {
                case EXEC_IN -> arrow(g, p, wired);
                case EXEC_OUT -> {
                    arrow(g, p, wired);
                    if (!pin.name().equals("then")) {
                        g.setColor(WarnoTheme.TEXT);
                        rightText(g, pin.name(), p.getX() - 12, p.getY() + 4, 70);
                    }
                }
                case DATA_IN -> {
                    Port port = type.input(pin.name());
                    dot(g, p, color(port.type()), wired);
                    g.setColor(WarnoTheme.TEXT);
                    text(g, port.label(), p.getX() + 11, p.getY() + 4, 70);
                }
                case DATA_OUT -> {
                    Port port = type.output(pin.name());
                    dot(g, p, color(port.type()), wired);
                    g.setColor(WarnoTheme.TEXT);
                    rightText(g, port.label(), p.getX() - 11, p.getY() + 4, 110);
                }
            }
        }
        for (int i = 0; i < type.inputs().size(); i++) {
            Port port = type.inputs().get(i);
            if (graph.wireInto(node.id, port.name()) != null) continue;
            String value = node.values.get(port.name());
            if (value != null && port.type() == PortType.BOOL) value = value.equals("true") ? "yes" : "no";
            chip(g, inputBox(node, i), value == null ? "connect" : value.isEmpty() ? "(empty)" : value,
                value == null ? WarnoTheme.DANGER : WarnoTheme.MUTED);
        }
        for (int i = 0; i < type.params().size(); i++) {
            Param param = type.params().get(i);
            String value = node.values.getOrDefault(param.name(), "");
            if (param.kind() == ParamKind.BOOL) value = value.equals("true") ? "yes" : "no";
            if (param.kind() == ParamKind.VARIABLE) value = "variable: " + value;
            chip(g, paramBox(node, i), value, WarnoTheme.TEXT);
        }
    }

    private boolean isWired(Pin pin) {
        for (NodeGraph.Link link : graph.links()) {
            boolean match = switch (pin.side()) {
                case EXEC_IN -> link.isExec() && link.to() == pin.node();
                case DATA_IN -> link.to() == pin.node() && link.input().equals(pin.name());
                case EXEC_OUT -> link.isExec() && link.from() == pin.node() && link.output().equals(pin.name());
                case DATA_OUT -> !link.isExec() && link.from() == pin.node() && link.output().equals(pin.name());
            };
            if (match) return true;
        }
        return false;
    }

    private static void chip(Graphics2D g, Rectangle2D box, String value, Color color) {
        g.setColor(WarnoTheme.INPUT);
        g.fill(new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(), 6, 6));
        g.setColor(color);
        text(g, value, box.getX() + 6, box.getY() + 13, (int) box.getWidth() - 10);
    }

    private static String fit(FontMetrics metrics, String value, int width) {
        if (metrics.stringWidth(value) <= width) return value;
        String shown = value;
        while (shown.length() > 0 && metrics.stringWidth(shown + "…") > width) shown = shown.substring(0, shown.length() - 1);
        return shown + "…";
    }

    private static void text(Graphics2D g, String value, double x, double y, int width) {
        g.drawString(fit(g.getFontMetrics(), value, width), (float) x, (float) y);
    }

    private static void rightText(Graphics2D g, String value, double right, double y, int width) {
        String shown = fit(g.getFontMetrics(), value, width);
        g.drawString(shown, (float) (right - g.getFontMetrics().stringWidth(shown)), (float) y);
    }

    private static void dot(Graphics2D g, Point2D p, Color color, boolean filled) {
        g.setColor(filled ? color : WarnoTheme.RAISED);
        g.fillOval((int) p.getX() - PIN, (int) p.getY() - PIN, PIN * 2, PIN * 2);
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f));
        g.drawOval((int) p.getX() - PIN, (int) p.getY() - PIN, PIN * 2, PIN * 2);
    }

    private static void arrow(Graphics2D g, Point2D p, boolean filled) {
        Path2D path = new Path2D.Double();
        path.moveTo(p.getX() - 5, p.getY() - 6);
        path.lineTo(p.getX() + 1, p.getY() - 6);
        path.lineTo(p.getX() + 7, p.getY());
        path.lineTo(p.getX() + 1, p.getY() + 6);
        path.lineTo(p.getX() - 5, p.getY() + 6);
        path.closePath();
        g.setColor(filled ? WarnoTheme.TEXT : WarnoTheme.RAISED);
        g.fill(path);
        g.setColor(WarnoTheme.TEXT);
        g.setStroke(new BasicStroke(1.6f));
        g.draw(path);
    }

    // ───────────── Hit testing ─────────────

    private Pin pinAt(Point2D at) {
        List<NodeGraph.Node> nodes = graph.nodes();
        for (int n = nodes.size() - 1; n >= 0; n--)
            for (Pin pin : pins(nodes.get(n)))
                if (pinPoint(nodes.get(n), pin.side(), pin.name()).distance(at) <= PIN + 5) return pin;
        return null;
    }

    private NodeGraph.Node nodeAt(Point2D at) {
        List<NodeGraph.Node> nodes = graph.nodes();
        for (int n = nodes.size() - 1; n >= 0; n--) if (bounds(nodes.get(n)).contains(at)) return nodes.get(n);
        return null;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Point2D at = toWorld(e.getPoint());
        Pin pin = pinAt(at);
        if (pin != null) {
            NodeType type = graph.node(pin.node()).type;
            return switch (pin.side()) {
                case EXEC_IN -> "Runs when the arrow wired here fires";
                case EXEC_OUT -> "What happens next: drag to another node";
                case DATA_IN -> type.input(pin.name()).label() + ": takes " + type.input(pin.name()).type().label;
                case DATA_OUT -> "Gives " + type.output(pin.name()).type().label + ": drag to an input";
            };
        }
        NodeGraph.Node node = nodeAt(at);
        return node == null ? null : "<html><body style='width:260px'>" + node.type.help() + "</body></html>";
    }

    // ───────────── Value editing ─────────────

    private boolean editValueAt(Point2D at) {
        NodeGraph.Node node = nodeAt(at);
        if (node == null) return false;
        for (int i = 0; i < node.type.inputs().size(); i++) {
            Port port = node.type.inputs().get(i);
            if (graph.wireInto(node.id, port.name()) != null || !inputBox(node, i).contains(at)) continue;
            if (port.fallback() == null) return false;
            ParamKind kind = port.type() == PortType.NUMBER ? ParamKind.NUMBER
                : port.type() == PortType.BOOL ? ParamKind.BOOL : ParamKind.TEXT;
            edit(node, port.name(), kind, inputBox(node, i));
            return true;
        }
        for (int i = 0; i < node.type.params().size(); i++) {
            if (!paramBox(node, i).contains(at)) continue;
            edit(node, node.type.params().get(i).name(), node.type.params().get(i).kind(), paramBox(node, i));
            return true;
        }
        return false;
    }

    /** Set a value, remembering it for undo. */
    public void setValue(NodeGraph.Node node, String key, String value) {
        if (value.equals(node.values.get(key))) return;
        remember();
        NodeGraph.Node current = graph.node(node.id);
        if (current == null) return;
        current.values.put(key, value);
        changed();
        onSelect.run();
    }

    private void edit(NodeGraph.Node node, String key, ParamKind kind, Rectangle2D box) {
        if (kind == ParamKind.BOOL) {
            setValue(node, key, "true".equals(node.values.get(key)) ? "false" : "true");
            return;
        }
        JPopupMenu popup = new JPopupMenu();
        JComponent editor;
        java.util.function.Supplier<String> read;
        List<String> choices = choicesFor(node, key);
        if (!choices.isEmpty()) {
            JComboBox<String> combo = new JComboBox<>(choices.toArray(new String[0]));
            boolean strict = key.equals("kind") || key.equals("order");
            combo.setEditable(!strict);
            combo.setSelectedItem(node.values.getOrDefault(key, ""));
            editor = combo;
            read = () -> {
                Object val = strict ? combo.getSelectedItem() : combo.getEditor().getItem();
                return val == null ? "" : String.valueOf(val).trim();
            };
            if (!strict) combo.getEditor().addActionListener(e -> popup.setVisible(false));
            else combo.addActionListener(e -> popup.setVisible(false));
        } else {
            JTextField field = new JTextField(node.values.getOrDefault(key, ""), 18);
            field.selectAll();
            editor = field;
            read = field::getText;
            field.addActionListener(e -> popup.setVisible(false));
        }
        popup.add(editor);
        boolean[] cancelled = {false};
        popup.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                if (!cancelled[0]) setValue(node, key, read.get());
            }

            @Override
            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
                cancelled[0] = true;
            }
        });
        popup.show(this, (int) (box.getX() * zoom + panX), (int) (box.getY() * zoom + panY));
        editor.requestFocusInWindow();
    }

    /** Names worth offering for a text value: mission types, states and effects, as fits. */
    static List<String> choicesFor(NodeGraph.Node node, String key) {
        if (key.equals("kind")) return NodeCatalog.KINDS;
        if (key.equals("what")) return NodeCatalog.CHECKS;
        if (key.equals("compare")) return NodeCatalog.COMPARES;
        if (key.equals("type")) return NodeCatalog.MISSION_WORDS;
        if (key.equals("side")) return NodeCatalog.SIDES;
        if (key.equals("width")) return NodeCatalog.WIDTHS;
        if (node.type.id().equals("order_kind") && key.equals("order")) return NodeCatalog.ORDERS;
        if ((node.type.id().equals("order_units") || node.type.id().equals("order_nearest_enemy"))
            && key.equals("order")) return NodeCatalog.ORDERS;
        if (!node.type.id().equals("text_is") && !node.type.id().equals("text_contains")) return List.of();
        if (!key.equals("value") && !key.equals("part")) return List.of();
        List<String> choices = new ArrayList<>(NodeCatalog.MISSION_TYPES);
        choices.addAll(NodeCatalog.STATES);
        choices.addAll(NodeCatalog.EFFECT_TYPES);
        return choices;
    }

    // ───────────── Add-node menu ─────────────

    private void showMenu(Point screen, Predicate<NodeType> fits, Consumer<NodeGraph.Node> after) {
        Point2D world = toWorld(screen);
        JPopupMenu menu = new JPopupMenu();
        JTextField search = new JTextField(20);
        WarnoTheme.placeholder(search, "Search nodes");
        DefaultListModel<NodeType> model = new DefaultListModel<>();
        JList<NodeType> list = new JList<>(model);
        list.setCellRenderer(new NodeRenderer());
        Runnable filter = () -> {
            model.clear();
            for (NodeType type : NodeCatalog.all())
                if (fits.test(type) && matches(type, search.getText())) model.addElement(type);
            if (!model.isEmpty()) list.setSelectedIndex(0);
        };
        Runnable choose = () -> {
            NodeType type = list.getSelectedValue();
            menu.setVisible(false);
            if (type == null) return;
            remember();
            NodeGraph.Node node = graph.add(type.id(), world.getX(), world.getY());
            selection.clear();
            selection.add(node.id);
            if (after != null) after.accept(node);
            changed();
            onSelect.run();
            requestFocusInWindow();
        };
        search.getDocument().addDocumentListener(new OnChange(filter));
        search.addActionListener(e -> choose.run());
        search.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int move = e.getKeyCode() == KeyEvent.VK_DOWN ? 1 : e.getKeyCode() == KeyEvent.VK_UP ? -1 : 0;
                if (move == 0 || model.isEmpty()) return;
                int next = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + move));
                list.setSelectedIndex(next);
                list.ensureIndexIsVisible(next);
                e.consume();
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                choose.run();
            }
        });
        filter.run();
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(300, 340));
        menu.setLayout(new BorderLayout(0, 6));
        menu.add(search, BorderLayout.NORTH);
        menu.add(scroll, BorderLayout.CENTER);
        menu.show(this, screen.x, screen.y);
        search.requestFocusInWindow();
    }

    static boolean matches(NodeType type, String query) {
        String haystack = (type.title() + " " + type.category() + " " + type.help()).toLowerCase();
        for (String word : query.toLowerCase().split("\\s+"))
            if (!word.isEmpty() && !haystack.contains(word)) return false;
        return true;
    }

    static final class NodeRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
            NodeType type = (NodeType) value;
            super.getListCellRendererComponent(list, type.title(), index, selected, focus);
            setIcon(new Swatch(accent(type)));
            setToolTipText("<html><body style='width:260px'><b>" + type.title() + "</b><br>" + type.help() + "</body></html>");
            return this;
        }
    }

    record Swatch(Color color) implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(color);
            g.fillRoundRect(x, y + 1, 9, 9, 4, 4);
        }

        @Override
        public int getIconWidth() {
            return 12;
        }

        @Override
        public int getIconHeight() {
            return 11;
        }
    }

    static final class OnChange implements javax.swing.event.DocumentListener {
        private final Runnable action;

        OnChange(Runnable action) {
            this.action = action;
        }

        @Override
        public void insertUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }

        @Override
        public void removeUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }

        @Override
        public void changedUpdate(javax.swing.event.DocumentEvent e) {
            action.run();
        }
    }

    // ───────────── Mouse ─────────────

    private final class Mouse extends MouseAdapter {
        @Override
        public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            lastScreen = e.getPoint();
            Point2D at = toWorld(e.getPoint());
            dragStart = at;
            Pin pin = pinAt(at);
            NodeGraph.Node node = nodeAt(at);
            if (SwingUtilities.isMiddleMouseButton(e)) {
                panning = true;
                return;
            }
            if (SwingUtilities.isRightMouseButton(e)) {
                if (pin != null && isWired(pin)) unwire(pin);
                else if (node != null) nodeMenu(e.getPoint(), node);
                else showMenu(e.getPoint(), type -> true, null);
                return;
            }
            if (pin != null) {
                NodeGraph.Link existing = pin.side() == Side.DATA_IN ? graph.wireInto(pin.node(), pin.name()) : null;
                if (existing != null) {            // pick the wire up again
                    unwire(pin);
                    dragging = new Pin(existing.from(), Side.DATA_OUT, existing.output());
                } else {
                    dragging = pin;
                }
                wireEnd = at;
                onHint.accept("Drop on a matching pin, or on empty space to choose a new node.");
            } else if (node == null) {
                if (e.isShiftDown()) band = new Rectangle2D.Double(at.getX(), at.getY(), 0, 0);
                else {
                    panning = true;
                    if (!selection.isEmpty()) {
                        selection.clear();
                        onSelect.run();
                    }
                }
            } else if (!editValueAt(at)) {
                if (e.isControlDown() || e.isShiftDown()) {
                    if (!selection.remove(node.id)) selection.add(node.id);
                } else if (!selection.contains(node.id)) {
                    selection.clear();
                    selection.add(node.id);
                }
                moving = true;
                moved = false;
                onSelect.run();
            }
            repaint();
        }

        private void unwire(Pin pin) {
            remember();
            switch (pin.side()) {
                case DATA_IN -> graph.disconnect(pin.node(), pin.name());
                case EXEC_IN -> graph.disconnect(pin.node(), NodeGraph.EXEC);
                case EXEC_OUT -> graph.disconnectOutput(pin.node(), pin.name(), true);
                case DATA_OUT -> graph.disconnectOutput(pin.node(), pin.name(), false);
            }
            changed();
            onSelect.run();
        }

        private void nodeMenu(Point screen, NodeGraph.Node node) {
            if (!selection.contains(node.id)) select(node.id);
            JPopupMenu menu = new JPopupMenu();
            JMenuItem duplicate = new JMenuItem("Duplicate    Ctrl+D");
            duplicate.addActionListener(e -> duplicateSelection());
            JMenuItem delete = new JMenuItem("Delete    Del");
            delete.addActionListener(e -> deleteSelection());
            menu.add(duplicate);
            menu.add(delete);
            menu.show(GraphCanvas.this, screen.x, screen.y);
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (lastScreen == null) return;
            Point2D at = toWorld(e.getPoint());
            if (panning) {
                panX += e.getX() - lastScreen.x;
                panY += e.getY() - lastScreen.y;
            } else if (moving) {
                if (!moved) {
                    remember();
                    moved = true;
                }
                double dx = (e.getX() - lastScreen.x) / zoom, dy = (e.getY() - lastScreen.y) / zoom;
                for (NodeGraph.Node node : selected()) {
                    node.x += dx;
                    node.y += dy;
                }
            } else if (band != null) {
                band = new Rectangle2D.Double(Math.min(at.getX(), dragStart.getX()), Math.min(at.getY(), dragStart.getY()),
                    Math.abs(at.getX() - dragStart.getX()), Math.abs(at.getY() - dragStart.getY()));
            } else if (dragging != null) {
                wireEnd = at;
            }
            lastScreen = e.getPoint();
            repaint();
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (band != null) {
                selection.clear();
                for (NodeGraph.Node node : graph.nodes()) if (band.intersects(bounds(node))) selection.add(node.id);
                onSelect.run();
            }
            if (moving && moved) changed();
            if (dragging != null) finishWire(e.getPoint(), toWorld(e.getPoint()));
            panning = moving = false;
            band = null;
            repaint();
        }

        private void finishWire(Point screen, Point2D at) {
            Pin start = dragging;
            dragging = null;
            wireEnd = null;
            onHint.accept(null);
            Pin end = pinAt(at);
            NodeGraph.Node over = nodeAt(at);
            if (end != null) {
                join(start, end);
            } else if (over != null && over.id != start.node()) {
                for (Pin candidate : pins(over))          // dropped on a node: first pin that fits
                    if (candidate.isOutput() != start.isOutput() && !(candidate.side() == Side.DATA_IN && isWired(candidate))
                        && reason(start, candidate) == null) {
                        join(start, candidate);
                        return;
                    }
            } else if (over == null && dragStart.distance(at) > 30) {
                offerNodes(screen, start);
            }
        }

        private void offerNodes(Point screen, Pin start) {
            NodeType type = graph.node(start.node()).type;
            Predicate<NodeType> fits = switch (start.side()) {
                case EXEC_OUT -> NodeType::execIn;
                case EXEC_IN -> t -> !t.execOut().isEmpty();
                case DATA_OUT -> t -> t.inputs().stream().anyMatch(p -> p.type() == type.output(start.name()).type());
                case DATA_IN -> t -> t.kind() == Kind.VALUE
                    && t.outputs().get(0).type() == type.input(start.name()).type();
            };
            showMenu(screen, fits, added -> {
                for (Pin candidate : pins(added)) {
                    if (candidate.isOutput() != start.isOutput() && reason(start, candidate) == null) {
                        Pin from = start.isOutput() ? start : candidate, to = start.isOutput() ? candidate : start;
                        graph.connect(from.node(), from.name(), to.node(), to.name());
                        return;
                    }
                }
            });
        }

        private String reason(Pin a, Pin b) {
            if (a.isOutput() == b.isOutput()) return "Connect an output to an input";
            Pin from = a.isOutput() ? a : b, to = a.isOutput() ? b : a;
            if ((from.side() == Side.EXEC_OUT) != (to.side() == Side.EXEC_IN))
                return "White arrows join white arrows; coloured dots join dots";
            return graph.whyNot(from.node(), from.name(), to.node(), to.name());
        }

        private boolean join(Pin a, Pin b) {
            String problem = reason(a, b);
            if (problem != null) {
                onHint.accept(problem);
                return false;
            }
            Pin from = a.isOutput() ? a : b, to = a.isOutput() ? b : a;
            remember();
            graph.connect(from.node(), from.name(), to.node(), to.name());
            changed();
            onSelect.run();
            return true;
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            double next = Math.max(0.3, Math.min(2, zoom * Math.pow(1.1, -e.getPreciseWheelRotation())));
            Point2D at = toWorld(e.getPoint());
            zoom = next;
            panX = e.getX() - at.getX() * zoom;
            panY = e.getY() - at.getY() * zoom;
            repaint();
        }
    }
}
