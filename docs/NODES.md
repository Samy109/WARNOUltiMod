# Node Editor: change how WARNO behaves, without code

Wire boxes together to change the computer opponent's decisions and some
gameplay rules, press **Add to game**, then start WARNO from Steam. Single player only.

To change unit and weapon values instead, use the [Behavior Editor](BEHAVIOR.md).

![The Node Editor](screenshots/nodes.png)

## Your first mod, no wiring

1. Open the **Node Editor** and press **Easy builder** (it opens by itself the first time), or **Ready-made**.
2. Pick what you want to change, for example **Attack with bigger groups**.
3. Set the number and press **Make this mod**.
4. Check the WARNO folder at the bottom and press **Add to game**.
5. Start WARNO from Steam and play a skirmish.

| Easy mods | |
|---|---|
| Attack more often | Attack with bigger groups |
| No air strikes, artillery or another mission type | Tougher or weaker units |
| More careful routes | Give up on badly hurt attacks (experimental) |
| Hunt the nearest enemy (experimental) | Attack from the side (experimental) |
| Send a second wave (experimental) | |

Each one makes an ordinary graph: the right-hand panel says in plain English what it does, and you
can change any number on it.

**Add to game** puts the mod loader and your ticked graphs into the game folder. They stay until you
press **Remove from game**, so do that before playing multiplayer. Press **Add to game** again after
changing a graph.

## When, If, Do

The node list starts with these. A mod reads like a sentence:

- **When** a mission is planned, sets off or is under way,
- **If** the mission is an attack, or enemies nearby are more than 5, or its health is less than 40%,
- **Do** attack from the side, order units at the nearest enemy, send another wave or cancel it.

**Game rules** are single nodes that need no wires: more or fewer attacks, attack only in strength,
ban a mission type, damage, route caution. To give attacks your own orders, add **Let me give attacks
orders**. Tick **Show every node** for everything below.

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

**Export** saves this graph, everything ticked or an imported code mod as one zip to send.
**Import** takes a zip, `.dll` or `.wmlgraph`; press **Add to game** afterwards. Files are checked
on the way in and out, and ones that could harm a PC are refused. Code mods run inside the game, so
still only import from people you trust. What to send others:
[Sharing mods](https://github.com/Samy109/WarnoModLoader/blob/main/docs/SHARING_MODS.md).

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
