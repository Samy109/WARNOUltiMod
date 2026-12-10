package com.warnomodmaker.nodes;

import com.warnomodmaker.nodes.NodeCatalog.Kind;
import com.warnomodmaker.nodes.NodeCatalog.NodeType;
import com.warnomodmaker.nodes.NodeCatalog.PortType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Node editor model and installer tests. Optional argument: WarnoModLoader's wml_tests.exe, to check that the game-side
 * graph runner accepts every graph the editor writes.
 */
public final class NodeGraphTest {
    private static int failed;
    private static final StringBuilder failures = new StringBuilder();

    private static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            failures.append(what).append("; ");
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("nodes-test");
        try {
            List<Path> files = new ArrayList<>();
            rules();
            templates(temp, files);
            everyNode(temp, files);
            installer(temp.resolve("game"), files);
            if (args.length > 0) runner(Path.of(args[0]), files);
            else System.out.println("(runner check skipped: pass wml_tests.exe to run it)");
        } finally {
            try (Stream<Path> all = Files.walk(temp)) {
                all.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        System.out.println(failed == 0 ? "all node tests passed" : failed + " node test(s) FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ---- the same checks one group at a time, for ComprehensiveE2ETest --------------------------------------

    private interface Group {
        void run() throws Exception;
    }

    private static void group(Group group) throws Exception {
        failed = 0;
        failures.setLength(0);
        group.run();
        if (failed != 0) throw new Exception(failed + " node check(s) failed: " + failures);
    }

    public static void checkWiring() throws Exception {
        group(NodeGraphTest::rules);
    }

    /** Adds the graphs it saves to {@code files}, for the checks that follow. */
    public static void checkExamples(Path temp, List<Path> files) throws Exception {
        group(() -> templates(temp, files));
    }

    public static void checkEveryNode(Path temp, List<Path> files) throws Exception {
        group(() -> everyNode(temp, files));
    }

    public static void checkInstaller(Path game, List<Path> files) throws Exception {
        group(() -> installer(game, files));
    }

    public static void checkRunner(Path wmlTests, List<Path> files) throws Exception {
        group(() -> runner(wmlTests, files));
    }

    private static void rules() {
        NodeGraph graph = new NodeGraph();
        var number = graph.add("number", 0, 0);
        var text = graph.add("text", 0, 0);
        var add = graph.add("add", 0, 0);
        var other = graph.add("add", 0, 0);
        var hold = graph.add("rule_hold_launch", 0, 0);
        check(!graph.connect(text.id, add.id, "a"), "text into a number input is refused");
        check(!graph.connect(number.id, hold.id, "when"), "number into a yes/no input is refused");
        check(graph.connect(add.id, other.id, "a"), "number wire accepted");
        check(!graph.connect(other.id, add.id, "a"), "a loop is refused");
        check(!graph.connect(add.id, add.id, "a"), "self wire is refused");
        check(!graph.connect(hold.id, add.id, "a"), "rules have no output");
        check(graph.problems().stream().anyMatch(p -> p.node() == hold.id), "unwired rule is reported");

        NodeGraph wrongPlace = new NodeGraph();
        var units = wrongPlace.add("units", 0, 0);
        var count = wrongPlace.add("rule_mission_count", 0, 0);
        wrongPlace.connect(units.id, count.id, "value");
        check(wrongPlace.problems().stream().anyMatch(p -> p.message().contains("not known under")),
            "a fact the rule does not offer is reported");
        wrongPlace.remove(units.id);
        check(wrongPlace.links().isEmpty(), "removing a node removes its wires");

        NodeGraph flow = new NodeGraph();
        var think = flow.add("on_Engine_Think", 0, 0);
        var mission = flow.add("on_Mission_Tick", 0, 0);
        var once = flow.add("do_once", 0, 0);
        var again = flow.add("do_once", 0, 0);
        var cancel = flow.add("cancel_mission", 0, 0);
        var log = flow.add("log", 0, 0);
        check(flow.connect(think.id, "then", once.id, NodeGraph.EXEC), "event runs a node");
        check(flow.connect(once.id, "then", again.id, NodeGraph.EXEC), "flow continues");
        check(!flow.connect(again.id, "then", once.id, NodeGraph.EXEC), "a flow loop is refused");
        check(!flow.connect(think.id, "player", once.id, NodeGraph.EXEC), "data cannot run a node");
        check(!flow.connect(think.id, "then", log.id, "value"), "execution cannot feed data");
        check(flow.connect(again.id, "then", cancel.id, NodeGraph.EXEC), "cancel wired");
        check(flow.problems().stream().anyMatch(p -> p.node() == cancel.id), "cancel needs a mission event");
        check(flow.problems().stream().anyMatch(p -> p.node() == log.id && p.message().contains("nothing runs it")),
            "an action nothing runs is reported");
        flow.connect(think.id, "then", log.id, NodeGraph.EXEC);
        check(flow.links().stream().filter(l -> l.isExec() && l.from() == think.id).count() == 1,
            "an execution output holds one wire");
        flow.connect(mission.id, "units", log.id, "value");
        check(flow.problems().stream().anyMatch(p -> p.message().contains("not the event running it")),
            "a value from another event is reported");

        NodeGraph quoting = new NodeGraph();
        quoting.name = "He said \"go\" \\ now";
        var start = quoting.add("on_Engine_Think", 0, 0);
        var note = quoting.add("log", 12, 34);
        note.values.put("message", "two words = fine");
        quoting.connect(start.id, "then", note.id, NodeGraph.EXEC);
        NodeGraph back = NodeGraph.read(quoting.write());
        check(back.name.equals(quoting.name), "name survives quoting");
        check(back.node(note.id).values.get("message").equals("two words = fine"), "message survives quoting");
        check(back.write().equals(quoting.write()), "write, read, write is stable");
        check(!NodeGraph.isNumber("1,5") && !NodeGraph.isNumber("abc") && NodeGraph.isNumber("-2.5"), "numbers");
    }

    private static void templates(Path temp, List<Path> files) throws IOException {
        GraphStore store = new GraphStore(temp.resolve("graphs"));
        for (var template : GraphTemplates.all().entrySet()) {
            NodeGraph graph = template.getValue().get();
            check(graph.problems().isEmpty(), template.getKey() + " has no problems: " + graph.problems());
            check(!graph.describe().isEmpty() && graph.describe().stream().noneMatch(s -> s.contains("nothing connected")),
                template.getKey() + " can be described");
            Path file = store.fileFor(graph.name);
            store.save(file, graph);
            check(store.load(file).write().equals(graph.write()), template.getKey() + " reloads unchanged");
            files.add(file);
        }
        check(store.list().size() == GraphTemplates.all().size(), "all templates listed");
        Path first = store.list().get(0);
        store.setEnabled(first, false);
        check(!store.isEnabled(first), "a graph can be switched off");
        store.setEnabled(first, true);
        check(store.isEnabled(first), "and on again");
        check(!store.fileFor("More attacks").equals(temp.resolve("graphs").resolve("More attacks.wmlgraph")),
            "a taken name gets a new file");
    }

    /** One graph per node type, placed somewhere it is allowed. */
    private static void everyNode(Path temp, List<Path> files) throws IOException {
        long events = NodeCatalog.all().stream().filter(t -> t.kind() == Kind.EVENT).count();
        System.out.println("editor offers " + NodeCatalog.all().size() + " nodes, " + events + " of them events");
        check(events == 84, "one event node per hook, found " + events);
        for (NodeType type : NodeCatalog.all()) {
            NodeGraph graph = new NodeGraph();
            graph.name = type.id();
            var node = graph.add(type.id(), 0, 0);
            fill(graph, node);
            switch (type.kind()) {
                case RULE -> { }
                case EVENT -> {
                    var log = graph.add("log", 300, 0);
                    graph.connect(node.id, "then", log.id, NodeGraph.EXEC);
                    // use every data output the event has
                    NodeGraph.Node previous = log;
                    for (var output : type.outputs()) {
                        var next = graph.add(output.type() == PortType.TEXT ? "log_text"
                            : output.type() == PortType.NUMBER ? "log" : "branch", 600, 0);
                        graph.connect(previous.id, previous.type.execOut().get(0), next.id, NodeGraph.EXEC);
                        check(graph.connect(node.id, output.name(), next.id,
                            output.type() == PortType.TEXT ? "text" : output.type() == PortType.NUMBER ? "value" : "if"),
                            type.id() + " output " + output.name() + " can be used");
                        previous = next;
                    }
                }
                case FLOW, ACTION -> {
                    NodeType event = NodeCatalog.all().stream()
                        .filter(t -> t.kind() == Kind.EVENT && (type.needs() & ~t.offers()) == 0).findFirst().orElseThrow();
                    var start = graph.add(event.id(), -300, 0);
                    graph.connect(start.id, "then", node.id, NodeGraph.EXEC);
                }
                case VALUE -> {
                    PortType output = type.outputs().get(0).type();
                    if (NodeCatalog.all().stream().noneMatch(r -> r.isRule() && (type.needs() & ~r.offers()) == 0)) {
                        // only known inside events (mission state)
                        NodeType event = NodeCatalog.all().stream()
                            .filter(t -> t.kind() == Kind.EVENT && (type.needs() & ~t.offers()) == 0).findFirst().orElseThrow();
                        var start = graph.add(event.id(), -300, 0);
                        var log = graph.add("log_text", 300, 0);
                        graph.connect(start.id, "then", log.id, NodeGraph.EXEC);
                        graph.connect(node.id, log.id, "text");
                        break;
                    }
                    NodeType rule = NodeCatalog.all().stream()
                        .filter(r -> r.isRule() && (type.needs() & ~r.offers()) == 0 && r.inputs().get(0).type() == output)
                        .findFirst().orElse(null);
                    if (rule == null) {
                        var test = graph.add(output == PortType.TEXT ? "text_is" : "greater", 300, 0);
                        graph.connect(node.id, test.id, output == PortType.TEXT ? "text" : "a");
                        node = test;
                        rule = NodeCatalog.all().stream().filter(r -> r.isRule() && (type.needs() & ~r.offers()) == 0
                            && r.inputs().get(0).type() == PortType.BOOL).findFirst().orElseThrow();
                    }
                    var target = graph.add(rule.id(), 600, 0);
                    graph.connect(node.id, target.id, rule.inputs().get(0).name());
                }
            }
            check(graph.problems().isEmpty(), type.id() + " can be used: " + graph.problems());
            check(NodeGraph.read(graph.write()).write().equals(graph.write()), type.id() + " reloads unchanged");
            check(!graph.describe().isEmpty(), type.id() + " graph can be described");
            Path file = temp.resolve(type.id() + GraphStore.EXTENSION);
            Files.writeString(file, graph.write(), StandardCharsets.UTF_8);
            files.add(file);
        }
    }

    /** Wire a constant into every input that has no typed value. */
    private static void fill(NodeGraph graph, NodeGraph.Node node) {
        for (var port : node.type.inputs()) {
            if (node.values.containsKey(port.name())) continue;
            var constant = graph.add(port.type() == PortType.NUMBER ? "number"
                : port.type() == PortType.TEXT ? "text" : "bool", -300, 0);
            if (port.type() == PortType.TEXT) constant.values.put("value", "x");
            graph.connect(constant.id, node.id, port.name());
        }
    }

    private static void installer(Path game, List<Path> graphs) throws Exception {
        if (!LoaderInstaller.loaderAvailable()) {
            check(false, "the loader binaries are bundled under /wml/");
            return;
        }
        Files.createDirectories(game);
        LoaderInstaller idle = new LoaderInstaller(() -> false);
        try {
            idle.install(game, graphs);
            check(false, "a folder without WARNO.exe is refused");
        } catch (LoaderInstaller.InstallException expected) {
            // expected
        }
        Files.writeString(game.resolve("WARNO.exe"), "stand-in");
        Files.writeString(game.resolve(LoaderInstaller.LOADER), "someone else's");
        try {
            idle.install(game, graphs);
            check(false, "another tool's DLL is not overwritten");
        } catch (LoaderInstaller.InstallException expected) {
            check(Files.readString(game.resolve(LoaderInstaller.LOADER)).equals("someone else's"), "left as it was");
        }
        Files.delete(game.resolve(LoaderInstaller.LOADER));
        try {
            new LoaderInstaller(() -> true).install(game, graphs);
            check(false, "nothing is installed while the game runs");
        } catch (LoaderInstaller.InstallException expected) {
            // expected
        }

        idle.install(game, graphs.subList(0, 2));
        Path installed = game.resolve("wml").resolve("graphs");
        Files.writeString(installed.resolve("mine.wmlgraph"), "by hand");
        check(LoaderInstaller.isInstalled(game), "installed");
        idle.install(game, graphs.subList(2, 3));
        check(!Files.exists(installed.resolve(graphs.get(0).getFileName())), "graphs switched off are removed");
        check(Files.exists(installed.resolve(graphs.get(2).getFileName())), "graphs switched on are copied");
        check(Files.exists(installed.resolve("mine.wmlgraph")), "a hand-placed graph is left alone");
        idle.uninstall(game);
        check(!Files.exists(game.resolve(LoaderInstaller.LOADER)), "loader removed");
        check(Files.exists(game.resolve("wml").resolve("wml.ini")), "settings kept");

        // play: not running, then running while the "game" is open, then closed
        AtomicInteger asked = new AtomicInteger();
        boolean[] launched = {false};
        boolean[] present = {false};
        LoaderInstaller player = new LoaderInstaller(() -> {
            if (!launched[0]) return false;
            present[0] |= Files.exists(game.resolve(LoaderInstaller.LOADER));
            return asked.incrementAndGet() < 3;
        });
        player.play(game, graphs.subList(0, 1), warno -> launched[0] = true, status -> { }, () -> false);
        check(launched[0] && present[0], "the loader is in place while the game runs");
        check(!Files.exists(game.resolve(LoaderInstaller.LOADER)), "and gone after it closes");

        // a shared mod: a zip with a code mod, its settings and a graph
        Path shared = game.resolveSibling("shared.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(shared))) {
            for (String[] entry : new String[][]{{"My/mine.dll", "code"}, {"My/mine.ini", "[mine]\r\nenabled=1\r\n"},
                {"../XINPUT9_1_0.dll", "nope"}, {"My/a.wmlgraph", GraphTemplates.all().get("More attacks").get().write()}}) {
                zip.putNextEntry(new java.util.zip.ZipEntry(entry[0]));
                // A library has to be a real one now; the bundled graph runner serves as the shared mod.
                if (entry[0].endsWith(".dll")) {
                    try (var in = NodeGraphTest.class.getResourceAsStream("/wml/graphs.dll")) {
                        zip.write(in.readAllBytes());
                    }
                } else {
                    zip.write(entry[1].getBytes(StandardCharsets.UTF_8));
                }
            }
        }
        // programs, disguised programs and unreadable libraries are refused before anything is written
        for (String bad : new String[]{"setup.exe", "run.bat", "mine.dll"}) {
            Path nasty = game.resolveSibling("nasty.zip");
            try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(nasty))) {
                zip.putNextEntry(new java.util.zip.ZipEntry(bad));
                zip.write("code".getBytes(StandardCharsets.UTF_8));
            }
            ModLibrary untouched = new ModLibrary(game.resolveSibling("refused"));
            boolean refused = false;
            try {
                untouched.importFile(nasty, new GraphStore(game.resolveSibling("refused-graphs")));
            } catch (Integrity.Refused e) {
                refused = true;
            }
            check(refused && untouched.codeMods().isEmpty(), bad + " is refused");
        }
        ModLibrary library = new ModLibrary(game.resolveSibling("library"));
        var got = library.importFile(shared, new GraphStore(game.resolveSibling("imported")));
        check(got.codeMods().equals(List.of("mine")) && got.graphs().size() == 1, "mod zip imported");
        check(library.codeMods().size() == 1, "the loader itself is not taken from a zip");
        Path exported = game.resolveSibling("exported.zip");
        library.export(exported, graphs.subList(0, 1), library.codeMods());
        var back = new ModLibrary(game.resolveSibling("library2"))
            .importFile(exported, new GraphStore(game.resolveSibling("imported2")));
        check(back.codeMods().equals(List.of("mine")) && back.graphs().size() == 1, "an export imports again");
        new LoaderInstaller(() -> false).withMods(library).install(game, graphs.subList(0, 1));
        check(Files.exists(game.resolve("wml/mods/mine.dll")), "code mod installed");
        check(Files.readString(game.resolve("wml/wml.ini")).contains("[mine]"), "its settings added");
        library.remove(library.codeMods().get(0));
        new LoaderInstaller(() -> false).withMods(library).install(game, graphs.subList(0, 1));
        check(!Files.exists(game.resolve("wml/mods/mine.dll")), "removed mod taken out again");
        idle.uninstall(game);

        // every easy recipe, at its defaults and at the ends of its ranges, makes a finished graph
        GraphStore easy = new GraphStore(game.resolveSibling("easy"));
        for (EasyBuilder.Recipe recipe : EasyBuilder.recipes())
            for (int end = 0; end < 3; end++) {
                int which = end;
                var answers = recipe.options().stream()
                    .map(o -> which == 0 ? o.value() : which == 1 ? o.min() : o.max()).toList();
                NodeGraph made = recipe.build().apply(answers);
                made.name = recipe.title();
                check(made.problems().isEmpty(), recipe.title() + " is a finished graph: " + made.problems());
                easy.save(easy.fileFor(made.name), made);
            }
        graphs.addAll(easy.list());

        // UltiMod closed while the game runs: the loader stays until the next start with WARNO closed
        Path record = game.resolveSibling("playing.txt");
        boolean[] open = {false};
        new LoaderInstaller(() -> open[0], record)
            .play(game, graphs.subList(0, 1), warno -> open[0] = true, status -> { }, () -> true);
        check(LoaderInstaller.isInstalled(game) && Files.exists(record), "left in while the game still runs");
        check(!new LoaderInstaller(() -> true, record).removeLeftover(), "not removed under a running game");
        check(new LoaderInstaller(() -> false, record).removeLeftover(), "leftover removed at the next start");
        check(!LoaderInstaller.isInstalled(game) && !Files.exists(record), "nothing left behind");
        check(!new LoaderInstaller(() -> false, record).removeLeftover(), "nothing to do the second time");

        // a loader installed by hand survives playing
        idle.install(game, graphs.subList(0, 1));
        boolean[] again = {false};
        AtomicInteger polls = new AtomicInteger();
        new LoaderInstaller(() -> again[0] && polls.incrementAndGet() < 2, record)
            .play(game, graphs.subList(0, 1), warno -> again[0] = true, status -> { }, () -> false);
        check(LoaderInstaller.isInstalled(game) && !Files.exists(record), "a manual install is kept");
        idle.uninstall(game);

        // and one installed by hand after an interrupted session is not treated as left over
        open[0] = false;
        new LoaderInstaller(() -> open[0], record)
            .play(game, graphs.subList(0, 1), warno -> open[0] = true, status -> { }, () -> true);
        Files.delete(game.resolve("wml").resolve("session.txt"));      // what install.ps1 does
        check(!new LoaderInstaller(() -> false, record).removeLeftover(), "later manual install left alone");
        check(LoaderInstaller.isInstalled(game), "still installed");
        idle.uninstall(game);
    }

    private static void runner(Path wmlTests, List<Path> files) throws Exception {
        StringBuilder all = new StringBuilder();
        int exit = 0;
        for (int from = 0; from < files.size(); from += 40) {
            List<String> command = new ArrayList<>(List.of(wmlTests.toString(), "--graph"));
            files.subList(from, Math.min(from + 40, files.size())).forEach(f -> command.add(f.toString()));
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            all.append(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            exit |= process.waitFor();
        }
        String output = all.toString();
        long accepted = output.lines().filter(line -> line.endsWith(": ok")).count();
        System.out.println("graph runner accepted " + accepted + " of " + files.size() + " graphs");
        check(exit == 0 && accepted == files.size(), "the runner accepts every graph:\n" + output);
    }
}
