package com.warnomodmaker.nodes;

import java.util.Locale;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every node the editor offers. Ids, ports and the facts each rule or event offers must match the graph runner
 * ({@code mods/graphs/graph.h} in WarnoModLoader); NodeGraphTest checks that the runner accepts what is built here.
 * Event nodes come from {@code /wml/events.tsv}, generated from the loader's own hook list.
 */
public final class NodeCatalog {
    public enum PortType {
        NUMBER("number"), BOOL("yes/no"), TEXT("text");

        public final String label;

        PortType(String label) {
            this.label = label;
        }
    }

    public enum Kind { VALUE, RULE, EVENT, FLOW, ACTION }

    public enum ParamKind { NUMBER, TEXT, BOOL, VARIABLE, MESSAGE }

    // Facts a rule or event can offer to the nodes feeding it.
    public static final int CURRENT = 1, MISSION_TYPE = 2, UNITS = 4, FIRST_LAUNCH = 8,
        PLAYER = 16, STATE = 32, GAME_LANE = 64, EFFECT_TYPE = 128;

    public static final String RULES = "Change a game decision";
    public static final String FACTS = "Information";
    public static final String VALUES = "Fixed values";
    public static final String VARIABLES = "Memory";
    public static final String FLOW = "Timing and choices";
    public static final String ACTIONS = "Do something";
    public static final String CONDITIONS = "Compare";
    public static final String MATHS = "Maths";
    public static final String EVENTS = "When this happens: ";

    public static final List<String> MISSION_TYPES = List.of("CorridorAttack", "ObjectiveAttack", "CorridorDefense",
        "Defense", "CaptureCommandZone", "AirStrike", "Artillery", "AirReco", "Supply", "ProduceBuilding");
    public static final List<String> STATES = List.of("Initialize", "Prepare", "RequestUnits", "Producing",
        "ReadyToLaunch", "Running", "Finishing");
    public static final List<String> EFFECT_TYPES = List.of("AddFatigue", "BonusExperienceLevel", "BonusHitRollECM",
        "BonusPrecisionWhenTargeted", "ChangeTeam", "IncreaseChassisRotationSpeed", "IncreaseConcealmentBonus",
        "IncreaseDamageTaken", "IncreaseDangerousness", "IncreaseDispersion", "IncreaseInfluenceValue",
        "IncreaseOpticalStrength", "IncreaseSpecializedDetection", "IncreaseSpeed", "IncreaseTurretRotationSpeed",
        "IncreaseVision", "MakeUnitVisible", "RaiseTag", "RemoveUnit", "ReplaceArmor", "SetSelectable",
        "ShowLabelIcon", "TransportSlotNumberModification");

    public static final List<String> ORDERS = List.of("MoveAndAttack", "Move", "QuickMove", "SmartMove", "Reverse",
        "Stop", "Attack", "FastMoveAndAttack", "SmartMoveAndAttack", "ShootOnPosition", "ShootOnPositionSmoke",
        "ShootDefensiveSmoke", "AssaultDistrict", "EnterDistrict", "UnloadAtPosition");

    public static final List<String> KINDS = List.of("Infantry", "Armoured", "Vehicle", "Helicopter", "Plane",
        "Supply", "Command");

    public static final List<String> CHECKS = List.of("Enemies nearby", "Enemies at the target", "Mission health %",
        "Units in the mission", "Minutes into the match", "Distance to target", "Chance %");
    public static final List<String> COMPARES = List.of("more than", "less than");
    public static final List<String> MISSION_WORDS = List.of("Any mission", "An attack", "A defence", "An air strike",
        "Artillery", "Air reconnaissance", "Supply", "Capturing a point");
    public static final List<String> SIDES = List.of("West", "East", "South", "North");
    public static final List<String> WIDTHS = List.of("Narrow", "Medium", "Wide");

    public static final String WHEN = "1. When", IF = "2. If: the fight", IF_UNITS = "2. If: unit types",
        IF_TIME = "2. If: timing", DO = "3. Do: orders", DO_TYPE = "3. Do: by unit type", DO_MISSION = "3. Do: the mission",
        GAME = "4. Game rules";

    /** What each ready-made node says; "#" stands for its number. */
    public static final Map<String, String> PHRASES = new LinkedHashMap<>();

