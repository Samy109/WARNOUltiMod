package com.warnomodmaker.nodes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Mods made by answering a question or two, for people who do not want to wire nodes. Each recipe builds an ordinary
 * graph, so it can be opened, read and changed afterwards.
 */
public final class EasyBuilder {
    /** One question: a number between {@code min} and {@code max}, or one of {@code choices}. */
    public record Option(String label, int value, int min, int max, List<String> choices) {
        static Option number(String label, int value, int min, int max) {
            return new Option(label, value, min, max, List.of());
        }

        static Option choice(String label, String... choices) {
            return new Option(label, 0, 0, choices.length - 1, List.of(choices));
        }
    }

    /** {@code build} receives one answer per option: the number, or the index of the choice. */
    public record Recipe(String title, String description, boolean experimental, List<Option> options,
                         Function<List<Integer>, NodeGraph> build) {
        public List<Integer> defaults() {
            return options.stream().map(Option::value).toList();
        }
    }

    private static final int COLUMN = 290, ROW = 130;
    private static final String[] BANNABLE = {"AirStrike", "Artillery", "AirReco", "CorridorAttack", "ObjectiveAttack",
        "Supply"};

    /** Places and wires nodes; fails loudly if a recipe is wired wrongly. */
    private static final class Make {
        final NodeGraph graph = new NodeGraph();

        NodeGraph.Node at(String type, int column, double row) {
            return graph.add(type, 60 + column * COLUMN, 60 + row * ROW);
        }

        void wire(NodeGraph.Node from, String output, NodeGraph.Node to, String input) {
            if (!graph.connect(from.id, output, to.id, input))
                throw new IllegalStateException(graph.whyNot(from.id, output, to.id, input));
        }

        void wire(NodeGraph.Node from, NodeGraph.Node to, String input) {
            wire(from, "out", to, input);
        }

        void then(NodeGraph.Node from, String output, NodeGraph.Node to) {
            wire(from, output, to, NodeGraph.EXEC);
        }

        /** "While a mission is under way, if it is an attack": returns the node whose "true" runs for attacks. */
        NodeGraph.Node[] whileAttacking() {
            var event = at("on_Mission_UpdateRunning", 0, 0);
            var attack = at("text_contains", 1, 1.4);
            var branch = at("branch", 2, 0);
            wire(event, "mission_type", attack, "text");
            then(event, "then", branch);
            wire(attack, branch, "if");
            return new NodeGraph.Node[]{event, branch};
        }

        void takeOverAttacks() {
            var type = at("mission_type", 0, 3);
            var attack = at("text_contains", 1, 3);
            var take = at("rule_take_over", 2, 3);
            wire(type, attack, "text");
            wire(attack, take, "when");
        }
    }

    private static NodeGraph moreAttacks(int percent) {
        Make m = new Make();
        var type = m.at("mission_type", 0, 0);
        var attack = m.at("text_contains", 1, 0);
        var current = m.at("current", 0, 1.4);
        var scaled = m.at("multiply", 1, 1.4);
        scaled.values.put("b", String.valueOf(percent / 100.0));
        var pick = m.at("pick", 2, 0.5);
        var rule = m.at("rule_mission_count", 3, 0.7);
        m.wire(type, attack, "text");
        m.wire(current, scaled, "a");
        m.wire(attack, pick, "if");
        m.wire(scaled, pick, "then");
        m.wire(current, pick, "else");
        m.wire(pick, rule, "value");
        return m.graph;
    }

    private static NodeGraph biggerGroups(int units) {
        Make m = new Make();
        var count = m.at("units", 0, 0);
        var few = m.at("less", 1, 0);
        few.values.put("b", String.valueOf(units));
        var first = m.at("first_launch", 0, 1.2);
        var both = m.at("and", 2, 0.4);
        var rule = m.at("rule_hold_launch", 3, 0.5);
        m.wire(count, few, "a");
        m.wire(few, both, "a");
        m.wire(first, both, "b");
        m.wire(both, rule, "when");
        return m.graph;
    }

    private static NodeGraph ban(String missionType, int minutes) {
        Make m = new Make();
        var type = m.at("mission_type", 0, 0);
        var is = m.at("text_is", 1, 0);
        is.values.put("value", missionType);
        var rule = m.at("rule_block_mission", 3, 0.5);
        m.wire(type, is, "text");
        if (minutes <= 0) {
            m.wire(is, rule, "when");
            return m.graph;
        }
        var clock = m.at("match_seconds", 0, 1.2);
        var early = m.at("less", 1, 1.4);
        early.values.put("b", String.valueOf(minutes * 60));
        var both = m.at("and", 2, 0.6);
        m.wire(clock, early, "a");
        m.wire(is, both, "a");
        m.wire(early, both, "b");
        m.wire(both, rule, "when");
        return m.graph;
    }

    private static NodeGraph giveUpWhenHurt(int percent) {
        Make m = new Make();
        var attack = m.whileAttacking();
        var health = m.at("mission_health", 1, 3);
        var hurt = m.at("less", 2, 2.4);
        hurt.values.put("b", String.valueOf(percent / 100.0));
        var known = m.at("at_least", 2, 3.6);
        known.values.put("b", "0");
        var both = m.at("and", 3, 2.6);
        var branch = m.at("branch", 3, 0);
        var cancel = m.at("cancel_mission", 4, 0);
        m.wire(health, hurt, "a");
        m.wire(health, known, "a");
        m.wire(hurt, both, "a");
        m.wire(known, both, "b");
        m.then(attack[1], "true", branch);
        m.wire(both, branch, "if");
        m.then(branch, "true", cancel);
        return m.graph;
    }

