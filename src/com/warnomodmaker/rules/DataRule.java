package com.warnomodmaker.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "In this file, for everything that matches these conditions, change these values." Only the text of a changed value
 * is replaced; the rest of the file stays byte for byte.
 */
public final class DataRule {
    public static final String UNITS = "GameData/Generated/Gameplay/TacticalUnits.ndf";
    public static final String AMMO = "GameData/Generated/Gameplay/Gfx/Ammunition.ndf";
    public static final String MISSILES = "GameData/Generated/Gameplay/Gfx/AmmunitionMissiles.ndf";
    public static final List<String> FILES = List.of(UNITS, AMMO, MISSILES,
        "GameData/Generated/Gameplay/Gfx/WeaponDescriptor.ndf",
        "GameData/Generated/Gameplay/Gfx/BuildingDescriptors.ndf",
        "GameData/Generated/Gameplay/Gfx/SmokeDescriptor.ndf",
        "GameData/Generated/Gameplay/Gfx/ExperienceLevels.ndf",
        "GameData/Generated/Gameplay/Decks/Divisions.ndf");
    /** Not a real property name: a unit's price in command points. */
    public static final String PRICE = "CommandPoints";
    public static final List<String> FIELDS = List.of("name", "tag", "text");
    public static final List<String> OPS = List.of("contains", "starts with", "is", "is not", "does not contain",
        "more than", "less than");
    public static final List<String> CHANGES = List.of("multiply", "set", "add");

    /** {@code field} is "name", "tag", "text" (anywhere in the object) or a property name. */
    public record Condition(String field, String op, String value) {
    }

    public record Change(String op, String property, String value) {
    }

    /** One value that would change. */
    public record Edit(String object, String property, String before, String after, int start, int end) {
    }

    public record Result(String text, int matched, List<Edit> edits, int skipped) {
    }

    public String name = "New data rule";
    public String file = UNITS;
    public final List<Condition> conditions = new ArrayList<>();
    public final List<Change> changes = new ArrayList<>();

    private static final Pattern DECLARATION =
        Pattern.compile("(?m)^(?:export[ \\t]+)?([A-Za-z_]\\w*)[ \\t]+is[ \\t]+\\w+");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    /** A number, or a number with a unit such as ((2600) * Metre). */
    private static final Pattern NUMERIC = Pattern.compile("\\(*\\s*-?\\d+(\\.\\d+)?\\s*\\)*(\\s*\\*\\s*\\w+\\s*\\)*)?");

    private static Pattern property(String name) {
        if (name.equals(PRICE))
            return Pattern.compile("Resource_CommandPoints[ \\t]*,[ \\t]*(\\d+)");
        return Pattern.compile("(?<![\\w.])" + Pattern.quote(name) + "[ \\t]*=[ \\t]*([^\\r\\n\\[]*?)[ \\t]*,?[ \\t]*(?=//|\\r|\\n|$)");
    }

    private static List<String> values(String body, String name) {
        List<String> found = new ArrayList<>();
        Matcher m = property(name).matcher(body);
        while (m.find()) found.add(m.group(1).trim());
        return found;
    }

    private static String unquote(String text) {
        if (text.length() > 1 && (text.charAt(0) == '\'' || text.charAt(0) == '"')
            && text.charAt(text.length() - 1) == text.charAt(0))
            return text.substring(1, text.length() - 1);
        return text;
    }

    private static boolean test(String actual, String op, String wanted) {
        String a = unquote(actual);
        return switch (op) {
            case "contains" -> a.toLowerCase().contains(wanted.toLowerCase());
            case "does not contain" -> !a.toLowerCase().contains(wanted.toLowerCase());
            case "starts with" -> a.toLowerCase().startsWith(wanted.toLowerCase());
            case "is" -> a.equalsIgnoreCase(wanted);
            case "is not" -> !a.equalsIgnoreCase(wanted);
            case "more than", "less than" -> {
                Matcher x = NUMBER.matcher(a);
                Matcher y = NUMBER.matcher(wanted);
                yield x.find() && y.find() && (op.equals("more than")
                    ? Double.parseDouble(x.group()) > Double.parseDouble(y.group())
                    : Double.parseDouble(x.group()) < Double.parseDouble(y.group()));
            }
            default -> false;
        };
    }