    /** The When / If / Do nodes, as opposed to the full set. */
    public static boolean isPlain(NodeType type) {
        return type.category().matches("[1-4]\\..*");
    }

    private static final String ORDER_NOTE = " Add \"Let me give attacks orders\", or the game overrides it.";

    private static void check(String id, String category, String title, String phrase, String value) {
        PHRASES.put(id, phrase);
        step(id, title, category, Kind.FLOW, STATE, "True when " + phrase.replace("#", "the number you set") + ".",
            List.of("true", "false"), List.of(), number("value", "Number", value));
    }

    private static void order(String id, String category, String title, String help) {
        PHRASES.put(id, title.toLowerCase(Locale.ROOT));
        step(id, title, category, Kind.ACTION, STATE, help + ORDER_NOTE, List.of("then"), List.of());
    }

    private static void preset(String id, String title, String phrase, String label, String value) {
        PHRASES.put(id, phrase);
        plainRule(id, title, phrase.replace("#", "your number"), number("value", label, value));
    }

    private static void presets() {
        check("if_enemies_near", IF, "If enemies are close", "more than # enemies are near the units", "5");
        check("if_enemies_few", IF, "If few enemies are close", "fewer than # enemies are near the units", "3");
        check("if_target_defended", IF, "If the target is defended", "more than # enemies are at the target", "4");
        check("if_target_open", IF, "If the target is weak", "fewer than # enemies are at the target", "2");
        check("if_health_below", IF, "If the units are badly hurt", "average health is under #%", "40");
        check("if_health_above", IF, "If the units are healthy", "average health is over #%", "75");
        check("if_units_below", IF, "If few units are left", "the mission has fewer than # units", "4");
        check("if_units_above", IF, "If the force is large", "the mission has more than # units", "8");
        check("if_target_far", IF, "If the target is far", "the target is further than # thousand", "200");
        check("if_target_close", IF, "If the target is close", "the target is closer than # thousand", "80");
        check("if_after_minute", IF_TIME, "If the match is past minute", "the match is past minute #", "10");
        check("if_before_minute", IF_TIME, "If the match is before minute", "the match is before minute #", "10");
        check("if_chance", IF_TIME, "If a dice roll succeeds", "a #% chance comes up", "50");
        check("if_have_infantry", IF_UNITS, "If we have infantry", "the mission has more than # infantry", "0");
        check("if_have_armour", IF_UNITS, "If we have armour", "the mission has more than # armoured units", "0");
        check("if_have_helicopters", IF_UNITS, "If we have helicopters", "the mission has more than # helicopters", "0");
        check("if_enemy_infantry", IF_UNITS, "If enemy infantry is close", "more than # enemy infantry are near", "0");
        check("if_enemy_armour", IF_UNITS, "If enemy armour is close", "more than # enemy armoured units are near", "0");
        check("if_enemy_helicopters", IF_UNITS, "If enemy helicopters are close", "more than # enemy helicopters are near", "0");
        check("if_enemy_planes", IF_UNITS, "If enemy planes are close", "more than # enemy planes are near", "0");

        order("do_attack_target", DO, "Attack the target head on", "Everyone moves to the target, fighting on the way.");
        order("do_rush_target", DO, "Rush the target", "The fast version of attack-move.");
        order("do_careful_advance", DO, "Advance carefully", "Attack-move on a safer route.");
        order("do_move_target", DO, "Move to the target", "A plain move.");
        order("do_quick_move", DO, "Drive to the target fast", "Fast move, using roads where it helps.");
        order("do_stop", DO, "Hold position", "Everyone stops where they are.");
        order("do_smoke_target", DO, "Smoke the target", "Units that can fire smoke do so on the target.");
        order("do_shell_target", DO, "Fire on the target position", "Units that can fire on the ground do so.");
        order("do_smoke_self", DO, "Pop defensive smoke", "Vehicles with smoke launchers use them.");
        order("do_assault_town", DO, "Assault the buildings", "Infantry clear the district at the target.");
        order("do_enter_buildings", DO, "Occupy the buildings", "Infantry go into the district at the target.");
        order("do_unload", DO, "Unload at the target", "Transports drive up and let troops out.");
        order("do_infantry_attack", DO_TYPE, "Infantry attack", "Only the infantry attack-move.");
        order("do_infantry_buildings", DO_TYPE, "Infantry take the buildings", "Only the infantry go in.");
        order("do_armour_lead", DO_TYPE, "Armour leads", "Only armoured units rush the target.");
        order("do_armour_shell", DO_TYPE, "Armour fires on the target", "Only armoured units fire on the position.");
        order("do_vehicles_attack", DO_TYPE, "Vehicles attack", "Only vehicles attack-move.");
        order("do_helicopters_strike", DO_TYPE, "Helicopters strike", "Only helicopters attack-move.");
        order("do_command_hold", DO_TYPE, "Keep commanders back", "Command units stop instead of leading the attack.");
        order("do_supply_hold", DO_TYPE, "Keep supply back", "Supply units stop instead of following to the front.");

        preset("simple_more_defences", "More (or fewer) defences", "Ask for defences at #% of normal.", "Percent", "150");
        preset("simple_more_airstrikes", "More (or fewer) air strikes", "Ask for air strikes at #% of normal.", "Percent", "50");
        preset("simple_more_artillery", "More (or less) artillery", "Ask for artillery missions at #% of normal.", "Percent", "50");
        preset("simple_more_recon", "More (or less) air recon", "Ask for air recon at #% of normal.", "Percent", "150");
        preset("simple_quiet_start", "Quiet opening", "No attacks are planned for # minutes.", "Minutes", "5");
        preset("simple_launch_after", "Hold all attacks", "Attacks do not set off before minute #.", "Minute", "8");
    }

