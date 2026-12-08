package com.warnomodmaker.nodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Puts the mod loader and the chosen graphs into WARNO, and takes the loader out again. The loader binaries are the
 * ones built from WarnoModLoader and bundled under {@code /wml/}.
 */
public final class LoaderInstaller {
    static final String LOADER = "XINPUT9_1_0.dll";
    private static final String MARKER = "installed.txt";
    private static final String MANIFEST = "ultimod-graphs.txt";

    /** A problem the user can act on. */
    public static final class InstallException extends IOException {
        private static final long serialVersionUID = 1L;

        public InstallException(String message) {
            super(message);
        }
    }

    private final BooleanSupplier gameRunning;

    public LoaderInstaller() {
        this(LoaderInstaller::isGameRunning);
    }

    LoaderInstaller(BooleanSupplier gameRunning) {
        this.gameRunning = gameRunning;
    }

    public static boolean isGameRunning() {
        return ProcessHandle.allProcesses().anyMatch(process -> process.info().command()
            .map(command -> command.toLowerCase().endsWith("\\warno.exe")).orElse(false));
    }

    public static boolean loaderAvailable() {
        return LoaderInstaller.class.getResource("/wml/" + LOADER) != null
            && LoaderInstaller.class.getResource("/wml/graphs.dll") != null;
    }

    public static boolean isInstalled(Path warno) {
        return Files.isRegularFile(warno.resolve(LOADER)) && Files.isRegularFile(warno.resolve("wml").resolve(MARKER));
    }

    public void install(Path warno, List<Path> graphs) throws IOException {
        if (!Files.isRegularFile(warno.resolve("WARNO.exe")))
            throw new InstallException("WARNO.exe was not found in " + warno);
        if (gameRunning.getAsBoolean()) throw new InstallException("Close WARNO first.");
        Path wml = warno.resolve("wml");
        // Never overwrite an XInput wrapper that some other tool put there.
        if (Files.exists(warno.resolve(LOADER)) && !Files.exists(wml.resolve(MARKER)))
            throw new InstallException("Another tool has already put " + LOADER + " in the WARNO folder.");
        Files.createDirectories(wml.resolve("mods"));
        Files.createDirectories(wml.resolve("graphs"));

        Files.writeString(wml.resolve(MARKER), "WARNO Mod Loader, installed " + LocalDateTime.now(), StandardCharsets.UTF_8);
        copy("/wml/" + LOADER, warno.resolve(LOADER));
        copy("/wml/graphs.dll", wml.resolve("mods").resolve("graphs.dll"));
        if (!Files.exists(wml.resolve("wml.ini")))
            copy("/wml/wml.ini", wml.resolve("wml.ini"));

        // Replace only the graphs UltiMod put there before; anything else in the folder stays.
        Path manifest = wml.resolve(MANIFEST);
        if (Files.isRegularFile(manifest))
            for (String name : Files.readAllLines(manifest, StandardCharsets.UTF_8))
                if (name.endsWith(GraphStore.EXTENSION) && !name.contains("/") && !name.contains("\\"))
                    Files.deleteIfExists(wml.resolve("graphs").resolve(name));
        for (Path graph : graphs)
            Files.copy(graph, wml.resolve("graphs").resolve(graph.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        Files.write(manifest, graphs.stream().map(g -> g.getFileName().toString()).toList(), StandardCharsets.UTF_8);
    }

    /** Takes the loader out; settings, graphs and the log stay. */
    public void uninstall(Path warno) throws IOException {
        if (!isInstalled(warno)) return;
        if (gameRunning.getAsBoolean()) throw new InstallException("Close WARNO first.");
        Files.delete(warno.resolve(LOADER));
        Files.delete(warno.resolve("wml").resolve(MARKER));
    }

    private static void copy(String resource, Path target) throws IOException {
        try (InputStream in = LoaderInstaller.class.getResourceAsStream(resource)) {
            if (in == null) throw new InstallException("This copy of UltiMod was built without " + resource);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Install, start the game, wait until it is closed, and remove the loader. Blocks; run off the UI thread. */
    public void play(Path warno, List<Path> graphs, Launcher launcher, Consumer<String> status,
                     BooleanSupplier cancelled) throws IOException, InterruptedException {
        install(warno, graphs);
        try {
            status.accept("Starting WARNO...");
            launcher.launch(warno);
            long deadline = System.currentTimeMillis() + 180_000;
            while (!gameRunning.getAsBoolean()) {
                if (cancelled.getAsBoolean()) return;
                if (System.currentTimeMillis() > deadline) throw new InstallException("WARNO did not start.");
                Thread.sleep(500);
            }
            status.accept("WARNO is running. The loader is removed when you quit the game.");
            // Wait until it is gone and stays gone: it can restart itself.
            do {
                while (gameRunning.getAsBoolean()) {
                    if (cancelled.getAsBoolean()) return;
                    Thread.sleep(1000);
                }
                Thread.sleep(4000);
            } while (gameRunning.getAsBoolean());
        } finally {
            if (!gameRunning.getAsBoolean()) {
                uninstall(warno);
                status.accept("Loader removed. Starting WARNO from Steam now runs it without mods.");
            }
        }
    }

    public interface Launcher {
        void launch(Path warno) throws IOException;
    }
}
