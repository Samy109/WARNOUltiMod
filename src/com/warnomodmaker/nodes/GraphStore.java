package com.warnomodmaker.nodes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/** The user's graphs, one .wmlgraph file each, plus which of them are switched off. */
public final class GraphStore {
    public static final String EXTENSION = ".wmlgraph";
    private final Path folder;

    public GraphStore() {
        this(Paths.get(System.getProperty("user.home"), ".warno-mod-maker", "graphs"));
    }

    public GraphStore(Path folder) {
        this.folder = folder;
    }

    public Path folder() {
        return folder;
    }

    public List<Path> list() throws IOException {
        if (!Files.isDirectory(folder)) return new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().endsWith(EXTENSION))
                .sorted((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()))
                .toList();
        }
    }

    public NodeGraph load(Path file) throws IOException {
        return NodeGraph.read(Files.readString(file, StandardCharsets.UTF_8));
    }

    public void save(Path file, NodeGraph graph) throws IOException {
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, graph.write(), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** A new, unused file for a graph of this name. */
    public Path fileFor(String name) {
        String base = name.replaceAll("[^A-Za-z0-9 _-]", "").trim().replaceAll("\\s+", " ");
        if (base.isEmpty()) base = "graph";
        Path file = folder.resolve(base + EXTENSION);
        for (int i = 2; Files.exists(file); i++) file = folder.resolve(base + " " + i + EXTENSION);
        return file;
    }

    private Path disabledList() {
        return folder.resolve("disabled.txt");
    }

    private Set<String> disabled() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        if (Files.isRegularFile(disabledList()))
            for (String line : Files.readAllLines(disabledList(), StandardCharsets.UTF_8))
                if (!line.isBlank()) names.add(line.trim().toLowerCase(Locale.ROOT));
        return names;
    }

    public boolean isEnabled(Path file) throws IOException {
        return !disabled().contains(file.getFileName().toString().toLowerCase(Locale.ROOT));
    }

    public void setEnabled(Path file, boolean enabled) throws IOException {
        Set<String> names = disabled();
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (enabled) names.remove(name);
        else names.add(name);
        Files.createDirectories(folder);
        Files.write(disabledList(), names, StandardCharsets.UTF_8);
    }

    public void delete(Path file) throws IOException {
        setEnabled(file, true);
        Files.deleteIfExists(file);
    }
}