    private static void rename(String id, String title) {
        NodeType t = TYPES.get(id);
        TYPES.put(id, new NodeType(t.id(), title, t.category(), t.help(), t.kind(), t.inputs(), t.outputs(),
            t.execOut(), t.needs(), t.offers(), t.params()));
    }

    /** A data socket. {@code fallback} is the value a new node has while nothing is wired to the input. */
    public record Port(String name, String label, PortType type, String fallback) {
    }

    /** A setting typed on the node itself. */
    public record Param(String name, String label, ParamKind kind, String initial) {
    }

    public record NodeType(String id, String title, String category, String help, Kind kind, List<Port> inputs,
                           List<Port> outputs, List<String> execOut, int needs, int offers, List<Param> params) {
        public boolean isRule() {
            return kind == Kind.RULE;
        }

        public boolean execIn() {
            return kind == Kind.FLOW || kind == Kind.ACTION;
        }

        public Port input(String name) {
            for (Port port : inputs) if (port.name().equals(name)) return port;
            return null;
        }

        public Port output(String name) {
            for (Port port : outputs) if (port.name().equals(name)) return port;
            return null;
        }
    }

    private static final Map<String, NodeType> TYPES = new LinkedHashMap<>();

    private static void put(NodeType type) {
        TYPES.put(type.id(), type);
    }

    private static Port number(String name, String label, String fallback) {
        return new Port(name, label, PortType.NUMBER, fallback);
    }

    private static Port bool(String name, String label, String fallback) {
        return new Port(name, label, PortType.BOOL, fallback);
    }

    private static Port text(String name, String label, String fallback) {
        return new Port(name, label, PortType.TEXT, fallback);
    }

    private static void value(String id, String title, String category, PortType output, int needs, String help,
                              List<Param> params, Port... inputs) {
        put(new NodeType(id, title, category, help, Kind.VALUE, List.of(inputs),
            List.of(new Port("out", "", output, null)), List.of(), needs, 0, params));
    }

    private static void value(String id, String title, String category, PortType output, String help, Port... inputs) {
        value(id, title, category, output, 0, help, List.of(), inputs);
    }

    private static void fact(String id, String title, PortType output, int needs, String help) {
        value(id, title, FACTS, output, needs, help, List.of());
    }

    private static void rule(String id, String title, int offers, String help, Port input) {
        put(new NodeType(id, title, RULES, help, Kind.RULE, List.of(input), List.of(), List.of(), 0, offers, List.of()));
    }

    private static void step(String id, String title, String category, Kind kind, int needs, String help,
                             List<String> execOut, List<Param> params, Port... inputs) {
        put(new NodeType(id, title, category, help, kind, List.of(inputs), List.of(), execOut, needs, 0, params));
    }

