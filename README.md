# WARNO Mod Maker (UltiMod)

A Windows tool for WARNO modders with five workspaces. **[Download the latest release](https://github.com/Samy109/WARNOUltiMod/releases/latest)**; Java is included.

- **Editor** — open WARNO's NDF files and edit units, weapons, ammunition and more, one value at a time or in bulk. Units show their in-game picture.
- **Combine** — merge any installed WARNO mods into one mod that loads in the current game, including mods made for older WARNO versions.
- **Map Editor** — rebuild any skirmish map in Conquest or Destruction, and change its lobby name, players, times of day and zone points, as a mod.
- **Behavior Editor** — change what units and weapons cost, how tough they are and how far they shoot, in plain choices, as a normal WARNO mod. [Guide](docs/BEHAVIOR.md).
- **Node Editor** — change how the computer opponent and some game rules behave, or give its attacks your own orders, by wiring boxes together. No code. Single player. [Guide](docs/NODES.md).

![The Behavior Editor showing what a price change does to each tank](docs/screenshots/behavior.png)

![The Node Editor with an example graph that abandons broken attacks](docs/screenshots/nodes.png)

![The Combine workspace planning a merge of three mods](docs/screenshots/combine.png)

![The NDF Editor with WARNO's Ammunition.ndf open](docs/screenshots/editor.png)

---

## Download

Get `WARNO-Mod-Maker.zip` from the [latest release](https://github.com/Samy109/WARNOUltiMod/releases/latest), extract it anywhere, and run `WARNO-Mod-Maker.exe`. Java is included; nothing else needs installing.

---

## Behavior Editor

Pick which units or weapons, what to change and by how much, then press **Add to game** and start WARNO from Steam. [Full guide](docs/BEHAVIOR.md).

- **Ready-made rules** sorted by unit type and weapon type, with a search box.
- **See it first**: every affected unit with its picture and the old and new value.
- **Show details** for your own conditions, any game value and several changes at once.
- Builds a mod of its own with WARNO's tools. Your other mods and the game's files are not edited.

---

## Node Editor

Build a match behaviour mod from 66 plain **When**, **If** and **Do** nodes, press **Add to game**, and start WARNO from Steam. [Full guide](docs/NODES.md).

- **Ready-made** mods and an **Easy builder** if you would rather not wire anything.
- **Show every node** for rules, events for 84 game hooks, variables, conditions and maths.
- **Missions of your own** (experimental): take over an attack, order its units, react to distance, health and enemies the computer can see.
- **Remove from game** takes the mod loader out again.

Single player only, and new: expect bugs. The loader is [WarnoModLoader](https://github.com/Samy109/WarnoModLoader), which can also run C++ mods. Some antivirus tools flag loaders of this kind.

## Sharing

The Editor has **Import profile** and **Export profile**. The Behavior and Node editors have **Import** and **Export**.

Imported and exported mod files are checked. Programs, scripts, disguised or packed libraries, and code mods that reach the network, start programs or touch your accounts are refused, and Windows Defender is asked as well. This lowers the risk; it cannot promise a file is safe, so only import code mods from people you trust.

---

## Combine

Pick installed mods (Workshop subscriptions, your own editable mods in `Mods\`, or combined mods you built earlier), put them in priority order, and build. The first mod in the list is the primary; higher in the list wins conflicts.

**How a combination is built**

1. Each mod's changes are measured against the vanilla WARNO it was made for.
2. Changes from different mods are merged value by value. Independent changes to the same database are all kept; where two mods change the same value, the higher-priority mod wins and the plan lists the conflict.
3. The combined mod is generated through Eugen's own SDK (`CreateNewMod`, `GenerateMod`), then loaded by WARNO's headless generator **twice**. The second load must reuse every database as built — the same check the game makes when it starts — so a combination WARNO would reject ("No writable component found") fails here with the database named, instead of shipping.
4. The combined mod is activated in WARNO's mod list, and the mods it contains (and older combinations of them) are deactivated, so the game never starts it beside one of its own sources.

**Old mods are brought up to date**

A mod made for an earlier WARNO version is carried over to the installed one before merging. Its changes are applied to the current game's databases, and its data is reshaped the way WARNO's update reshaped vanilla's:

- classes and properties WARNO renamed,
- properties WARNO moved (for example `Name`, `Caliber` and four more moved from each weapon's ammunition onto the mounted weapon),
- properties WARNO now requires and removed,
- objects, models and registrations (unit mimetics, transported infantry) the mod still uses that WARNO deleted or renamed — removed models are declared again as source so WARNO builds them.

These rules are learned from the vanilla data of both versions, which WARNO keeps on disk, so it works for any version WARNO still has — including the older `Glad.dat` releases from before November 2026.

**The merge plan**

Before building, the plan shows every file the combined mod will contain and how each one is produced — taken from one mod, delta merged, a value conflict resolved by priority, or identical in several mods. Search it, show conflicts only, or export it as JSON.

**Keeping combinations current**

- **Find outdated modpacks / Update modpacks** — after a WARNO update or a Workshop update to one of its mods, rebuild a combination with the same mods and order.
- **Rebuild existing** — rebuild a combination you made before (records from WARNO UltiAI MODerator are supported). Every combined mod is listed; picking one puts its mods back in the list in their priority order. A source mod its author re-published under a new Workshop ID is found by name.
- **Delete combined mod** — removes it from both `Mods\` and `Saved Games\...\mod\`, with any leftovers, and from WARNO's mod list.

**Safety**

Every file is staged and SHA-256 verified before it replaces anything, and an interrupted or cancelled build is rolled back to the previous output. Combined mods carry the installed game's own database fingerprints, so a source mod with an out-of-date `Config.ini` doesn't make the combination look out of date.

**Credits**

Every mod you combine remains the work of its original author, who keeps full credit for it. This tool takes no credit for, and claims no ownership of, any mod it combines or changes. Please support the original authors on the Steam Workshop.

---

## Map Editor

Every skirmish scenario WARNO ships is listed with its map and game mode. Tick the ones you want, select one to change its settings, and build them into a mod. Each becomes a new scenario next to the original, which stays as it is.

**What you can change**

| Setting | Notes |
|---------|-------|
| Game mode | Conquest or Destruction, in either direction |
| Lobby name and scenario name | The name shown in the skirmish lobby, and the internal name |
| Players | The default number of open slots, both teams together (2–20) |
| Environments | Which times of day the map offers |
| Map size and density labels, rivers | What the detailed map list shows |
| Command zone points | Per zone, or all zones scaled by a percentage |

A converted scenario keeps the map, its command zones, deployment areas, air corridors, camera paths and the computer player's map data. A zone's points are victory points in Conquest and income in Destruction, and Eugen designed each mode's zones separately, so a converted map plays differently from Eugen's own version of that mode; the zone list is there to tune it.

**How a scenario is built**

The build follows Eugen's map editor manual (`WARNO\Tools\map_editor_manual.pdf`):

1. The scenario's zone data is read from WARNO's `Data\PC\<revision>\Scenarios\<Name>_Details.dat`, and written with a `Scenario.ndf`, a `MapPack.ndf` declaring the mode and settings and a lobby name file to `Saved Games\EugenSystems\WARNO\Scenario\<New name>`.
2. WARNO's generation (`LaunchGeneration`), AssetCooker and DataPacker (`LaunchDatapacking`) turn it into the scenario's datapacks. A second generation must find them current.
3. The datapacks are read back and checked against the settings, then installed in the mod's `Scenarios` folder; the mod comes from WARNO's `CreateNewMod` and `GenerateMod`, or an existing mod gets the scenarios added.

Activate the mod in WARNO's mod center; the scenarios appear in skirmish and multiplayer. Players joining a multiplayer game need the same mod.

---

## Editor

- **Open files** with File → Open (Ctrl+O). Supports UniteDescriptor, WeaponDescriptor, Ammunition, MissileDescriptors, BuildingDescriptors, DamageResistance, FireDescriptor, SmokeDescriptor, sound and effect files and more, each in its own tab.
- **Browse and search** objects by name, property, unit type, weapons, mobility, role, specialty or tag, and edit any value in place.
- **Unit pictures** — the unit list and the unit editor show each unit's picture from its in-game unit card, read from the installed WARNO's icon atlases (`ButtonTexture`).
- **Mass Modify** (Tools) — change a property across many objects at once: set, add, multiply or change by a percentage, filtered by tags or names, with a preview first. Paths support wildcards and indexes, e.g. `ModulesDescriptors[*].MaxSpeed`.
- **Create Complete Entity** — create a new unit across UniteDescriptor, WeaponDescriptor and Ammunition with consistent references and new GUIDs.
- **Additive Operations** — add objects, modules, properties or list elements.
- **Create Manual List** and the **Cross-System Integrity Checker** for references between files.
- **Profiles** — save a set of modifications as JSON, load it on another file or after a game update, and edit it in the JSON Profile Editor.

Files are written back with their original formatting.

| Goal | Property path | Operation | Filter |
|------|---------------|-----------|--------|
| More health for every unit | `MaxPhysicalDamages` | Multiply by 1.5 | — |
| Faster recon | `ModulesDescriptors[*].MaxSpeed` | Percentage +20 | Tag: Recon |
| Thicker tank armor | `ModulesDescriptors[*].BlindageProperties.ArmorThickness` | Set to 25 | Tag: Tank |

---

## Building from source

Requires JDK 25 on Windows.

```bat
set "CUSTOM_JAVA_HOME=C:\Program Files\Java\jdk-25"
build.bat
"%CUSTOM_JAVA_HOME%\bin\java" --sun-misc-unsafe-memory-access=allow -Xmx6192m -jar WarnoModMaker-fat.jar
```

`distribute.bat` builds the standalone app in `build\distribution\WARNO-Mod-Maker` and the release archive `WARNO-Mod-Maker.zip`.

| Folder | Contents |
|--------|----------|
| `src/com/warnomodmaker/gui` | Editor windows and dialogs; `gui/combine` is the Combine workspace, `gui/maps` the Map Editor |
| `src/com/warnomodmaker/model`, `parser` | NDF text model, parser and writer used by the editor |
| `src/com/warnomodmaker/combine` | Combine engine: mod scanning, planning, merging, version migration, WARNO SDK and validation |
| `src/com/warnomodmaker/combine/ndf` | Compiled NDF database reader, writer and merger; unit picture atlases |
| `src/com/warnomodmaker/rules` | Behavior Editor: rules, ready-made list, mod builder |
| `src/com/warnomodmaker/nodes`, `gui/nodes` | Node Editor: graph model, node list, loader install; both editors' screens |
| `resources/wml` | The mod loader built from [WarnoModLoader](https://github.com/Samy109/WarnoModLoader), bundled into the app |
| `src/test/java` | Tests |

---

## Troubleshooting

- **WARNO isn't found** — choose the WARNO folder (the one with `WARNO.exe`) with the folder button in Combine or Map Editor.
- **A graph does nothing** — check it is ticked, the panel says **Ready to play** and you pressed **Add to game**, then read **Game log** after a match against the computer.
- **No unit pictures** — the Editor finds WARNO through Steam; pictures appear for units whose `ButtonTexture` WARNO has a picture for.
- **A map build stops with a WARNO error dialog** — WARNO shows it even when running in the background. Click OK; the log says which step failed. Scenarios of your own in `Saved Games\EugenSystems\WARNO\Scenario` are generated too, so a broken one there stops the build.
- **A build fails with a WARNO error** — the log names the database and the mod involved; the previous output is restored automatically.
- **The game says mods are incompatible** — in WARNO's mod menu, leave only the combined mod enabled. Building with this version does this for you.
- **Out of memory on very large edits** — run the jar with a larger `-Xmx`.

Bug reports and requests: [GitHub Issues](https://github.com/Samy109/WARNOUltiMod/issues).

---

## License

[MIT License](LICENSE). The bundled mod loader in `resources/wml` is GPL-3.0.

WARNO and its NDF format are made by Eugen Systems. Thanks to the WARNO modding community for testing and feedback.
