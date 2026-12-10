package com.warnomodmaker.rules;

import com.warnomodmaker.nodes.EasyBuilder;
import com.warnomodmaker.nodes.NodeGraph;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The ready-made rules, sorted into folders. Data entries change NDF values; match entries are behaviour graphs. */
public final class RuleLibrary {
    /** Exactly one of {@code data} and {@code graph} is set. {@code folder} uses "/" between levels. */
    public record Entry(String folder, String title, String description, Supplier<DataRule> data,
                        Supplier<NodeGraph> graph) {
        public boolean isData() {
            return data != null;
        }
    }

    record Group(String folder, String label, String field, String op, String value) {
    }

    record Tweak(String label, String property, String op, String value, String help) {
    }

    static final Group[] UNIT_GROUPS = {
        new Group("All units", "All units", "tag", "is", "AllUnits"),
        new Group("Infantry", "Infantry", "tag", "is", "Infanterie"),
        new Group("Infantry", "Recon infantry", "tag", "is", "Infanterie_Reco"),
        new Group("Infantry", "Anti-tank infantry", "tag", "is", "Infanterie_AT"),
        new Group("Infantry", "Anti-air infantry", "tag", "is", "Infanterie_AA"),
        new Group("Armour", "Tanks", "tag", "is", "Char_Standard"),
        new Group("AFVs", "AFVs", "tag", "is", "Char"),
        new Group("AFVs", "IFVs and armed carriers", "tag", "is", "Vehicule_Transport_Arme"),
        new Group("AFVs", "Recon AFVs", "tag", "is", "Char_Reco"),
        new Group("Armour", "Command tanks", "tag", "is", "Char_CMD"),
        new Group("Armour", "Heavy tanks", "tag", "is", "SM_charLourd"),
        new Group("Armour", "Tank destroyers", "tag", "is", "ChasseurDeChar"),
        new Group("Vehicles", "Vehicles", "tag", "is", "Vehicule"),
        new Group("Vehicles", "Recon vehicles", "tag", "is", "Vehicule_Reco"),
        new Group("Vehicles", "Transports", "tag", "is", "Vehicule_Transport"),
        new Group("Vehicles", "Supply vehicles", "tag", "is", "Vehicule_Logistique"),
        new Group("Support", "Artillery", "tag", "is", "Artillerie"),
        new Group("Support", "Rocket artillery", "tag", "is", "Artillerie_MLRS"),
        new Group("Support", "Anti-air guns and missiles", "tag", "is", "Canon_AA"),
        new Group("Command and recon", "Command units", "tag", "is", "Commandant"),
        new Group("Command and recon", "Recon units", "tag", "is", "Reco"),
        new Group("Air", "Helicopters", "tag", "is", "Helo"),
        new Group("Air", "Gunships", "tag", "is", "Helo_Gunship"),
        new Group("Air", "Planes", "tag", "is", "Avion"),
        new Group("Air", "Bombers", "tag", "is", "Avion_Bombardier"),
        new Group("Air", "Fighters", "tag", "is", "Avion_Chasseur"),
    };

    static final Tweak[] UNIT_TWEAKS = {
        new Tweak("cost 25% less", DataRule.PRICE, "multiply", "0.75", "Cheaper to call in."),
        new Tweak("cost 25% more", DataRule.PRICE, "multiply", "1.25", "More expensive to call in."),
        new Tweak("take 50% more hits", "MaxPhysicalDamages", "multiply", "1.5", "More health."),
        new Tweak("are 25% faster", "MaxSpeedInKmph", "multiply", "1.25", "Top speed on the ground."),
        new Tweak("are harder to spot", "UnitConcealmentBonus", "multiply", "1.5", "Concealment."),
        new Tweak("identify enemies twice as well", "IdentifyBaseProbability", "multiply", "2", "Chance to identify."),
        new Tweak("arrive twice as fast", "ProductionTime", "multiply", "0.5", "Time before the unit arrives."),
    };