    private static void binary(String id, String title, String category, PortType output, String b, String help) {
        value(id, title, category, output, help, number("a", "A", "0"), number("b", "B", b));
    }

    static {
        rules();
        facts();
        variables();
        flowAndActions();
        conditionsAndMaths();
        events();
        plain();
    }

    private static Param choice(String name, String label, String initial) {
        return new Param(name, label, ParamKind.TEXT, initial);
    }

    private static void plainRule(String id, String title, String help, Port input, Param... params) {
        put(new NodeType(id, title, GAME, help, Kind.RULE, List.of(input), List.of(), List.of(), 0, 0, List.of(params)));
    }

    /** The When / If / Do nodes: each is a whole thought, with its choices written on it. */
    private static void plain() {
        step("if_check", "IF something is true", IF, Kind.FLOW, STATE,
            "Asks one question about the mission and goes on along true or false. \"Nearby\" means close to the units; "
                + "enemies count only if the computer can see them.", List.of("true", "false"),
            List.of(choice("what", "Check", "Enemies nearby"), choice("compare", "Is", "more than")),
            number("value", "Number", "5"));
        step("if_mission", "IF the mission is", IF, Kind.FLOW, MISSION_TYPE, "Goes on along true for that kind of mission.",
            List.of("true", "false"), List.of(choice("type", "Kind", "An attack")));
        step("do_flank", "DO attack from the side", DO, Kind.ACTION, STATE,
            "Sends the mission's units beside its target. Add \"Let me give attacks orders\" and put a wait before this.",
            List.of("then"), List.of(choice("side", "Side", "West"), choice("width", "How wide", "Medium")));
        plainRule("simple_more_attacks", "More (or fewer) attacks", "100 is normal; 200 asks for twice as many.",
            number("value", "Percent", "150"));
        plainRule("simple_wait_for", "Attack only in strength", "A new attack waits until it has this many units.",
            number("value", "Units", "6"));
        plainRule("simple_ban", "Ban a mission type", "The computer creates none of these. 0 minutes means the whole match.",
            number("value", "Minutes", "10"), choice("type", "Ban", "An air strike"));
        plainRule("simple_damage", "Damage dealt", "Every hit, yours included. 50 is half.",
            number("value", "Percent", "50"));
        plainRule("simple_caution", "Route caution", "How much the computer avoids risky ground. 100 is normal.",
            number("value", "Percent", "200"));
        plainRule("simple_command", "Let me give attacks orders",
            "Needed for the order and side-attack nodes: the game stops ordering attack units itself.",
            bool("when", "On", "true"));
        move(WHEN, "on_Mission_UpdateRunning", "on_Mission_Launch", "on_Mission_Initialize");
        move(IF_TIME, "cooldown", "do_once", "every_nth", "sequence");
        move(DO, "order_nearest_enemy");
        move(DO_MISSION, "cancel_mission", "repeat_mission", "log_text");
        rename("if_check", "If something is true");
        rename("if_mission", "If the mission is");
        rename("do_flank", "Attack from the side");
        presets();
    }

    private static void move(String category, String... ids) {
        for (String id : ids) {
            NodeType t = TYPES.get(id);
            if (t != null)
                TYPES.put(id, new NodeType(t.id(), t.title(), category, t.help(), t.kind(), t.inputs(), t.outputs(),
                    t.execOut(), t.needs(), t.offers(), t.params()));
        }
    }

