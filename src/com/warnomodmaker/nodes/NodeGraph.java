package com.warnomodmaker.nodes;

import com.warnomodmaker.nodes.NodeCatalog.Kind;
import com.warnomodmaker.nodes.NodeCatalog.NodeType;
import com.warnomodmaker.nodes.NodeCatalog.Param;
import com.warnomodmaker.nodes.NodeCatalog.ParamKind;
import com.warnomodmaker.nodes.NodeCatalog.Port;
import com.warnomodmaker.nodes.NodeCatalog.PortType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A node graph: the editor's model, the .wmlgraph file format, checking and a plain-English description. */
public final class NodeGraph {
    public static final class Node {
        public final int id;
        public final NodeType type;
        public double x, y;
        /** Typed values for unwired inputs, and the node's own settings. */
        public final Map<String, String> values = new LinkedHashMap<>();

        Node(int id, NodeType type, double x, double y) {
            this.id = id;
            this.type = type;
            this.x = x;
            this.y = y;
        }
    }

    /** A wire. Execution wires have the input name {@link #EXEC}. */
    public record Link(int from, String output, int to, String input) {
        public boolean isExec() {
            return input.equals(EXEC);
        }
    }

    public static final String EXEC = "exec";

    /** Something that stops the graph from running; {@code node} is 0 for the graph as a whole. */
    public record Problem(int node, String message) {
    }

    public String name = "New graph";
    private final Map<Integer, Node> nodes = new LinkedHashMap<>();
    private final List<Link> links = new ArrayList<>();

    public List<Node> nodes() {
        return new ArrayList<>(nodes.values());
    }

    public List<Link> links() {
        return new ArrayList<>(links);
    }

    public Node node(int id) {
        return nodes.get(id);
    }

    public Node add(String typeId, double x, double y) {
        NodeType type = NodeCatalog.get(typeId);
        if (type == null) throw new IllegalArgumentException("Unknown node type " + typeId);
        int id = nodes.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        Node node = new Node(id, type, x, y);
        for (Port port : type.inputs()) if (port.fallback() != null) node.values.put(port.name(), port.fallback());
        for (Param param : type.params()) node.values.put(param.name(), param.initial());
        nodes.put(id, node);
        return node;
    }

    public void remove(int id) {
        nodes.remove(id);
        links.removeIf(link -> link.from() == id || link.to() == id);
    }

    public Link wireInto(int node, String input) {
        for (Link link : links) if (link.to() == node && link.input().equals(input)) return link;
        return null;
    }

    /** Why this wire is not allowed, or null if it is. */
    public String whyNot(int from, String output, int to, String input) {
        Node source = nodes.get(from), target = nodes.get(to);
        if (source == null || target == null) return "No such connection";
        if (from == to) return "A node cannot feed itself";
        if (input.equals(EXEC)) {
            if (!source.type.execOut().contains(output)) return "Drag from a white execution arrow";
            if (!target.type.execIn()) return "That node is not something that runs";
            if (reaches(to, from, true, new HashSet<>())) return "That would make the flow loop";
            return null;
        }
        if (source.type.output(output) == null) return "Execution arrows connect only to execution arrows";
        if (target.type.input(input) == null) return "No such input";
        if (reaches(to, from, false, new HashSet<>())) return "That would make a loop";
        PortType wanted = target.type.input(input).type(), given = source.type.output(output).type();
        if (given != wanted) return "This input takes " + wanted.label + ", not " + given.label;
        return null;
    }

    /** True if wires of the given kind lead from {@code from} to {@code to}. */
    private boolean reaches(int from, int to, boolean exec, Set<Integer> seen) {
        for (Link link : links) {
            if (link.from() != from || link.isExec() != exec || !seen.add(link.to())) continue;
            if (link.to() == to || reaches(link.to(), to, exec, seen)) return true;
        }
        return false;
    }