    private static NodeGraph huntEnemies(int distance, int seconds) {
        Make m = new Make();
        var attack = m.whileAttacking();
        var wait = m.at("cooldown", 3, 0);
        wait.values.put("seconds", String.valueOf(seconds));
        var order = m.at("order_nearest_enemy", 4, 0);
        order.values.put("radius", String.valueOf(new int[]{80000, 200000, 600000}[distance]));
        m.then(attack[1], "true", wait);
        m.then(wait, "then", order);
        m.takeOverAttacks();
        return m.graph;
    }

    private static NodeGraph fromTheSide(int side, int width) {
        Make m = new Make();
        var attack = m.whileAttacking();
        var wait = m.at("cooldown", 3, 0);
        wait.values.put("seconds", "20");
        var order = m.at("order_units", 4, 0);
        int offset = new int[]{30000, 80000, 150000}[width];
        order.values.put(side < 2 ? "offset_x" : "offset_y", String.valueOf(side % 2 == 0 ? -offset : offset));
        m.then(attack[1], "true", wait);
        m.then(wait, "then", order);
        m.takeOverAttacks();
        return m.graph;
    }

    private static NodeGraph secondWave(int percent) {
        Make m = new Make();
        var event = m.at("on_Mission_Initialize", 0, 0);
        var attack = m.at("text_contains", 1, 1.4);
        var chance = m.at("chance", 1, 2.8);
        chance.values.put("percent", String.valueOf(percent));
        var both = m.at("and", 2, 1.8);
        var branch = m.at("branch", 3, 0);
        var again = m.at("repeat_mission", 4, 0);
        m.wire(event, "mission_type", attack, "text");
        m.wire(attack, both, "a");
        m.wire(chance, both, "b");
        m.then(event, "then", branch);
        m.wire(both, branch, "if");
        m.then(branch, "true", again);
        return m.graph;
    }

    private static NodeGraph scale(String rule, int percent) {
        Make m = new Make();
        var current = m.at("current", 0, 0);
        var scaled = m.at("multiply", 1, 0);
        scaled.values.put("b", String.valueOf(percent / 100.0));
        var out = m.at(rule, 2, 0);
        m.wire(current, scaled, "a");
        m.wire(scaled, out, "value");
        return m.graph;
    }

    public static List<Recipe> recipes() {
        List<Recipe> all = new ArrayList<>();
        all.add(new Recipe("Attack more often", "The computer plans more attacks than usual. 100 is normal, 200 is twice "
            + "as many (the game allows at most 3 extra of a kind).", false,
            List.of(Option.number("Attacks, percent of normal", 150, 100, 300)), a -> moreAttacks(a.get(0))));
        all.add(new Recipe("Attack with bigger groups", "A new attack waits until it has enough units, instead of "
            + "trickling forward.", false, List.of(Option.number("Units before attacking", 6, 2, 30)),
            a -> biggerGroups(a.get(0))));
        all.add(new Recipe("No air strikes, artillery or other mission type", "Stop the computer using one kind of "
            + "mission, for the first minutes or the whole match.", false,
            List.of(Option.choice("Stop it using", "Air strikes", "Artillery", "Air reconnaissance", "Lane attacks",
                "Objective attacks", "Supply"), Option.number("For this many minutes (0 = always)", 10, 0, 60)),
            a -> ban(BANNABLE[a.get(0)], a.get(1))));
        all.add(new Recipe("Give up on badly hurt attacks", "When an attack's units are badly damaged on average, the "
            + "computer calls it off and saves them.", true,
            List.of(Option.number("Call it off below this health, percent", 35, 5, 90)), a -> giveUpWhenHurt(a.get(0))));
        all.add(new Recipe("Hunt the nearest enemy", "Attacks go after the closest enemy the computer can actually see, "
            + "instead of only their objective.", true,
            List.of(Option.choice("How far they look", "Close by", "Medium", "Very far"),
                Option.number("New orders at most every, seconds", 20, 10, 120)), a -> huntEnemies(a.get(0), a.get(1))));
        all.add(new Recipe("Attack from the side", "Attacks aim beside their target, to come in on a flank.", true,
            List.of(Option.choice("Which side of the map", "West", "East", "South", "North"),
                Option.choice("How wide", "Narrow", "Medium", "Wide")), a -> fromTheSide(a.get(0), a.get(1))));
        all.add(new Recipe("Send a second wave", "Sometimes when the computer plans an attack, it plans another one "
            + "like it.", true, List.of(Option.number("Chance, percent", 40, 5, 100)), a -> secondWave(a.get(0))));
        all.add(new Recipe("Tougher or weaker units", "Change how much damage every hit does. This affects your units "
            + "too. 50 means units last twice as long.", false,
            List.of(Option.number("Damage, percent of normal", 50, 10, 300)), a -> scale("rule_damage", a.get(0))));
        all.add(new Recipe("More careful routes", "The computer thinks risky ground is more costly to cross.", false,
            List.of(Option.number("Caution, percent of normal", 200, 50, 500)), a -> scale("rule_path_cost", a.get(0))));
        return all;
    }

    private EasyBuilder() {
    }
}
