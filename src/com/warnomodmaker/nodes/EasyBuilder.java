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
    private static final String[] BANNABLE = {"An air strike", "Artillery", "Air reconnaissance", "An attack",
        "A defence", "Supply"};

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

    private static NodeGraph rule(String type, String value, String param, String paramValue) {
        Make m = new Make();
        var node = m.at(type, 0, 0);
        node.values.put(type.equals("simple_command") ? "when" : "value", value);
        if (param != null) node.values.put(param, paramValue);
        return m.graph;
    }

    private static NodeGraph moreAttacks(int percent) {
        return rule("simple_more_attacks", String.valueOf(percent), null, null);
    }

    private static NodeGraph biggerGroups(int units) {
        return rule("simple_wait_for", String.valueOf(units), null, null);
    }

    private static NodeGraph ban(String missionWord, int minutes) {
        return rule("simple_ban", String.valueOf(minutes), "type", missionWord);
    }

    private static NodeGraph giveUpWhenHurt(int percent) {
        Make m = new Make();
        var when = m.at("on_Mission_UpdateRunning", 0, 0);
        var attack = m.at("if_mission", 1, 0);
        var hurt = m.at("if_check", 2, 0);
        hurt.values.put("what", "Mission health %");
        hurt.values.put("compare", "less than");
        hurt.values.put("value", String.valueOf(percent));
        var cancel = m.at("cancel_mission", 3, 0);
        m.then(when, "then", attack);
        m.then(attack, "true", hurt);
        m.then(hurt, "true", cancel);
        return m.graph;
    }

    /** When an attack is under way, wait, then do one thing; plus the permission to give attacks orders. */
    private static NodeGraph.Node ordering(Make m, int seconds, String action) {
        var when = m.at("on_Mission_UpdateRunning", 0, 0);
        var attack = m.at("if_mission", 1, 0);
        var wait = m.at("cooldown", 2, 0);
        wait.values.put("seconds", String.valueOf(seconds));
        var order = m.at(action, 3, 0);
        m.then(when, "then", attack);
        m.then(attack, "true", wait);
        m.then(wait, "then", order);
        m.at("simple_command", 0, 2).values.put("when", "true");
        return order;
    }

    private static NodeGraph huntEnemies(int distance, int seconds) {
        Make m = new Make();
        ordering(m, seconds, "order_nearest_enemy").values.put("radius",
            String.valueOf(new int[]{80000, 200000, 600000}[distance]));
        return m.graph;
    }

    private static NodeGraph fromTheSide(int side, int width) {
        Make m = new Make();
        var order = ordering(m, 20, "do_flank");
        order.values.put("side", NodeCatalog.SIDES.get(side));
        order.values.put("width", NodeCatalog.WIDTHS.get(width));
        return m.graph;
    }

    private static NodeGraph secondWave(int percent) {
        Make m = new Make();
        var when = m.at("on_Mission_Initialize", 0, 0);
        var attack = m.at("if_mission", 1, 0);
        var chance = m.at("if_check", 2, 0);
        chance.values.put("what", "Chance %");
        chance.values.put("value", String.valueOf(percent));
        var again = m.at("repeat_mission", 3, 0);
        // The check needs a mission event, which "planned" is.
        m.then(when, "then", attack);
        m.then(attack, "true", chance);
        m.then(chance, "true", again);
        return m.graph;
    }

    private static NodeGraph scale(String type, int percent) {
        return rule(type, String.valueOf(percent), null, null);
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
            List.of(Option.choice("Stop it using", "Air strikes", "Artillery", "Air reconnaissance", "Attacks", "Defences",
                "Supply"), Option.number("For this many minutes (0 = always)", 10, 0, 60)),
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
            List.of(Option.number("Damage, percent of normal", 50, 10, 300)), a -> scale("simple_damage", a.get(0))));
        all.add(new Recipe("More careful routes", "The computer thinks risky ground is more costly to cross.", false,
            List.of(Option.number("Caution, percent of normal", 200, 50, 500)), a -> scale("simple_caution", a.get(0))));
        return all;
    }

    private EasyBuilder() {
    }
}