    private static void rules() {
        rule("rule_mission_count", "How many missions", CURRENT | MISSION_TYPE | PLAYER,
            "Sets how many missions of a type the computer wants. At most 3 more than its plan asks for.",
            number("value", "Wanted", null));
        rule("rule_hold_launch", "Make the mission wait", MISSION_TYPE | UNITS | FIRST_LAUNCH | PLAYER,
            "While the answer is yes, a mission waits before launching. After many refusals in a row it goes anyway.",
            bool("when", "Hold while", null));
        rule("rule_hold_planning", "Delay planning", MISSION_TYPE | UNITS | FIRST_LAUNCH | PLAYER,
            "While the answer is yes, a mission waits before choosing its target.", bool("when", "Delay while", null));
        rule("rule_block_mission", "Forbid mission type", MISSION_TYPE | PLAYER,
            "While the answer is yes, the computer creates no mission of that type.", bool("when", "Forbid when", null));
        rule("rule_lane", "Choose lane", GAME_LANE | MISSION_TYPE | PLAYER,
            "Picks the lane for an attack or defence. Only lanes the game has already used are accepted; -1 means "
                + "none. Only one graph or mod can decide this.", number("value", "Lane", null));
        rule("rule_take_over", "Let me command this mission", MISSION_TYPE | UNITS | PLAYER,
            "While the answer is yes at launch, the game stops ordering that mission's units, so your Order units "
                + "nodes are in charge. Experimental.", bool("when", "Take over when", null));
        rule("rule_block_phase", "Block phase change", 0,
            "While the answer is yes, the computer's strategy does not move to its next phase.",
            bool("when", "Block when", null));
        rule("rule_path_cost", "Route cost", CURRENT,
            "Changes how costly the computer thinks a map square is. Higher is avoided more.",
            number("value", "Cost", null));
        rule("rule_danger", "Danger", CURRENT, "Changes how dangerous the computer thinks a place is.",
            number("value", "Danger", null));
        rule("rule_damage", "Damage", CURRENT,
            "Changes the damage of a hit, for every unit including yours. At most 10 times the game's value.",
            number("value", "Damage", null));
        rule("rule_block_effect", "Block a unit effect", EFFECT_TYPE,
            "While the answer is yes, a bonus or penalty is not applied, for every unit including yours.",
            bool("when", "Block when", null));
    }

    private static void facts() {
        fact("current", "Game's value", PortType.NUMBER, CURRENT,
            "The number the game was about to use: wanted missions, damage, danger or route cost.");
        fact("mission_type", "Mission type", PortType.TEXT, MISSION_TYPE, "The kind of mission, such as CorridorAttack.");
        fact("units", "Units in mission", PortType.NUMBER, UNITS, "How many units the mission has now.");
        fact("first_launch", "First launch?", PortType.BOOL, FIRST_LAUNCH, "Yes until the mission has launched once.");
        fact("state", "Mission state", PortType.TEXT, STATE, "Where the mission is: Producing, Running and so on.");
        fact("player", "Computer player", PortType.NUMBER, PLAYER, "The number of the computer player.");
        fact("game_lane", "Game's lane", PortType.NUMBER, GAME_LANE, "The lane the game picked, or -1.");
        fact("effect_type", "Effect type", PortType.TEXT, EFFECT_TYPE, "The bonus or penalty, such as IncreaseSpeed.");
        fact("mission_health", "Mission health", PortType.NUMBER, STATE,
            "Average health of the mission's units, 1 untouched to 0; -1 if unknown. Only under mission events.");
        fact("mission_distance", "Distance to target", PortType.NUMBER, STATE,
            "How far the middle of the mission's units is from its target, in map units (the map is about two "
                + "million wide). -1 if unknown. Only under mission events.");
        value("enemies_near", "Enemies near units", FACTS, PortType.NUMBER, STATE,
            "How many enemy units this computer player can see within the radius of the mission's units.",
            List.of(), number("radius", "Radius", "50000"));
        value("enemies_at_target", "Enemies at target", FACTS, PortType.NUMBER, STATE,
            "How many enemy units this computer player can see within the radius of the mission's target.",
            List.of(), number("radius", "Radius", "50000"));
        value("units_of_kind", "Own units of a kind", FACTS, PortType.NUMBER, STATE,
            "How many of the mission's units are of this kind.",
            List.of(new Param("kind", "Kind", ParamKind.TEXT, "Infantry")));
        value("enemies_of_kind", "Enemies of a kind near", FACTS, PortType.NUMBER, STATE,
            "How many visible enemy units of this kind are within the radius of the mission's units.",
            List.of(new Param("kind", "Kind", ParamKind.TEXT, "Armoured")), number("radius", "Radius", "80000"));
        fact("match_seconds", "Seconds into match", PortType.NUMBER, 0,
            "Real seconds since the match began, including time spent paused.");
        value("chance", "Random chance", FACTS, PortType.BOOL, "Yes this percentage of the times it is asked.",
            number("percent", "Percent", "50"));
        value("random_number", "Random number", FACTS, PortType.NUMBER, "A random number between Low and High.",
            number("low", "Low", "0"), number("high", "High", "10"));
        value("number", "Number", VALUES, PortType.NUMBER, 0, "A fixed number.",
            List.of(new Param("value", "Value", ParamKind.NUMBER, "1")));
        value("text", "Text", VALUES, PortType.TEXT, 0, "A fixed piece of text.",
            List.of(new Param("value", "Value", ParamKind.TEXT, "")));
        value("bool", "Yes / No", VALUES, PortType.BOOL, 0, "A fixed yes or no.",
            List.of(new Param("value", "Value", ParamKind.BOOL, "true")));
    }