    public boolean connect(int from, String output, int to, String input) {
        if (whyNot(from, output, to, input) != null) return false;
        if (input.equals(EXEC)) {
            // one wire per execution output; several may arrive at one node
            links.removeIf(link -> link.isExec() && link.from() == from && link.output().equals(output));
        } else {
            disconnect(to, input);
        }
        links.add(new Link(from, output, to, input));
        return true;
    }

    /** Wire a node's only data output into an input. */
    public boolean connect(int from, int to, String input) {
        Node source = nodes.get(from);
        return source != null && source.type.outputs().size() == 1
            && connect(from, source.type.outputs().get(0).name(), to, input);
    }

    public void disconnect(int node, String input) {
        links.removeIf(link -> link.to() == node && link.input().equals(input));
    }

    public void disconnectOutput(int node, String output, boolean exec) {
        links.removeIf(link -> link.from() == node && link.output().equals(output) && link.isExec() == exec);
    }

    // ───────────── Checking ─────────────

    public List<Problem> problems() {
        List<Problem> problems = new ArrayList<>();
        boolean acts = false;
        for (Node node : nodes.values()) {
            acts |= node.type.isRule()
                || node.type.kind() == Kind.EVENT && links.stream().anyMatch(l -> l.isExec() && l.from() == node.id);
            for (Port port : node.type.inputs()) {
                if (wireInto(node.id, port.name()) != null) continue;
                String value = node.values.get(port.name());
                if (value == null)
                    problems.add(new Problem(node.id, node.type.title() + ": connect something to '" + port.label() + "'"));
                else if (port.type() == PortType.NUMBER && !isNumber(value))
                    problems.add(new Problem(node.id, node.type.title() + ": '" + value + "' is not a number"));
            }
            for (Param param : node.type.params()) {
                String value = node.values.getOrDefault(param.name(), "");
                if (param.kind() == ParamKind.NUMBER && !isNumber(value))
                    problems.add(new Problem(node.id, node.type.title() + ": enter a number"));
                if (param.kind() == ParamKind.VARIABLE && value.isBlank())
                    problems.add(new Problem(node.id, node.type.title() + ": give the variable a name"));
                if (param.name().equals("kind") && !NodeCatalog.KINDS.contains(value))
                    problems.add(new Problem(node.id, node.type.title() + ": unknown unit kind '" + value + "'"));
                if (param.name().equals("order") && !NodeCatalog.ORDERS.contains(value))
                    problems.add(new Problem(node.id, node.type.title() + ": unknown order '" + value + "'"));
            }
            if (node.type.execIn() && links.stream().noneMatch(l -> l.isExec() && l.to() == node.id))
                problems.add(new Problem(node.id, node.type.title() + ": nothing runs it; connect an execution arrow"));
        }
        if (!acts)
            problems.add(new Problem(0, "Add a rule, or connect an event to something, otherwise the graph does nothing"));
        for (Node node : nodes.values()) {
            if (node.type.isRule()) checkData(node, node, new HashSet<>(), problems);
            if (node.type.kind() == Kind.EVENT) checkFlow(node, node, new HashSet<>(), problems);
        }
        return problems.stream().distinct().toList();
    }

    private void checkData(Node root, Node node, Set<Integer> seen, List<Problem> problems) {
        if (!seen.add(node.id)) return;
        if ((node.type.needs() & ~root.type.offers()) != 0)
            problems.add(new Problem(node.id, "'" + node.type.title() + "' is not known under '" + root.type.title() + "'"));
        for (Link link : links) {
            if (link.to() != node.id || link.isExec()) continue;
            Node source = nodes.get(link.from());
            if (source.type.kind() != Kind.EVENT) checkData(root, source, seen, problems);
            else if (source != root)
                problems.add(new Problem(node.id, node.type.title() + ": uses a value from '" + source.type.title()
                    + "', which is not the event running it"));
        }
    }