    static final Group[] WEAPONS = {
        new Group("Guns", "Tank and field guns", "name", "starts with", "Ammo_Canon"),
        new Group("Guns", "Autocannons", "name", "starts with", "Ammo_AutoCanon"),
        new Group("Small arms", "Machine guns", "name", "starts with", "Ammo_MMG"),
        new Group("Small arms", "Heavy machine guns", "name", "starts with", "Ammo_HMG"),
        new Group("Small arms", "Rifles and light machine guns", "name", "starts with", "Ammo_FM"),
        new Group("Small arms", "Sniper rifles", "name", "starts with", "Ammo_Sniper"),
        new Group("Small arms", "Infantry rocket launchers", "name", "starts with", "Ammo_RocketInf"),
        new Group("Indirect fire", "Howitzers", "name", "starts with", "Ammo_Howz"),
        new Group("Indirect fire", "Mortars", "name", "starts with", "Ammo_Mort"),
        new Group("Indirect fire", "Rocket artillery", "name", "starts with", "Ammo_RocketArt"),
        new Group("Air and anti-air", "Anti-air guns", "name", "starts with", "Ammo_DCA"),
        new Group("Air and anti-air", "Bombs", "name", "starts with", "Ammo_Bomb"),
        new Group("Air and anti-air", "Air-launched rockets", "name", "starts with", "Ammo_RocketAir"),
    };

    static final Group[] MISSILES = {
        new Group("Missiles", "Anti-tank missiles", "name", "starts with", "Ammo_ATGM"),
        new Group("Missiles", "Air-to-ground missiles", "name", "starts with", "Ammo_AGM"),
        new Group("Missiles", "Air-to-air missiles", "name", "starts with", "Ammo_AA_"),
        new Group("Missiles", "Surface-to-air missiles", "name", "starts with", "Ammo_SAM"),
        new Group("Missiles", "Shoulder-fired air defence", "name", "starts with", "Ammo_MANPAD"),
    };

    static final Tweak[] WEAPON_TWEAKS = {
        new Tweak("reach 25% further (ground)", "MaximumRangeGRU", "multiply", "1.25", "Range against ground."),
        new Tweak("reach 25% further (helicopters)", "MaximumRangeHelicopterGRU", "multiply", "1.25", "Range against helicopters."),
        new Tweak("reach 25% further (planes)", "MaximumRangeAirplaneGRU", "multiply", "1.25", "Range against planes."),
        new Tweak("hit 25% harder", "PhysicalDamages", "multiply", "1.25", "Damage."),
        new Tweak("suppress 50% more", "SuppressDamages", "multiply", "1.5", "Suppression."),
        new Tweak("aim twice as fast", "AimingTime", "multiply", "0.5", "Time to aim."),
        new Tweak("reload 30% faster", "TimeBetweenTwoSalvos", "multiply", "0.7", "Time between salvos."),
        new Tweak("use 50% less supply", "SupplyCost", "multiply", "0.5", "Supply needed to rearm."),
    };

    /** Leaves out pairings that have nothing to change in the game's data (a howitzer has no range against planes). */
    private static boolean applies(String weapons, String tweak) {
        boolean antiAir = weapons.equals("Anti-air guns") || weapons.equals("Air-to-air missiles")
            || weapons.equals("Surface-to-air missiles") || weapons.equals("Shoulder-fired air defence");
        if (tweak.contains("(planes)"))
            return antiAir || weapons.equals("Heavy machine guns");
        if (tweak.contains("(helicopters)"))
            return antiAir || weapons.equals("Autocannons") || weapons.contains("achine guns")
                || weapons.equals("Rifles and light machine guns") || weapons.equals("Sniper rifles");
        if (tweak.contains("(ground)"))
            return !(weapons.equals("Air-to-air missiles") || weapons.equals("Surface-to-air missiles")
                || weapons.equals("Shoulder-fired air defence"));
        return !(tweak.startsWith("aim ") && (weapons.equals("Bombs") || weapons.equals("Air-to-air missiles")));
    }