    private static void variables() {
        List<Param> name = List.of(new Param("variable", "Variable", ParamKind.VARIABLE, "counter"));
        String slot = " Slot 0 is one shared value; wire the computer player's number in for one each.";
        value("get_number", "Get number", VARIABLES, PortType.NUMBER, 0, "Reads a number variable (starts at 0)." + slot,
            name, number("slot", "Slot", "0"));
        value("get_flag", "Get yes/no", VARIABLES, PortType.BOOL, 0, "Reads a yes/no variable (starts as no)." + slot,
            name, number("slot", "Slot", "0"));
        value("get_text", "Get text", VARIABLES, PortType.TEXT, 0, "Reads a text variable (starts empty)." + slot,
            name, number("slot", "Slot", "0"));
        step("set_number", "Set number", VARIABLES, Kind.ACTION, 0, "Stores a number." + slot, List.of("then"), name,
            number("slot", "Slot", "0"), number("value", "Value", "0"));
        step("add_number", "Add to number", VARIABLES, Kind.ACTION, 0, "Adds to a number variable." + slot,
            List.of("then"), name, number("slot", "Slot", "0"), number("amount", "Amount", "1"));
        step("set_flag", "Set yes/no", VARIABLES, Kind.ACTION, 0, "Stores yes or no." + slot, List.of("then"), name,
            number("slot", "Slot", "0"), bool("value", "Value", "true"));
        step("set_text", "Set text", VARIABLES, Kind.ACTION, 0, "Stores text." + slot, List.of("then"), name,
            number("slot", "Slot", "0"), text("value", "Value", ""));
    }

    private static void flowAndActions() {
        step("branch", "Only if", FLOW, Kind.FLOW, 0, "Continues along 'true' or 'false'.", List.of("true", "false"),
            List.of(), bool("if", "Condition", null));
        step("sequence", "Sequence", FLOW, Kind.FLOW, 0, "Runs 1, then 2, then 3.", List.of("1", "2", "3"), List.of());
        step("do_once", "Only once a match", FLOW, Kind.FLOW, 0, "Continues only the first time in each match.",
            List.of("then"), List.of());
        step("every_nth", "Only every Nth time", FLOW, Kind.FLOW, 0, "Continues on every Nth time. Good for busy events.",
            List.of("then"), List.of(), number("n", "N", "100"));
        step("cooldown", "Wait between repeats", FLOW, Kind.FLOW, 0, "Continues at most once in this many seconds.",
            List.of("then"), List.of(), number("seconds", "Seconds", "5"));
        List<Param> message = List.of(new Param("message", "Message", ParamKind.MESSAGE, "something happened"));
        step("log", "Log a number", ACTIONS, Kind.ACTION, 0, "Writes the message and a number to wml.log.",
            List.of("then"), message, number("value", "Number", "0"));
        step("log_text", "Log a text", ACTIONS, Kind.ACTION, 0, "Writes the message and a text to wml.log.",
            List.of("then"), message, text("text", "Text", ""));
        step("order_units", "Order units", ACTIONS, Kind.ACTION, STATE,
            "Orders the mission's units to its target, moved by the offsets (map units; the map is about two million "
                + "wide). Use Take over mission, and put a Cooldown before this. Experimental.",
            List.of("then"), List.of(new Param("order", "Order", ParamKind.TEXT, "MoveAndAttack")),
            number("offset_x", "Offset X", "0"), number("offset_y", "Offset Y", "0"));
        step("order_nearest_enemy", "Order units at nearest enemy", ACTIONS, Kind.ACTION, STATE,
            "Orders the mission's units to the closest enemy they can see within the radius. Use Take over mission, "
                + "and put a Cooldown before this. Experimental.", List.of("then"),
            List.of(new Param("order", "Order", ParamKind.TEXT, "MoveAndAttack")), number("radius", "Radius", "100000"));
        step("order_kind", "Order units of a kind", ACTIONS, Kind.ACTION, STATE,
            "Orders only the mission's units of one kind, to its target plus the offsets. Use Take over mission, and "
                + "put a Cooldown before this. Experimental.", List.of("then"),
            List.of(new Param("kind", "Kind", ParamKind.TEXT, "Infantry"),
                new Param("order", "Order", ParamKind.TEXT, "MoveAndAttack")),
            number("offset_x", "Offset X", "0"), number("offset_y", "Offset Y", "0"));
        step("repeat_mission", "Start another like this", ACTIONS, Kind.ACTION, STATE,
            "Starts one more mission like the event's. At most 50 a match. Only under mission events.",
            List.of("then"), List.of());
        step("cancel_mission", "Cancel mission", ACTIONS, Kind.ACTION, STATE,
            "Cancels the event's mission, safely, after the computer finishes thinking. Only under mission events.",
            List.of("then"), List.of());
    }

