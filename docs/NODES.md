# Node Editor: change how WARNO behaves, without code

Wire boxes together to change the computer opponent's decisions and some
gameplay rules, then press **Play with mods**. Single player only.

![The Node Editor](screenshots/nodes.png)

## First mod in five steps

1. Open the **Node Editor** tab.
2. Press **Examples** and choose **More attacks**.
3. Click the `1.5` on the Multiply node and type another number.
4. Check that the right-hand panel says **Ready to play**, and that the graph is
   ticked in the list.
5. Check the WARNO folder at the bottom, press **Play with mods**, and start a
   skirmish.

UltiMod puts the mod loader into the game folder, starts WARNO, and removes the
loader when you quit. Keep UltiMod open while you play. Starting WARNO from
Steam afterwards runs it without mods. If UltiMod closes or crashes mid-game,
quit WARNO and start UltiMod again: it removes the loader. Do this before
playing multiplayer.
A loader you installed yourself with WarnoModLoader's `install.ps1` is left in.

## How a graph works

**Rules** (what changes) answer a question the game asks, such as how many
missions it wants or how much damage a hit does. Feed the rule a number or a
yes/no. `Game's value` is what the game was about to use.

**Events** (what happens) run when the game does something, such as updating a
mission. Drag from the white arrow to say what happens next: **If**, **Every Nth
time**, **Log**, **Cancel mission**, **Set number**.

White arrows are the order of actions. Coloured wires carry values: teal is a
number, yellow is yes/no, orange is text.

The right-hand panel describes your graph in plain English and lists problems;
click a problem to jump to its node.

## Missions of your own (experimental)

Load the **Attack from the side** example. **Take over mission** stops the game
ordering that attack's units; **Order units** then sends them to the target plus
your offset (the map is about two million wide). Keep a **Cooldown** before it.
**Mission health** and **Start another like this** work under mission events, as
do **Distance to target**, **Enemies near units**, **Enemies at target** and
**Order units at nearest enemy**. Enemies are only those the computer can see.
**Own units of a kind**, **Enemies of a kind near** and **Order units of a kind**
let infantry, armour and helicopters do different things (new, untested).
Splitting units into groups needs a C++ mod:
[Custom missions](https://github.com/Samy109/WarnoModLoader/blob/main/docs/CUSTOM_MISSIONS.md).

## Sharing and importing

**Share mods** exports this graph, all ticked graphs or an imported code mod as one zip to send. It
also imports a zip, `.dll` or `.wmlgraph` someone sent you, used the next time you press
**Play with mods**. Code mods run inside the game, so only import from people you trust. What
to send others: [Sharing mods](https://github.com/Samy109/WarnoModLoader/blob/main/docs/SHARING_MODS.md).

## Controls

| Action | How |
|---|---|
| Add a node | right-click the canvas, or double-click or drag it from the list |
| Wire | drag from pin to pin |
| Unwire | right-click a pin |
| Change a value | click it |
| Select several | Shift-drag a box, or Ctrl-click |
| Duplicate / delete | Ctrl+D / Delete |
| Undo / redo | Ctrl+Z / Ctrl+Y |
| Zoom / show everything | mouse wheel / F |

Graphs save as you edit, in `%USERPROFILE%\.warno-mod-maker\graphs`. To share
one, send its `.wmlgraph` file.

## Things to know

- Some events run thousands of times a second (their description says so). Put
  **Every Nth time** or **Cooldown** straight after them.
- **Damage** and **Block a unit effect** apply to every unit, including yours.
- Only one graph can **Choose lane**.
- Variables reset at the start of each match.
- The Node Editor is new: graphs are checked against the mod runner, but their effect on a
  match has had little play-testing. **Game log** shows what loaded and what
  your Log nodes wrote.
- After a WARNO update, a hook that can no longer be found stays off and the
  game log says so.

The loader is [WarnoModLoader](https://github.com/Samy109/WarnoModLoader)
(GPL-3.0); its [graph reference](https://github.com/Samy109/WarnoModLoader/blob/main/docs/GRAPHS.md)
documents the file format.