    private static final Pattern TAG_SET = Pattern.compile("TagSet[ \\t]*=[ \\t\\r\\n]*\\[([^\\]]*)\\]");

    private static String tagSet(String body) {
        StringBuilder tags = new StringBuilder();
        Matcher m = TAG_SET.matcher(body);
        while (m.find()) tags.append(m.group(1)).append('\n');
        return tags.toString();
    }

    private boolean matches(String name, String body) {
        for (Condition c : conditions) {
            boolean ok = switch (c.field()) {
                case "name" -> test(name, c.op(), c.value());
                case "text" -> test(body, c.op(), c.value());
                case "tag" -> {
                    // Only the object's own tag list: the same words appear elsewhere, naming what it can target.
                    String tags = tagSet(body);
                    boolean has = tags.contains("\"" + c.value() + "\"") || tags.contains("'" + c.value() + "'");
                    yield c.op().equals("is not") || c.op().equals("does not contain") ? !has : has;
                }
                default -> values(body, c.field()).stream().anyMatch(v -> test(v, c.op(), c.value()));
            };
            if (!ok) return false;
        }
        return true;
    }

    private static String format(double number, boolean whole) {
        if (whole) return Long.toString(Math.round(number));
        String text = String.format(java.util.Locale.ROOT, "%.6f", number).replaceAll("0+$", "");
        return text.endsWith(".") ? text + "0" : text;
    }

    /** The new text of a value, or null if the change cannot be applied to it. */
    static String changed(String before, Change change) {
        if (change.op().equals("set")) {
            Matcher m = NUMBER.matcher(before);
            // Setting a number keeps its unit: ((2600) * Metre) stays a distance.
            if (NUMERIC.matcher(before).matches() && NUMBER.matcher(change.value()).matches() && m.find())
                return before.substring(0, m.start()) + change.value() + before.substring(m.end());
            return change.value();
        }
        Matcher m = NUMBER.matcher(before);
        if (!NUMERIC.matcher(before).matches() || !m.find() || !NUMBER.matcher(change.value()).matches()) return null;
        double old = Double.parseDouble(m.group());
        double by = Double.parseDouble(change.value());
        double now = change.op().equals("multiply") ? old * by : old + by;
        boolean whole = !m.group().contains(".");
        return before.substring(0, m.start()) + format(now, whole) + before.substring(m.end());
    }

    /** What this rule does to a file's text. */
    public Result apply(String text) {
        List<int[]> starts = new ArrayList<>();
        List<String> names = new ArrayList<>();
        Matcher d = DECLARATION.matcher(text);
        while (d.find()) {
            starts.add(new int[]{d.start()});
            names.add(d.group(1));
        }
        List<Edit> edits = new ArrayList<>();
        int matched = 0, skipped = 0;
        for (int i = 0; i < starts.size(); i++) {
            int from = starts.get(i)[0];
            int to = i + 1 < starts.size() ? starts.get(i + 1)[0] : text.length();
            String body = text.substring(from, to);
            if (!matches(names.get(i), body)) continue;
            matched++;
            for (Change change : changes) {
                Matcher m = property(change.property()).matcher(body);
                while (m.find()) {
                    String before = m.group(1).trim();
                    if (before.isEmpty() || before.endsWith("(")) continue;
                    String after = changed(before, change);
                    if (after == null) {
                        skipped++;
                        continue;
                    }
                    if (!after.equals(before))
                        edits.add(new Edit(names.get(i), change.property(), before, after, from + m.start(1),
                            from + m.start(1) + m.group(1).stripTrailing().length()));
                }
            }
        }
        edits.sort((a, b) -> Integer.compare(a.start(), b.start()));
        StringBuilder out = new StringBuilder(text);
        int last = Integer.MAX_VALUE;
        for (int i = edits.size() - 1; i >= 0; i--) {
            Edit e = edits.get(i);
            if (e.end() > last) continue;           // two changes to one value: the later one in the rule wins
            out.replace(e.start(), e.end(), e.after());
            last = e.start();
        }
        return new Result(out.toString(), matched, edits, skipped);
    }

