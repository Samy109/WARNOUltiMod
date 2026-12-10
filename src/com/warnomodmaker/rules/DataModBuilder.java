package com.warnomodmaker.rules;

import com.warnomodmaker.combine.ActivatedMods;
import com.warnomodmaker.combine.Cancel;
import com.warnomodmaker.combine.Models.WarnoPaths;
import com.warnomodmaker.combine.ProcessRunner;
import com.warnomodmaker.combine.PythonLocator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Turns data rules into a WARNO mod of its own. The mod is created by WARNO's tools; the untouched copy of every
 * changed file is kept, so rebuilding starts clean and never compounds, and no other mod is ever touched.
 */
public final class DataModBuilder {
    public static final String MOD_NAME = "UltiMod Rules";
    private static final String MARKER = "ultimod-rules.txt";
    private static final String ORIGINALS = "ultimod-originals";

    /** The game's own copy of a data file, from the SDK's base.zip. */
    public static String vanilla(Path warno, String file) throws IOException {
        Path base = warno.resolve("Mods").resolve("ModData").resolve("base.zip");
        if (!Files.isRegularFile(base))
            throw new IOException("WARNO's mod tools were not found at " + base + ". Check the WARNO folder.");
        try (ZipFile zip = new ZipFile(base.toFile())) {
            ZipEntry entry = zip.getEntry(file);
            if (entry == null) throw new IOException("This WARNO version has no " + file + ".");
            return new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** What each rule would do to the game's own data, in order. */
    public static List<DataRule.Result> preview(Path warno, List<DataRule> rules) throws IOException {
        Map<String, String> texts = new LinkedHashMap<>();
        List<DataRule.Result> results = new ArrayList<>();
        for (DataRule rule : rules) {
            String text = texts.get(rule.file);
            if (text == null) text = vanilla(warno, rule.file);
            DataRule.Result result = rule.apply(text);
            texts.put(rule.file, result.text());
            results.add(result);
        }
        return results;
    }

    /** Applies the rules to a mod's sources, starting from the untouched files every time. */
    static int applyTo(Path modSource, List<DataRule> rules) throws IOException {
        Path originals = modSource.resolve(ORIGINALS);
        if (Files.isDirectory(originals))
            try (Stream<Path> kept = Files.walk(originals)) {
                for (Path file : kept.filter(Files::isRegularFile).toList())
                    Files.copy(file, modSource.resolve(originals.relativize(file)), StandardCopyOption.REPLACE_EXISTING);
            }
        int changed = 0;
        for (DataRule rule : rules) {
            Path target = modSource.resolve(rule.file);
            if (!Files.isRegularFile(target)) throw new IOException("The mod has no " + rule.file + ".");
            Path original = originals.resolve(rule.file);
            if (!Files.exists(original)) {
                Files.createDirectories(original.getParent());
                Files.copy(target, original);
            }
            DataRule.Result result = rule.apply(Files.readString(target, StandardCharsets.UTF_8));
            if (result.edits().isEmpty())
                throw new IOException("\"" + rule.name + "\" changes nothing: check its conditions and value names.");
            Files.writeString(target, result.text(), StandardCharsets.UTF_8);
            changed += result.edits().size();
        }
        return changed;
    }

    /** Creates or refreshes the mod, has WARNO build it and switches it on. Slow: run off the UI thread. */
    public static void build(WarnoPaths paths, List<DataRule> rules, Consumer<String> log) throws IOException {
        for (DataRule rule : rules)
            if (rule.problem() != null) throw new IOException("\"" + rule.name + "\": " + rule.problem());
        preview(paths.warnoRoot, rules).stream().filter(r -> r.edits().isEmpty()).findAny().ifPresent(r -> {
            throw new IllegalStateException("A ticked data rule matches nothing. Open it and press Preview.");
        });
        // Building takes minutes, so it is skipped when neither the rules nor the game have changed.
        StringBuilder wanted = new StringBuilder("Built from data rules by WARNO Mod Maker.\n");
        for (DataRule rule : rules) wanted.append(rule.write()).append('\n');
        Path base = paths.warnoRoot.resolve("Mods").resolve("ModData").resolve("base.zip");
        wanted.append("game data ").append(Files.size(base)).append(" ").append(Files.getLastModifiedTime(base)).append('\n');
        Path built = paths.savedModsRoot.resolve(MOD_NAME).resolve("Config.ini");
        Path stamp = paths.modsRoot.resolve(MOD_NAME).resolve(MARKER);
        if (Files.exists(stamp) && Files.exists(built) && Files.readString(stamp).equals(wanted.toString())) {
            ActivatedMods.activateCombined(paths, MOD_NAME, List.of(), log);
            log.accept("Your data rules have not changed: using the mod already built.");
            return;
        }
        String python = PythonLocator.find(paths.modsRoot, log);
        Path source = paths.modsRoot.resolve(MOD_NAME);
        if (Files.isDirectory(source) && !Files.exists(source.resolve(MARKER)))
            throw new IOException("A mod folder called \"" + MOD_NAME + "\" exists that UltiMod did not make: " + source);
        if (!Files.isDirectory(source)) {
            log.accept("Creating the mod with WARNO's tools...");
            script(python, paths, "CreateNewMod.py", List.of(MOD_NAME), paths.modsRoot, log);
            if (!Files.isDirectory(source)) throw new IOException("WARNO did not create " + source);
            Files.writeString(source.resolve(MARKER), "Built from data rules by WARNO Mod Maker.");
        }
        Files.writeString(source.resolve(MARKER), "Not built yet.");
        log.accept("Changing " + applyTo(source, rules) + " values...");
        log.accept("WARNO is building the mod. This takes a few minutes...");
        script(python, paths, "GenerateMod.py", List.of("WARNO", MOD_NAME), source, log);
        ActivatedMods.activateCombined(paths, MOD_NAME, List.of(), log);
        Files.writeString(stamp, wanted.toString());
        log.accept("Built and switched on: " + MOD_NAME);
    }

    /** Takes the built mod out of WARNO's activated mods, for when no data rule is ticked any more. */
    public static void switchOff(WarnoPaths paths, Consumer<String> log) {
        if (Files.exists(paths.modsRoot.resolve(MOD_NAME).resolve(MARKER)))
            ActivatedMods.deactivate(paths, MOD_NAME, log);
    }

    private static void script(String python, WarnoPaths paths, String name, List<String> arguments, Path folder,
                               Consumer<String> log) throws IOException {
        Path script = paths.modsRoot.resolve("Utils").resolve("Scripts").resolve(name);
        if (!Files.isRegularFile(script)) throw new IOException("WARNO's " + name + " is missing. Verify the game files.");
        List<String> args = new ArrayList<>();
        args.add(script.toString());
        args.addAll(arguments);
        int exit = new ProcessRunner().run(python, args, folder, line -> log.accept(line), line -> log.accept(line),
            new Cancel());
        if (exit != 0) throw new IOException("WARNO's " + name + " failed (exit code " + exit + ").");
    }

    private DataModBuilder() {
    }
}