    private void checkFlow(Node root, Node node, Set<Integer> seen, List<Problem> problems) {
        if (!seen.add(node.id)) return;
        if (node != root) checkData(root, node, new HashSet<>(), problems);
        for (Link link : links)
            if (link.isExec() && link.from() == node.id) checkFlow(root, nodes.get(link.to()), seen, problems);
    }

    static boolean isNumber(String value) {
        if (value == null || !value.trim().matches("[-+]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][-+]?\\d+)?")) return false;
        return Math.abs(Double.parseDouble(value.trim())) < 1e12;
    }

    // ───────────── In words ─────────────

    /** A sentence or short script per rule and event, so the effect can be checked without reading wires. */
    public List<String> describe() {
        List<String> sentences = new ArrayList<>();
        for (Node node : nodes.values()) {
            if (node.type.isRule()) {
                String input = say(node, node.type.inputs().get(0), new HashSet<>());
                sentences.add(switch (node.type.id()) {
                    case "rule_mission_count" -> "Number of missions wanted = " + input + ".";
                    case "rule_hold_launch" -> "Hold an operation back while " + input + ".";
                    case "rule_hold_planning" -> "Delay planning while " + input + ".";
                    case "rule_block_mission" -> "Create no mission when " + input + ".";
                    case "rule_lane" -> "Use lane number " + input + ".";
                    case "simple_more_attacks" -> "Ask for attacks at " + input + "% of normal.";
                    case "simple_wait_for" -> "Attack only with " + input + " units or more.";
                    case "simple_ban" -> "No " + node.values.getOrDefault("type", "?").toLowerCase(Locale.ROOT)
                        + " missions for " + input + " minutes (0 = ever).";
                    case "simple_damage" -> "Every hit does " + input + "% damage.";
                    case "simple_caution" -> "Routes are weighed at " + input + "% caution.";
                    case "simple_command" -> "Your nodes give attacks their orders.";
                    case "rule_take_over" -> "Take over a mission at launch when " + input + ".";
                    case "rule_block_phase" -> "Block the strategy's next phase while " + input + ".";
                    case "rule_path_cost" -> "Route cost = " + input + ".";
                    case "rule_danger" -> "Danger = " + input + ".";
                    case "rule_damage" -> "Damage of every hit = " + input + ".";
                    case "rule_block_effect" -> "Do not apply an effect when " + input + ".";
                    default -> NodeCatalog.PHRASES.containsKey(node.type.id())
                        ? NodeCatalog.PHRASES.get(node.type.id()).replace("#", input)
                        : node.type.title() + ": " + input + ".";
                });
            } else if (node.type.kind() == Kind.EVENT) {
                String does = flow(node, "then", new HashSet<>());
                if (!does.isEmpty()) sentences.add(node.type.title() + " → " + does + ".");
            }
        }
        // Without this the game keeps giving its own orders, which undoes the graph's.
        boolean orders = nodes.values().stream().anyMatch(n -> n.type.id().startsWith("order_")
            || n.type.id().equals("do_flank") || n.type.id().startsWith("do_") && n.type.help().contains("overrides"));
        boolean command = nodes.values().stream().anyMatch(n -> n.type.id().equals("simple_command")
            || n.type.id().equals("rule_take_over"));
        if (orders && !command)
            sentences.add("Add \"Let me give attacks orders\", or the game will override these orders.");
        return sentences;
    }

