package com.warnomodmaker.rules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Data rule tests. Optional argument: the WARNO folder, to run every library rule against the game's real data. */
public final class DataRuleTest {
    private static int failed;

    private static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    private static final String SAMPLE = """
        export Tank_A is TEntityDescriptor\r
        (\r
            TagSet = [ "AllUnits", "Char" ]\r
            MaxPhysicalDamages = 10   // keep me\r
            Range = ((2600) * Metre)\r
            MaxSpeedInKmph = 60.0,\r
            Cost = MAP [ ($/GFX/Resources/Resource_CommandPoints, 200), ]\r
        )\r
        export Inf_B is TEntityDescriptor\r
        (\r
            TagSet = [ "AllUnits", "Infanterie" ]\r
            MaxPhysicalDamages = 4\r
            CanTarget = [ "Char" ]\r
        )\r
        """;

    private static DataRule rule(String field, String value, String op, String property, String number) {
        DataRule r = new DataRule();
        r.conditions.add(new DataRule.Condition(field, "is", value));
        r.changes.add(new DataRule.Change(op, property, number));
        return r;
    }

    public static void main(String[] args) throws Exception {
        DataRule.Result tough = rule("tag", "Char", "multiply", "MaxPhysicalDamages", "1.5").apply(SAMPLE);
        check(tough.matched() == 1 && tough.edits().size() == 1, "one tank matched");
        check(tough.text().equals(SAMPLE.replace("= 10   // keep me", "= 15   // keep me")), "only the number changed");
        check(rule("tag", "Char", "multiply", "Range", "2").apply(SAMPLE).text().contains("((5200) * Metre)"), "units kept");
        check(rule("tag", "Char", "multiply", "MaxSpeedInKmph", "0.5").apply(SAMPLE).text().contains("= 30.0,"), "comma kept");
        check(rule("tag", "Char", "multiply", DataRule.PRICE, "0.5").apply(SAMPLE).text()
            .contains("Resource_CommandPoints, 100)"), "price changed");
        check(rule("name", "Inf_B", "set", "MaxPhysicalDamages", "9").apply(SAMPLE).text().contains("= 9\r"), "set by name");
        check(rule("MaxPhysicalDamages", "4", "add", "MaxPhysicalDamages", "1").apply(SAMPLE).edits().size() == 1,
            "condition on a value");
        check(rule("tag", "Nothing", "set", "MaxPhysicalDamages", "1").apply(SAMPLE).text().equals(SAMPLE), "no match, no change");

        DataRule saved = rule("tag", "Char", "multiply", "Range", "2");
        check(DataRule.read(saved.write()).write().equals(saved.write()), "rule file round trip");
        try {
            DataRule.read("wmlrules 1\nfile ../../x.ndf\n");
            check(false, "a path outside GameData is refused");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        Path mod = Files.createTempDirectory("mod");
        Path file = mod.resolve(DataRule.UNITS);
        Files.createDirectories(file.getParent());
        Files.writeString(file, SAMPLE);
        List<DataRule> twice = List.of(rule("tag", "Char", "multiply", "MaxPhysicalDamages", "2"));
        DataModBuilder.applyTo(mod, twice);
        DataModBuilder.applyTo(mod, twice);
        check(Files.readString(file).contains("= 20   //"), "rebuilding does not compound");
        DataModBuilder.applyTo(mod, List.of(rule("tag", "Infanterie", "set", "MaxPhysicalDamages", "7")));
        check(Files.readString(file).contains("= 10   //"), "a removed rule is undone");

        long data = RuleLibrary.entries().stream().filter(RuleLibrary.Entry::isData).count();
        long match = RuleLibrary.entries().size() - data;
        System.out.println("library: " + data + " data rules, " + match + " match rules");
        for (RuleLibrary.Entry e : RuleLibrary.entries()) {
            if (e.isData()) check(e.data().get().problem() == null, e.title() + " is complete");
            else check(e.graph().get().problems().isEmpty(), e.title() + " is a finished graph");
        }

        if (args.length > 0) againstGame(Path.of(args[0]));
        System.out.println(failed == 0 ? "all data rule tests passed" : failed + " data rule test(s) FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    /** Every library rule on its own against the real files: those that change nothing are listed. */
    private static void againstGame(Path warno) throws IOException {
        java.util.Map<String, String> texts = new java.util.HashMap<>();
        int works = 0;
        StringBuilder empty = new StringBuilder();
        for (RuleLibrary.Entry e : RuleLibrary.entries()) {
            if (!e.isData()) continue;
            DataRule r = e.data().get();
            String text = texts.get(r.file);
            if (text == null) texts.put(r.file, text = DataModBuilder.vanilla(warno, r.file));
            if (r.apply(text).edits().isEmpty()) empty.append("\n  ").append(e.title());
            else works++;
        }
        System.out.println("against the game: " + works + " data rules change something; nothing for:" + empty);
    }
}