    private static void conditionsAndMaths() {
        binary("greater", "Is more than", CONDITIONS, PortType.BOOL, "0", "Is A greater than B?");
        binary("less", "Is less than", CONDITIONS, PortType.BOOL, "6", "Is A less than B?");
        binary("at_least", "Is at least", CONDITIONS, PortType.BOOL, "0", "Is A at least B?");
        binary("at_most", "Is at most", CONDITIONS, PortType.BOOL, "0", "Is A at most B?");
        binary("equal", "Is equal to", CONDITIONS, PortType.BOOL, "0", "Are the numbers the same?");
        binary("not_equal", "Is not equal to", CONDITIONS, PortType.BOOL, "0", "Are the numbers different?");
        value("between", "Between", CONDITIONS, PortType.BOOL, "Is A from Low to High, inclusive?",
            number("a", "A", "0"), number("low", "Low", "0"), number("high", "High", "10"));
        value("text_is", "Text is", CONDITIONS, PortType.BOOL, "Is the text exactly this?",
            text("text", "Text", null), text("value", "Is", "AirStrike"));
        value("text_contains", "Text contains", CONDITIONS, PortType.BOOL,
            "Does the text contain this? Attack matches CorridorAttack and ObjectiveAttack.",
            text("text", "Text", null), text("part", "Contains", "Attack"));
        value("and", "Both are true", CONDITIONS, PortType.BOOL, "Yes when both are yes.", bool("a", "A", null), bool("b", "B", null));
        value("or", "Either is true", CONDITIONS, PortType.BOOL, "Yes when either is yes.", bool("a", "A", null), bool("b", "B", null));
        value("xor", "Exactly one", CONDITIONS, PortType.BOOL, "Yes when one is yes and the other is not.",
            bool("a", "A", null), bool("b", "B", null));
        value("not", "Not", CONDITIONS, PortType.BOOL, "Turns yes into no.", bool("a", "A", null));
        value("pick", "Pick number", CONDITIONS, PortType.NUMBER, "One number when yes, another when no.",
            bool("if", "If", null), number("then", "Then", "1"), number("else", "Else", "0"));
        value("pick_text", "Pick text", CONDITIONS, PortType.TEXT, "One text when yes, another when no.",
            bool("if", "If", null), text("then", "Then", ""), text("else", "Else", ""));
        value("pick_flag", "Pick yes/no", CONDITIONS, PortType.BOOL, "One answer when yes, another when no.",
            bool("if", "If", null), bool("then", "Then", "true"), bool("else", "Else", "false"));

        binary("add", "Add", MATHS, PortType.NUMBER, "1", "A + B");
        binary("subtract", "Subtract", MATHS, PortType.NUMBER, "1", "A - B");
        binary("multiply", "Multiply", MATHS, PortType.NUMBER, "2", "A x B");
        binary("divide", "Divide", MATHS, PortType.NUMBER, "2", "A / B. Dividing by zero gives zero.");
        binary("remainder", "Remainder", MATHS, PortType.NUMBER, "2", "What is left after dividing A by B.");
        binary("power", "Power", MATHS, PortType.NUMBER, "2", "A to the power of B.");
        binary("min", "Smaller of", MATHS, PortType.NUMBER, "1", "The smaller of A and B.");
        binary("max", "Larger of", MATHS, PortType.NUMBER, "1", "The larger of A and B.");
        value("negate", "Negate", MATHS, PortType.NUMBER, "-A", number("a", "A", "0"));
        value("absolute", "Absolute", MATHS, PortType.NUMBER, "A without its sign.", number("a", "A", "0"));
        value("round", "Round", MATHS, PortType.NUMBER, "A to the nearest whole number.", number("a", "A", "0"));
        value("round_down", "Round down", MATHS, PortType.NUMBER, "The whole number below A.", number("a", "A", "0"));
        value("round_up", "Round up", MATHS, PortType.NUMBER, "The whole number above A.", number("a", "A", "0"));
        value("clamp", "Clamp", MATHS, PortType.NUMBER, "A, kept from Low to High.",
            number("a", "A", "0"), number("low", "Low", "0"), number("high", "High", "10"));
    }