    private String flow(Node from, String output, Set<Integer> path) {
        Link wire = links.stream().filter(l -> l.isExec() && l.from() == from.id && l.output().equals(output))
            .findFirst().orElse(null);
        if (wire == null) return "";
        Node node = nodes.get(wire.to());
        if (!path.add(node.id) || path.size() > 24) return "...";
        List<String> in = new ArrayList<>();
        for (Port port : node.type.inputs()) in.add(say(node, port, new HashSet<>()));
        String phrase = NodeCatalog.PHRASES.get(node.type.id());
        if (phrase != null && node.type.execOut().contains("true")) {
            String yes = flow(node, "true", path), no = flow(node, "false", path);
            path.remove(node.id);
            return "if " + phrase.replace("#", in.get(0)) + " then [" + (yes.isEmpty() ? "nothing" : yes) + "]"
                + (no.isEmpty() ? "" : " otherwise [" + no + "]");
        }
        String text = switch (node.type.id()) {
            case "if_check", "if_mission" -> {
                String yes = flow(node, "true", path), no = flow(node, "false", path);
                String test = node.type.id().equals("if_mission")
                    ? "the mission is " + node.values.getOrDefault("type", "?").toLowerCase(Locale.ROOT)
                    : node.values.getOrDefault("what", "?").toLowerCase(Locale.ROOT) + " is "
                        + node.values.getOrDefault("compare", "?") + " " + in.get(0);
                yield "if " + test + " then [" + (yes.isEmpty() ? "nothing" : yes) + "]"
                    + (no.isEmpty() ? "" : " otherwise [" + no + "]");
            }
            case "branch" -> {
                String yes = flow(node, "true", path), no = flow(node, "false", path);
                yield "if " + in.get(0) + " then [" + (yes.isEmpty() ? "nothing" : yes) + "]"
                    + (no.isEmpty() ? "" : " else [" + no + "]");
            }
            case "sequence" -> {
                String steps = String.join("; ", java.util.stream.Stream.of("1", "2", "3")
                    .map(o -> flow(node, o, path)).filter(t -> !t.isEmpty()).toList());
                yield steps.isEmpty() ? "nothing yet" : steps;
            }
            case "do_once" -> "once a match: " + flow(node, "then", path);
            case "every_nth" -> "every " + in.get(0) + "th time: " + flow(node, "then", path);
            case "cooldown" -> "at most every " + in.get(0) + " seconds: " + flow(node, "then", path);
            default -> {
                String name = node.values.getOrDefault("variable", "");
                String act = switch (node.type.id()) {
                    case "log", "log_text" -> "log \"" + node.values.getOrDefault("message", "") + "\" " + in.get(0);
                    case "cancel_mission" -> "cancel the mission";
                    case "do_flank" -> "attack from the " + node.values.getOrDefault("side", "?").toLowerCase(Locale.ROOT)
                        + " (" + node.values.getOrDefault("width", "?").toLowerCase(Locale.ROOT) + ")";
                    case "repeat_mission" -> "start another mission like it";
                    case "order_kind" -> "order its " + node.values.getOrDefault("kind", "?") + " units to "
                        + node.values.getOrDefault("order", "?") + " (offset " + in.get(0) + ", " + in.get(1) + ")";
                    case "order_nearest_enemy" -> "order its units (" + node.values.getOrDefault("order", "?")
                        + ") at the nearest enemy within " + in.get(0);
                    case "order_units" -> "order its units to " + node.values.getOrDefault("order", "?")
                        + " (offset " + in.get(0) + ", " + in.get(1) + ")";
                    case "set_number", "set_flag", "set_text" -> "set " + name + " to " + in.get(1);
                    case "add_number" -> "add " + in.get(1) + " to " + name;
                    default -> NodeCatalog.PHRASES.getOrDefault(node.type.id(), node.type.title());
                };
                String rest = flow(node, "then", path);
                yield rest.isEmpty() ? act : act + ", then " + rest;
            }
        };
        path.remove(node.id);
        return text;
    }

