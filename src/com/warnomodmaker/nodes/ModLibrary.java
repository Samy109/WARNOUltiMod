package com.warnomodmaker.nodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Mods other people made. Code mods (a DLL and an optional settings file of the same name) are kept here and put into
 * the game by {@link LoaderInstaller}; node graphs go into the graph list.
 */
public final class ModLibrary {
    private static final long MAX_BYTES = 32L * 1024 * 1024;

    private final Path folder;

    public ModLibrary() {
        this(Path.of(System.getProperty("user.home"), ".warno-mod-maker", "mods"));
    }

    ModLibrary(Path folder) {
        this.folder = folder;
    }

    /** What an import added, by name. */
    public record Imported(List<String> codeMods, List<String> graphs) {
        public boolean isEmpty() {
            return codeMods.isEmpty() && graphs.isEmpty();
        }
    }

    /** The DLLs of the imported code mods. */
    public List<Path> codeMods() {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".dll")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    public static String nameOf(Path dll) {
        String file = dll.getFileName().toString();
        return file.substring(0, file.lastIndexOf('.'));
    }

    public void remove(Path dll) throws IOException {
        Files.deleteIfExists(dll);
        Files.deleteIfExists(folder.resolve(nameOf(dll) + ".ini"));
    }

    /** Packs graphs and code mods (with their settings) into one zip that {@link #importFile} takes. */
    public void export(Path zip, List<Path> graphFiles, List<Path> dlls) throws IOException {
        List<Path> files = new ArrayList<>(graphFiles);
        for (Path dll : dlls) {
            files.add(dll);
            Path settings = dll.resolveSibling(nameOf(dll) + ".ini");
            if (Files.isRegularFile(settings)) files.add(settings);
        }
        for (Path file : files) Integrity.file(file);
        Path temporary = zip.resolveSibling(zip.getFileName() + ".tmp");
        try {
            java.util.Set<String> seen = new java.util.HashSet<>();
            try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(temporary))) {
                for (Path file : files) {
                    String entryName = file.getFileName().toString();
                    if (!seen.add(entryName.toLowerCase(Locale.ROOT))) continue;
                    out.putNextEntry(new ZipEntry(entryName));
                    Files.copy(file, out);
                }
                if (seen.add("how to install.txt")) {
                    out.putNextEntry(new ZipEntry("HOW TO INSTALL.txt"));
                    out.write(("In WARNO UltiMod: Node Editor > Import, pick this zip, press Add to game,\r\n"
                        + "then start WARNO from Steam. Behavior mods are single player only.\r\n"
                        + "https://github.com/Samy109/WARNOUltiMod/releases/latest\r\n"
                        + (dlls.isEmpty() ? "" : "This contains code: only install it if you trust the sender.\r\n"))
                        .getBytes(StandardCharsets.UTF_8));
                }
            }
            Files.move(temporary, zip, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** True if the file, or something in the zip, would run as code in the game. */
    public static boolean containsCode(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".dll")) return true;
        if (!name.endsWith(".zip")) return false;
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return Collections.list(zip.entries()).stream()
                .anyMatch(e -> e.getName().toLowerCase(Locale.ROOT).endsWith(".dll"));
        }
    }

    /** Where imported data rules go; set while an import runs. */
    private com.warnomodmaker.rules.RuleStore ruleStore;

    public Imported importFile(Path file, GraphStore graphs, com.warnomodmaker.rules.RuleStore rules) throws IOException {
        ruleStore = rules;
        try {
            return importFile(file, graphs);
        } finally {
            ruleStore = null;
        }
    }

    /** Takes a .zip, a .dll, a .wmlgraph or a .wmlrules. Folders inside a zip are ignored: only file names are used. */
    public Imported importFile(Path file, GraphStore graphs) throws IOException {
        // Everything is checked before anything is written.
        Integrity.file(file);
        Imported result = new Imported(new ArrayList<>(), new ArrayList<>());
        String name = file.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            if (Files.size(file) > MAX_BYTES) throw new IOException(name + " is too large to be a mod.");
            take(name, Files.readAllBytes(file), graphs, result);
            Path settings = file.resolveSibling(name.replaceAll("(?i)\\.dll$", ".ini"));
            if (name.toLowerCase(Locale.ROOT).endsWith(".dll") && Files.isRegularFile(settings))
                take(settings.getFileName().toString(), Files.readAllBytes(settings), graphs, result);
            return result;
        }
        try (ZipFile zip = new ZipFile(file.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory() || entry.getSize() > MAX_BYTES) continue;
                String path = entry.getName().replace('\\', '/');
                String simple = path.substring(path.lastIndexOf('/') + 1);
                if (!simple.matches("(?i).+\\.(dll|ini|wmlgraph|wmlrules)")) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    byte[] data = in.readNBytes((int) MAX_BYTES + 1);
                    if (data.length > MAX_BYTES)
                        throw new IOException(simple + " is too large to be a mod.");
                    take(simple, data, graphs, result);
                }
            }
        }
        return result;
    }

    private void take(String file, byte[] bytes, GraphStore graphs, Imported result) throws IOException {
        String lower = file.toLowerCase(Locale.ROOT);
        if (lower.endsWith(GraphStore.EXTENSION)) {
            NodeGraph graph = NodeGraph.read(new String(bytes, StandardCharsets.UTF_8));
            graphs.save(graphs.fileFor(graph.name), graph);
            result.graphs().add(graph.name);
            return;
        }
        if (lower.endsWith(".wmlrules")) {
            if (ruleStore == null) return;
            var rule = com.warnomodmaker.rules.DataRule.read(new String(bytes, StandardCharsets.UTF_8));
            ruleStore.add(rule);
            result.graphs().add(rule.name + " (data rule)");
            return;
        }
        // The loader and the graph runner come with UltiMod; a mod may not replace them.
        if (lower.startsWith("xinput") || lower.equals("graphs.dll") || lower.equals("wml.ini")) return;
        if (lower.endsWith(".dll") || lower.endsWith(".ini")) {
            Files.createDirectories(folder);
            Path target = folder.resolve(file);
            Path temporary = folder.resolve(file + ".tmp");
            try {
                Files.write(temporary, bytes);
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            if (lower.endsWith(".dll")) result.codeMods().add(nameOf(target));
        }
    }

    /** The mod's own [section] of its settings file, or "" if it has none. */
    static String settingsSection(Path dll) throws IOException {
        Path settings = dll.resolveSibling(nameOf(dll) + ".ini");
        if (!Files.isRegularFile(settings)) return "";
        String header = "[" + nameOf(dll) + "]";
        StringBuilder section = new StringBuilder();
        boolean inside = false;
        for (String line : Files.readAllLines(settings, StandardCharsets.ISO_8859_1)) {
            if (line.trim().startsWith("[")) inside = line.trim().equalsIgnoreCase(header);
            if (inside) section.append(line).append("\r\n");
        }
        return section.toString();
    }
}
