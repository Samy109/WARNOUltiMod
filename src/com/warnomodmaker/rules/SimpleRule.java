package com.warnomodmaker.rules;

import java.util.ArrayList;
import java.util.List;

/** A rule said in three plain choices: which units or weapons, what about them, and by how much. */
public final class SimpleRule {
    public record Target(String label, String file, List<DataRule.Condition> conditions) {
        @Override
        public String toString() {
            return label;
        }
    }

    public record Stat(String label, String property) {
        @Override
        public String toString() {
            return label;
        }
    }

    public static final String RAISE = "Raise by %", LOWER = "Lower by %", SET = "Set to", ADD = "Add";
    public static final List<String> WAYS = List.of(RAISE, LOWER, SET, ADD);

    private static final List<Stat> UNIT_STATS = List.of(new Stat("Price", DataRule.PRICE),
        new Stat("Health", "MaxPhysicalDamages"), new Stat("Top speed", "MaxSpeedInKmph"),
        new Stat("Concealment", "UnitConcealmentBonus"), new Stat("Chance to identify enemies", "IdentifyBaseProbability"),
        new Stat("Time to arrive", "ProductionTime"));
    private static final List<Stat> WEAPON_STATS = List.of(new Stat("Range against ground", "MaximumRangeGRU"),
        new Stat("Range against helicopters", "MaximumRangeHelicopterGRU"),
        new Stat("Range against planes", "MaximumRangeAirplaneGRU"), new Stat("Damage", "PhysicalDamages"),
        new Stat("Suppression", "SuppressDamages"), new Stat("Aiming time", "AimingTime"),
        new Stat("Reload time", "TimeBetweenTwoSalvos"), new Stat("Supply cost to rearm", "SupplyCost"));

    public static List<Target> targets() {
        List<Target> out = new ArrayList<>();
        for (RuleLibrary.Group g : RuleLibrary.UNIT_GROUPS) out.add(target(g, DataRule.UNITS));
        for (RuleLibrary.Group g : RuleLibrary.WEAPONS) out.add(target(g, DataRule.AMMO));
        for (RuleLibrary.Group g : RuleLibrary.MISSILES) out.add(target(g, DataRule.MISSILES));
        return out;
    }

    private static Target target(RuleLibrary.Group g, String file) {
        List<DataRule.Condition> conditions = new ArrayList<>();
        conditions.add(new DataRule.Condition(g.field(), g.op(), g.value()));
        if (g.label().equals("AFVs")) conditions.add(new DataRule.Condition("tag", "is not", "Char_Standard"));
        // "Rocket artillery" is both a kind of unit and a kind of weapon.
        String label = file.equals(DataRule.UNITS) ? g.label() : "Weapons: " + g.label();
        return new Target(label, file, conditions);
    }

    public static List<Stat> stats(String file) {
        return file.equals(DataRule.UNITS) ? UNIT_STATS : WEAPON_STATS;
    }

    /** The target a rule was written for, or null when its conditions are its own. */
    public static Target targetOf(DataRule rule) {
        for (Target t : targets())
            if (t.file().equals(rule.file) && t.conditions().equals(rule.conditions)) return t;
        return null;
    }

    public static Stat statOf(DataRule rule) {
        if (rule.changes.size() != 1) return null;
        for (Stat s : stats(rule.file))
            if (s.property().equals(rule.changes.get(0).property())) return s;
        return null;
    }

    /** How and how much, as {way, number}; null when it cannot be said that way. */
    public static String[] amountOf(DataRule rule) {
        if (rule.changes.size() != 1) return null;
        DataRule.Change c = rule.changes.get(0);
        if (c.op().equals("set")) return new String[]{SET, c.value()};
        if (c.op().equals("add")) return new String[]{ADD, c.value()};
        try {
            double percent = (Double.parseDouble(c.value()) - 1) * 100;
            return new String[]{percent < 0 ? LOWER : RAISE, number(Math.abs(percent))};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Throws NumberFormatException when {@code amount} is not a number. */
    public static DataRule.Change change(Stat stat, String way, String amount) {
        double value = Double.parseDouble(amount.trim().replace(',', '.'));
        return switch (way) {
            case RAISE -> new DataRule.Change("multiply", stat.property(), number(1 + value / 100));
            case LOWER -> new DataRule.Change("multiply", stat.property(), number(Math.max(0, 1 - value / 100)));
            case SET -> new DataRule.Change("set", stat.property(), number(value));
            default -> new DataRule.Change("add", stat.property(), number(value));
        };
    }

    private static String number(double value) {
        return java.math.BigDecimal.valueOf(Math.round(value * 10000) / 10000.0).stripTrailingZeros().toPlainString();
    }

    private SimpleRule() {
    }
}