    private static void dataEntries(List<Entry> out, String root, String file, Group[] groups, Tweak[] tweaks) {
        for (Group g : groups)
            for (Tweak t : tweaks) {
                if (!applies(g.label(), t.label())) continue;
                String title = g.label() + " " + t.label();
                out.add(new Entry(root + "/" + g.folder() + "/" + g.label(), title,
                    t.help() + " Changes " + t.property() + " for " + g.label().toLowerCase()
                        + ". You can alter the number after adding it.", () -> {
                    DataRule rule = new DataRule();
                    rule.name = title;
                    rule.file = file;
                    rule.conditions.add(new DataRule.Condition(g.field(), g.op(), g.value()));
                    // The game files everything armoured under "Char"; AFVs are the ones that are not battle tanks.
                    if (g.label().equals("AFVs"))
                        rule.conditions.add(new DataRule.Condition("tag", "is not", "Char_Standard"));
                    rule.changes.add(new DataRule.Change(t.op(), t.property(), t.value()));
                    return rule;
                }, null));
            }
    }

    private static void match(List<Entry> out, String folder, String title, int recipe, Integer... answers) {
        EasyBuilder.Recipe r = EasyBuilder.recipes().get(recipe);
        out.add(new Entry("During the match/" + folder, title, r.description(), null, () -> {
            NodeGraph graph = r.build().apply(List.of(answers));
            graph.name = title;
            return graph;
        }));
    }

    private static final List<Entry> ENTRIES = build();

    private static List<Entry> build() {
        List<Entry> out = new ArrayList<>();
        match(out, "Tempo", "A few more attacks", 0, 130);
        match(out, "Tempo", "Twice as many attacks", 0, 200);
        match(out, "Tempo", "Attack with at least 6 units", 1, 6);
        match(out, "Tempo", "Attack with at least 12 units", 1, 12);
        match(out, "Tempo", "A second wave, sometimes", 6, 35);
        match(out, "Tempo", "A second wave, always", 6, 100);
        match(out, "Restrictions", "No air strikes for 10 minutes", 2, 0, 10);
        match(out, "Restrictions", "No air strikes at all", 2, 0, 0);
        match(out, "Restrictions", "No artillery for 10 minutes", 2, 1, 10);
        match(out, "Restrictions", "No artillery at all", 2, 1, 0);
        match(out, "Restrictions", "No air reconnaissance", 2, 2, 0);
        match(out, "Restrictions", "No supply missions for 5 minutes", 2, 5, 5);
        match(out, "Tactics", "Save badly hurt attacks", 3, 35);
        match(out, "Tactics", "Hunt enemies close by", 4, 0, 20);
        match(out, "Tactics", "Hunt enemies far and wide", 4, 2, 30);
        match(out, "Tactics", "Flank from the west", 5, 0, 1);
        match(out, "Tactics", "Flank from the east", 5, 1, 1);
        match(out, "Tactics", "Flank from the south", 5, 2, 1);
        match(out, "Tactics", "Flank from the north", 5, 3, 1);
        match(out, "Tactics", "Very careful routes", 8, 300);
        match(out, "Tactics", "Reckless routes", 8, 60);
        match(out, "Difficulty", "Everyone takes half damage", 7, 50);
        match(out, "Difficulty", "Deadly: damage up 50%", 7, 150);
        dataEntries(out, "Game data/Units", DataRule.UNITS, UNIT_GROUPS, UNIT_TWEAKS);
        dataEntries(out, "Game data/Weapons", DataRule.AMMO, WEAPONS, WEAPON_TWEAKS);
        dataEntries(out, "Game data/Weapons", DataRule.MISSILES, MISSILES, WEAPON_TWEAKS);
        return List.copyOf(out);
    }

    public static List<Entry> entries() {
        return ENTRIES;
    }

    private RuleLibrary() {
    }
}
