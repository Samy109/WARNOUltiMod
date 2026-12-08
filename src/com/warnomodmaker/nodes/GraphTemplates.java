package com.warnomodmaker.nodes;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Ready-made graphs: working starting points that also show how the nodes fit together. */
public final class GraphTemplates {
    private static final int COLUMN = 280, ROW = 130;

    private GraphTemplates() {
    }

    private static NodeGraph.Node at(NodeGraph graph, String type, int column, double row) {
        return graph.add(type, 60 + column * COLUMN, 60 + row * ROW);
    }

    private static void wire(NodeGraph graph, NodeGraph.Node from, NodeGraph.Node to, String input) {
        wire(graph, from, "out", to, input);
    }

    private static void wire(NodeGraph graph, NodeGraph.Node from, String output, NodeGraph.Node to, String input) {
        if (!graph.connect(from.id, output, to.id, input))
            throw new IllegalStateException(graph.whyNot(from.id, output, to.id, input));
    }

    private static void run(NodeGraph graph, NodeGraph.Node from, String output, NodeGraph.Node to) {
        wire(graph, from, output, to, NodeGraph.EXEC);
    }

    static NodeGraph moreAttacks() {
        NodeGraph graph = new NodeGraph();
        graph.name = "More attacks";
        var type = at(graph, "mission_type", 0, 0);
        var isAttack = at(graph, "text_contains", 1, 0);
        var current = at(graph, "current", 0, 1.4);
        var more = at(graph, "multiply", 1, 1.4);
        more.values.put("b", "1.5");
        var pick = at(graph, "pick", 2, 0.5);
        var rule = at(graph, "rule_mission_count", 3, 0.7);
        wire(graph, type, isAttack, "text");
        wire(graph, current, more, "a");
        wire(graph, isAttack, pick, "if");
        wire(graph, more, pick, "then");
        wire(graph, current, pick, "else");
        wire(graph, pick, rule, "value");
        return graph;
    }

    static NodeGraph massBeforeAttacking() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Mass before attacking";
        var units = at(graph, "units", 0, 0);
        var few = at(graph, "less", 1, 0);
        few.values.put("b", "6");
        var first = at(graph, "first_launch", 0, 1.2);
        var both = at(graph, "and", 2, 0.4);
        var rule = at(graph, "rule_hold_launch", 3, 0.5);
        wire(graph, units, few, "a");
        wire(graph, few, both, "a");
        wire(graph, first, both, "b");
        wire(graph, both, rule, "when");
        return graph;
    }

    static NodeGraph noEarlyAirStrikes() {
        NodeGraph graph = new NodeGraph();
        graph.name = "No early air strikes";
        var type = at(graph, "mission_type", 0, 0);
        var air = at(graph, "text_is", 1, 0);
        var clock = at(graph, "match_seconds", 0, 1.2);
        var early = at(graph, "less", 1, 1.4);
        early.values.put("b", "600");
        var both = at(graph, "and", 2, 0.6);
        var rule = at(graph, "rule_block_mission", 3, 0.7);
        wire(graph, type, air, "text");
        wire(graph, clock, early, "a");
        wire(graph, air, both, "a");
        wire(graph, early, both, "b");
        wire(graph, both, rule, "when");
        return graph;
    }

    static NodeGraph abandonBrokenAttacks() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Abandon broken attacks";
        var event = at(graph, "on_Mission_UpdateRunning", 0, 0);
        var attack = at(graph, "text_contains", 1, 1.2);
        var none = at(graph, "less", 1, 2.6);
        none.values.put("b", "1");
        var both = at(graph, "and", 2, 1.6);
        var branch = at(graph, "branch", 3, 0);
        var log = at(graph, "log_text", 4, 0);
        log.values.put("message", "giving up on an empty");
        var cancel = at(graph, "cancel_mission", 5, 0);
        wire(graph, event, "mission_type", attack, "text");
        wire(graph, event, "units", none, "a");
        wire(graph, attack, both, "a");
        wire(graph, none, both, "b");
        run(graph, event, "then", branch);
        wire(graph, both, branch, "if");
        run(graph, branch, "true", log);
        wire(graph, event, "mission_type", log, "text");
        run(graph, log, "then", cancel);
        return graph;
    }

    static NodeGraph twoSidedAttack() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Attack from the side (experimental)";
        var type = at(graph, "mission_type", 0, 3);
        var isAttack = at(graph, "text_contains", 1, 3);
        var take = at(graph, "rule_take_over", 2, 3);
        wire(graph, type, isAttack, "text");
        wire(graph, isAttack, take, "when");
        var event = at(graph, "on_Mission_UpdateRunning", 0, 0);
        var attack = at(graph, "text_contains", 1, 1.2);
        var branch = at(graph, "branch", 2, 0);
        var wait = at(graph, "cooldown", 3, 0);
        wait.values.put("seconds", "15");
        var order = at(graph, "order_units", 4, 0);
        order.values.put("offset_x", "30000");
        wire(graph, event, "mission_type", attack, "text");
        run(graph, event, "then", branch);
        wire(graph, attack, branch, "if");
        run(graph, branch, "true", wait);
        run(graph, wait, "then", order);
        return graph;
    }

    static NodeGraph countTheAttacks() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Count each player's missions";
        var event = at(graph, "on_Mission_Initialize", 0, 0);
        var add = at(graph, "add_number", 1, 0);
        add.values.put("variable", "missions");
        var total = at(graph, "get_number", 1, 2);
        total.values.put("variable", "missions");
        var every = at(graph, "every_nth", 2, 0);
        every.values.put("n", "10");
        var log = at(graph, "log", 3, 0);
        log.values.put("message", "missions started by this player:");
        run(graph, event, "then", add);
        wire(graph, event, "player", add, "slot");
        wire(graph, event, "player", total, "slot");
        run(graph, add, "then", every);
        run(graph, every, "then", log);
        wire(graph, total, log, "value");
        return graph;
    }

    static NodeGraph carefulRoutes() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Careful routes";
        var current = at(graph, "current", 0, 0);
        var more = at(graph, "multiply", 1, 0);
        var rule = at(graph, "rule_path_cost", 2, 0);
        wire(graph, current, more, "a");
        wire(graph, more, rule, "value");
        return graph;
    }

    static NodeGraph tougherUnits() {
        NodeGraph graph = new NodeGraph();
        graph.name = "Tougher units";
        var current = at(graph, "current", 0, 0);
        var less = at(graph, "multiply", 1, 0);
        less.values.put("b", "0.5");
        var rule = at(graph, "rule_damage", 2, 0);
        wire(graph, current, less, "a");
        wire(graph, less, rule, "value");
        return graph;
    }

    /** Template name to builder, in the order they are offered. */
    public static Map<String, Supplier<NodeGraph>> all() {
        Map<String, Supplier<NodeGraph>> templates = new LinkedHashMap<>();
        templates.put("More attacks", GraphTemplates::moreAttacks);
        templates.put("Mass before attacking", GraphTemplates::massBeforeAttacking);
        templates.put("No early air strikes", GraphTemplates::noEarlyAirStrikes);
        templates.put("Abandon broken attacks", GraphTemplates::abandonBrokenAttacks);
        templates.put("Attack from the side (experimental)", GraphTemplates::twoSidedAttack);
        templates.put("Careful routes", GraphTemplates::carefulRoutes);
        templates.put("Tougher units", GraphTemplates::tougherUnits);
        templates.put("Count missions (events and variables, changes nothing)", GraphTemplates::countTheAttacks);
        return templates;
    }
}
