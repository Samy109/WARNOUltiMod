package com.warnomodmaker.rules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** The user's data rules: one file each, with a list of the ones switched off. */
public final class RuleStore {
    public static final String EXTENSION = ".wmlrules";
    private final Path folder;

    public RuleStore() {
        this(Path.of(System.getProperty("user.home"), ".warno-mod-maker", "rules"));
    }

    public RuleStore(Path folder) {
        this.folder = folder;
    }

    public List<Path> list() {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().endsWith(EXTENSION)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public DataRule load(Path file) throws IOException {
        return DataRule.read(Files.readString(file, StandardCharsets.UTF_8));
    }

    public void save(Path file, DataRule rule) throws IOException {
        Files.createDirectories(folder);
        Path temporary = folder.resolve(file.getFileName() + ".tmp");
        Files.writeString(temporary, rule.write(), StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Saves under a file name taken from the rule's name, never over another rule. */
    public Path add(DataRule rule) throws IOException {
        String base = rule.name.replaceAll("[^A-Za-z0-9 _()-]", "").trim();
        if (base.isEmpty()) base = "rule";
        if (base.length() > 60) base = base.substring(0, 60);
        Path file = folder.resolve(base + EXTENSION);
        for (int i = 2; Files.exists(file); i++) file = folder.resolve(base + " " + i + EXTENSION);
        save(file, rule);
        return file;
    }

    private Set<String> disabled() {
        Path list = folder.resolve("disabled.txt");
        try {
            return Files.isRegularFile(list) ? new LinkedHashSet<>(Files.readAllLines(list, StandardCharsets.UTF_8))
                : new LinkedHashSet<>();
        } catch (IOException e) {
            return new LinkedHashSet<>();
        }
    }

    public boolean isEnabled(Path file) {
        return !disabled().contains(file.getFileName().toString());
    }

    public void setEnabled(Path file, boolean on) throws IOException {
        Set<String> off = disabled();
        if (on) off.remove(file.getFileName().toString());
        else off.add(file.getFileName().toString());
        Files.createDirectories(folder);
        Files.write(folder.resolve("disabled.txt"), off, StandardCharsets.UTF_8);
    }

    /** The ticked rules, in list order. */
    public List<DataRule> enabled() throws IOException {
        List<DataRule> rules = new ArrayList<>();
        for (Path file : list()) if (isEnabled(file)) rules.add(load(file));
        return rules;
    }

    public void delete(Path file) throws IOException {
        setEnabled(file, true);
        Files.deleteIfExists(file);
    }
}
