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
    /** Present while the loader is only in the game for one play session; shared with WarnoModLoader's scripts. */
    private static final String SESSION = "session.txt";

    /** A problem the user can act on. */
    public static final class InstallException extends IOException {
        private static final long serialVersionUID = 1L;

        public InstallException(String message) {
            super(message);
        }
    }

    private final BooleanSupplier gameRunning;
    /** Notes where the loader was put for a play session, so it can be taken out if UltiMod did not get to. */
    private final Path record;

    public LoaderInstaller() {
        this(LoaderInstaller::isGameRunning,
            Path.of(System.getProperty("user.home"), ".warno-mod-maker", "playing.txt"));
    }

    LoaderInstaller(BooleanSupplier gameRunning) {
        this(gameRunning, null);
    }

    /** Imported code mods put into the game along with the graphs. */
    private ModLibrary library;

    public LoaderInstaller withMods(ModLibrary mods) {
        library = mods;
        return this;
    }

    LoaderInstaller(BooleanSupplier gameRunning, Path record) {
        this.gameRunning = gameRunning;
        this.record = record;
    }

    /**
     * Takes out a loader left behind by a play session that was cut short. Does nothing while WARNO or the UltiMod
     * that started the session is still running.
     *
     * @return true if a loader was removed
     */
    public boolean removeLeftover() throws IOException {
        if (record == null || !Files.isRegularFile(record)) return false;
        List<String> lines = Files.readAllLines(record, StandardCharsets.UTF_8);
        if (lines.size() < 2) {
            Files.delete(record);
            return false;
        }
        long ownerPid;
        try {
            ownerPid = Long.parseLong(lines.get(1).trim());
        } catch (NumberFormatException e) {
            Files.delete(record);
            return false;
        }
        boolean ownerElsewhere = ownerPid != ProcessHandle.current().pid()
            && ProcessHandle.of(ownerPid).map(ProcessHandle::isAlive).orElse(false);
        if (ownerElsewhere || gameRunning.getAsBoolean()) return false;
        Path warno = Path.of(lines.get(0));
        // Installed by hand since that session (install.ps1 removes the session marker): leave it.
        if (lines.size() > 2 && !Files.exists(warno.resolve("wml").resolve(SESSION))) {
            Files.delete(record);
            return false;
        }
        boolean installed = isInstalled(warno);
        uninstall(warno);
        Files.delete(record);
        return installed;
    }

    public static boolean isGameRunning() {
        return ProcessHandle.allProcesses().anyMatch(process -> process.info().command()
            .map(command -> command.toLowerCase(java.util.Locale.ROOT).endsWith("\\warno.exe")).orElse(false));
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
        if (library != null) installMods(wml, library);
    }

    /** Installs for playing from Steam: it stays until {@link #uninstall}. */
    public void addToGame(Path warno, List<Path> graphs) throws IOException {
        install(warno, graphs);
        Files.deleteIfExists(warno.resolve("wml").resolve(SESSION));
        if (record != null) Files.deleteIfExists(record);
    }

    /** Copies imported mods in, takes out ones removed since, and adds a new mod's settings to wml.ini. */
    private static void installMods(Path wml, ModLibrary library) throws IOException {
        Path manifest = wml.resolve("ultimod-mods.txt");
        if (Files.isRegularFile(manifest))
            for (String name : Files.readAllLines(manifest, StandardCharsets.UTF_8))
                if (name.endsWith(".dll") && !name.contains("/") && !name.contains("\\"))
                    Files.deleteIfExists(wml.resolve("mods").resolve(name));
        Path ini = wml.resolve("wml.ini");
        String settings = Files.readString(ini, StandardCharsets.ISO_8859_1);
        for (Path dll : library.codeMods()) {
            Integrity.code(dll.getFileName().toString(), Files.readAllBytes(dll));
            Files.copy(dll, wml.resolve("mods").resolve(dll.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            String section = ModLibrary.settingsSection(dll);
            String header = "\n[" + ModLibrary.nameOf(dll).toLowerCase(java.util.Locale.ROOT) + "]";
            if (!section.isEmpty() && !("\n" + settings.toLowerCase(java.util.Locale.ROOT)).contains(header))
                settings += "\r\n" + section;
        }
        Files.writeString(ini, settings, StandardCharsets.ISO_8859_1);
        Files.write(manifest, library.codeMods().stream().map(m -> m.getFileName().toString()).toList(),
            StandardCharsets.UTF_8);
    }

    /** Takes the loader out; settings, graphs and the log stay. */
    public void uninstall(Path warno) throws IOException {
        if (!isInstalled(warno)) return;
        if (gameRunning.getAsBoolean()) throw new InstallException("Close WARNO first.");
        Files.delete(warno.resolve(LOADER));
        Files.delete(warno.resolve("wml").resolve(MARKER));
        Files.deleteIfExists(warno.resolve("wml").resolve(SESSION));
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
        // A loader the user installed themselves stays in afterwards.
        Path session = warno.resolve("wml").resolve(SESSION);
        boolean permanent = isInstalled(warno) && !Files.exists(session);
        install(warno, graphs);
        if (!permanent) {
            String pid = Long.toString(ProcessHandle.current().pid());
            Files.writeString(session, pid, StandardCharsets.UTF_8);
            if (record != null) {
                Files.createDirectories(record.getParent());
                Files.write(record, List.of(warno.toAbsolutePath().toString(), pid, SESSION), StandardCharsets.UTF_8);
            }
        }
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
            if (permanent) {
                status.accept("The loader was installed by hand, so it stays in the game folder.");
            } else if (!gameRunning.getAsBoolean()) {
                uninstall(warno);
                if (record != null) Files.deleteIfExists(record);
                status.accept("Loader removed. Starting WARNO from Steam now runs it without mods.");
            }
        }
    }

    public interface Launcher {
        void launch(Path warno) throws IOException;
    }
}