    /** One event node per line of events.tsv. Mirrors the output order the runner uses. */
    private static void events() {
        InputStream stream = NodeCatalog.class.getResourceAsStream("/wml/events.tsv");
        if (stream == null) return;     // reported by LoaderInstaller.loaderAvailable()
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#") || line.isBlank()) continue;
                String[] f = line.split("\t", -1);
                String hook = f[0], group = f[1], subject = f[2], result = f[5];
                List<Port> outputs = new ArrayList<>();
                int offers = 0;
                if (subject.equals("mission")) {
                    offers = MISSION_TYPE | UNITS | STATE | PLAYER;
                    outputs.add(new Port("mission_type", "Mission type", PortType.TEXT, null));
                    outputs.add(new Port("units", "Units", PortType.NUMBER, null));
                    outputs.add(new Port("state", "State", PortType.TEXT, null));
                    outputs.add(new Port("player", "Player", PortType.NUMBER, null));
                } else if (subject.equals("brain") || subject.equals("engine")) {
                    offers = PLAYER;
                    outputs.add(new Port("player", "Player", PortType.NUMBER, null));
                    outputs.add(new Port("missions", "Missions", PortType.NUMBER, null));
                } else if (subject.equals("descriptor")) {
                    offers = MISSION_TYPE;
                    outputs.add(new Port("mission_type", "Mission type", PortType.TEXT, null));
                }
                if (f[3].equals("1")) outputs.add(new Port("object_type", "Object type", PortType.TEXT, null));
                if (!f[4].isEmpty())
                    for (String scalar : f[4].split(",")) {
                        String name = scalar.substring(0, scalar.indexOf(':'));
                        boolean dup = outputs.stream().anyMatch(p -> p.name().equals(name));
                        String portName = dup ? "arg_" + name : name;
                        String label = dup ? capital(name.replace('_', ' ')) + " (arg)" : capital(name.replace('_', ' '));
                        outputs.add(new Port(portName, label, PortType.NUMBER, null));
                    }
                if (!result.isEmpty())
                    outputs.add(new Port("result", "Result", result.equals("bool") ? PortType.BOOL : PortType.NUMBER, null));
                String help = (f[6].equals("1") ? "VERY BUSY: runs thousands of times a second. " : "") + f[7];
                put(new NodeType("on_" + hook, eventTitle(hook), EVENTS + group, help, Kind.EVENT,
                    List.of(), List.copyOf(outputs), List.of("then"), 0, offers, List.of()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String eventTitle(String hook) {
        return switch (hook) {
            case "Mission_UpdateRunning" -> "While a mission is under way";
            case "Mission_Launch" -> "When a mission sets off";
            case "Mission_Initialize" -> "When a mission is planned";
            default -> "On " + hook.replace("_", ": ");
        };
    }

    private static String capital(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private NodeCatalog() {
    }

    public static NodeType get(String id) {
        return TYPES.get(id);
    }

    public static List<NodeType> all() {
        return new ArrayList<>(TYPES.values());
    }
}