    // ---- saving ---------------------------------------------------------------

    private static String clean(String text) {
        return text.replace("|", "/").replace("\r", " ").replace("\n", " ").trim();
    }

    public String write() {
        StringBuilder s = new StringBuilder("wmlrules 1\n");
        s.append("name ").append(clean(name)).append('\n');
        s.append("file ").append(clean(file)).append('\n');
        for (Condition c : conditions)
            s.append("where ").append(clean(c.field())).append('|').append(clean(c.op())).append('|')
                .append(clean(c.value())).append('\n');
        for (Change c : changes)
            s.append("do ").append(clean(c.op())).append('|').append(clean(c.property())).append('|')
                .append(clean(c.value())).append('\n');
        return s.toString();
    }

    public static DataRule read(String text) {
        DataRule rule = new DataRule();
        List<String> lines = text.lines().toList();
        if (lines.isEmpty() || !lines.get(0).trim().equals("wmlrules 1"))
            throw new IllegalArgumentException("Not a data rule file.");
        for (String line : lines.subList(1, lines.size())) {
            int space = line.indexOf(' ');
            if (space < 0) continue;
            String key = line.substring(0, space), rest = line.substring(space + 1);
            String[] part = rest.split("\\|", -1);
            if (key.equals("name")) rule.name = rest.trim();
            else if (key.equals("file")) rule.file = rest.trim();
            else if (key.equals("where") && part.length == 3) rule.conditions.add(new Condition(part[0], part[1], part[2]));
            else if (key.equals("do") && part.length == 3) rule.changes.add(new Change(part[0], part[1], part[2]));
        }
        // A rule file someone sent must not reach outside the mod's data.
        String path = rule.file.replace('\\', '/');
        if (!path.startsWith("GameData/") || path.contains("..") || !path.endsWith(".ndf"))
            throw new IllegalArgumentException("A data rule may only change .ndf files under GameData.");
        return rule;
    }

    /** Why the rule cannot be built, or null. */
    /** The rule as a sentence. */
    public String describe() {
        StringBuilder out = new StringBuilder("In ").append(file.substring(file.lastIndexOf('/') + 1));
        out.append(conditions.isEmpty() ? ", for everything" : ", for everything where ");
        for (int i = 0; i < conditions.size(); i++)
            out.append(i > 0 ? " and " : "").append(conditions.get(i).field()).append(' ')
                .append(conditions.get(i).op()).append(' ').append(conditions.get(i).value());
        out.append(": ");
        for (int i = 0; i < changes.size(); i++) {
            Change c = changes.get(i);
            out.append(i > 0 ? ", and " : "").append(switch (c.op()) {
                case "multiply" -> "multiply " + c.property() + " by " + c.value();
                case "add" -> "add " + c.value() + " to " + c.property();
                default -> "set " + c.property() + " to " + c.value();
            });
        }
        return out.append('.').toString();
    }

    public String problem() {
        if (changes.isEmpty()) return "Add at least one change.";
        for (Change c : changes) {
            if (c.property().isBlank() || c.value().isBlank()) return "Every change needs a value name and a number.";
            if (!c.op().equals("set") && !NUMBER.matcher(c.value()).matches())
                return "\"" + c.value() + "\" is not a number.";
        }
        for (Condition c : conditions)
            if (c.field().isBlank() || c.value().isBlank()) return "Fill in or remove the empty condition.";
        return null;
    }
}