    private String say(Node node, Port port, Set<Integer> path) {
        Link link = wireInto(node.id, port.name());
        if (link == null) {
            String value = node.values.get(port.name());
            if (value == null) return "(nothing connected)";
            return port.type() == PortType.TEXT ? "\"" + value + "\""
                : port.type() == PortType.BOOL ? ("true".equals(value) ? "yes" : "no") : value;
        }
        Node from = nodes.get(link.from());
        if (from.type.kind() == Kind.EVENT)
            return "the event's " + from.type.output(link.output()).label().toLowerCase(Locale.ROOT);
        if (!path.add(from.id) || path.size() > 24) return "...";
        List<String> in = new ArrayList<>();
        for (Port p : from.type.inputs()) in.add(say(from, p, path));
        path.remove(from.id);
        return switch (from.type.id()) {
            case "number" -> from.values.getOrDefault("value", "?");
            case "text" -> "\"" + from.values.getOrDefault("value", "") + "\"";
            case "bool" -> "true".equals(from.values.get("value")) ? "yes" : "no";
            case "current" -> "the game's value";
            case "mission_type" -> "the mission type";
            case "units" -> "the unit count";
            case "first_launch" -> "it has not launched yet";
            case "state" -> "the mission state";
            case "player" -> "the player number";
            case "game_lane" -> "the game's lane";
            case "effect_type" -> "the effect type";
            case "mission_health" -> "the mission's health";
            case "mission_distance" -> "the distance to its target";
            case "units_of_kind" -> "its number of " + from.values.getOrDefault("kind", "?") + " units";
            case "enemies_of_kind" -> "enemy " + from.values.getOrDefault("kind", "?") + " within " + in.get(0);
            case "enemies_near" -> "enemies within " + in.get(0) + " of its units";
            case "enemies_at_target" -> "enemies within " + in.get(0) + " of its target";
            case "match_seconds" -> "seconds into the match";
            case "chance" -> "a " + in.get(0) + "% chance comes up";
            case "random_number" -> "a random number from " + in.get(0) + " to " + in.get(1);
            case "get_number", "get_flag", "get_text" -> from.values.getOrDefault("variable", "?");
            case "add" -> "(" + in.get(0) + " + " + in.get(1) + ")";
            case "subtract" -> "(" + in.get(0) + " - " + in.get(1) + ")";
            case "multiply" -> "(" + in.get(0) + " x " + in.get(1) + ")";
            case "divide" -> "(" + in.get(0) + " / " + in.get(1) + ")";
            case "remainder" -> "the remainder of " + in.get(0) + " / " + in.get(1);
            case "power" -> in.get(0) + " ^ " + in.get(1);
            case "min" -> "the smaller of " + in.get(0) + " and " + in.get(1);
            case "max" -> "the larger of " + in.get(0) + " and " + in.get(1);
            case "negate" -> "-" + in.get(0);
            case "absolute" -> "|" + in.get(0) + "|";
            case "round" -> in.get(0) + " rounded";
            case "round_down" -> in.get(0) + " rounded down";
            case "round_up" -> in.get(0) + " rounded up";
            case "clamp" -> in.get(0) + " kept from " + in.get(1) + " to " + in.get(2);
            case "pick", "pick_text", "pick_flag" -> "(" + in.get(1) + " if " + in.get(0) + ", otherwise " + in.get(2) + ")";
            case "greater" -> in.get(0) + " is more than " + in.get(1);
            case "less" -> in.get(0) + " is less than " + in.get(1);
            case "at_least" -> in.get(0) + " is at least " + in.get(1);
            case "at_most" -> in.get(0) + " is at most " + in.get(1);
            case "equal" -> in.get(0) + " equals " + in.get(1);
            case "not_equal" -> in.get(0) + " is not " + in.get(1);
            case "between" -> in.get(0) + " is from " + in.get(1) + " to " + in.get(2);
            case "text_is" -> in.get(0) + " is " + in.get(1);
            case "text_contains" -> in.get(0) + " contains " + in.get(1);
            case "and" -> "(" + in.get(0) + " and " + in.get(1) + ")";
            case "or" -> "(" + in.get(0) + " or " + in.get(1) + ")";
            case "xor" -> "exactly one of (" + in.get(0) + ", " + in.get(1) + ")";
            case "not" -> "not (" + in.get(0) + ")";
            default -> from.type.title();
        };
    }

    // ───────────── File format ─────────────

    public String write() {
        StringBuilder out = new StringBuilder("wmlgraph 1\n");
        out.append("name ").append(quote(name)).append('\n');
        for (Node node : nodes.values()) {
            out.append("node ").append(node.id).append(' ').append(node.type.id())
                .append(String.format(Locale.ROOT, " x=%.0f y=%.0f", node.x, node.y));
            node.values.forEach((key, value) -> out.append(' ').append(key).append('=').append(quote(value)));
            out.append('\n');
        }
        for (Link link : links)
            out.append("link ").append(link.from()).append(' ').append(link.output()).append(' ')
                .append(link.to()).append(' ').append(link.input()).append('\n');
        return out.toString();
    }

    private static String quote(String value) {
        String clean = value.replace('\r', ' ').replace('\n', ' ');
        if (!clean.isEmpty() && clean.chars().noneMatch(c -> c == ' ' || c == '\t' || c == '"' || c == '\\')) return clean;
        return "\"" + clean.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static List<String> words(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean quoted = false, any = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted && c == '\\' && i + 1 < line.length()) word.append(line.charAt(++i));
            else if (c == '"') {
                quoted = !quoted;
                any = true;
            } else if (!quoted && Character.isWhitespace(c)) {
                if (any || word.length() > 0) out.add(word.toString());
                word.setLength(0);
                any = false;
            } else word.append(c);
        }
        if (any || word.length() > 0) out.add(word.toString());
        return out;
    }

    /** Reads a .wmlgraph file. Unfinished graphs load; {@link #problems()} says what is missing. */
    public static NodeGraph read(String source) {
        NodeGraph graph = new NodeGraph();
        boolean header = false;
        List<String[]> pendingLinks = new ArrayList<>();
        for (String line : source.replace("\uFEFF", "").split("\n")) {
            List<String> words = words(line);
            if (words.isEmpty() || words.get(0).startsWith("#")) continue;
            if (!header) {
                if (words.size() != 2 || !words.get(0).equals("wmlgraph") || !words.get(1).equals("1"))
                    throw new IllegalArgumentException("This is not a graph file this version can read");
                header = true;
                continue;
            }
            switch (words.get(0)) {
                case "name" -> graph.name = words.size() > 1 ? words.get(1) : "";
                case "node" -> {
                    if (words.size() < 3) throw new IllegalArgumentException("Incomplete node line: " + line.trim());
                    NodeType type = NodeCatalog.get(words.get(2));
                    if (type == null) throw new IllegalArgumentException("Unknown node type " + words.get(2));
                    int id = Integer.parseInt(words.get(1));
                    if (id <= 0) throw new IllegalArgumentException("Node ids start at 1: " + line.trim());
                    if (graph.nodes.containsKey(id)) throw new IllegalArgumentException("Node id used twice: " + id);
                    Node node = new Node(id, type, 0, 0);
                    for (String word : words.subList(3, words.size())) {
                        int equals = word.indexOf('=');
                        if (equals < 0) continue;
                        String key = word.substring(0, equals), value = word.substring(equals + 1);
                        if (key.equals("x")) node.x = Double.parseDouble(value);
                        else if (key.equals("y")) node.y = Double.parseDouble(value);
                        else node.values.put(key, value);
                    }
                    graph.nodes.put(id, node);
                }
                case "link" -> {
                    if (words.size() != 5) throw new IllegalArgumentException("Incomplete link line: " + line.trim());
                    pendingLinks.add(new String[]{words.get(1), words.get(2), words.get(3), words.get(4), line.trim()});
                }
                default -> throw new IllegalArgumentException("Unreadable line: " + line.trim());
            }
        }
        if (!header) throw new IllegalArgumentException("The file is empty");
        for (String[] link : pendingLinks) {
            if (!graph.connect(Integer.parseInt(link[0]), link[1], Integer.parseInt(link[2]), link[3]))
                throw new IllegalArgumentException("The file has a wire that is not allowed: " + link[4]);
        }
        return graph;
    }
}
