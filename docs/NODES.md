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

The node list starts with 66 simple nodes. A mod reads like a sentence: **When** something happens,
**If** something is true, **Do** something.

| Group | Nodes |
|---|---|
| When | a mission is planned, sets off, or is under way |
| If: the fight | enemies close or few, target defended, weak, far or close, units hurt or healthy, force large or small, mission kind, any single check |
| If: unit types | we have infantry, armour or helicopters; enemy infantry, armour, helicopters or planes are close |
| If: timing | past or before a minute, a dice roll, only once, every so often, every Nth time, do several things |
| Do: orders | attack head on or from the side, rush, advance carefully, move, hold, hunt the nearest enemy, smoke, fire on the position, assault or occupy buildings, unload |
| Do: by unit type | infantry, armour, vehicles or helicopters act alone; keep commanders or supply back |
| Do: the mission | cancel it, start another like it, write to the log |
| Game rules | more or fewer attacks, defences, air strikes, artillery or recon; quiet opening; hold attacks until a minute; attack only in strength; ban a mission type; damage; route caution |

Game rules need no wires. Orders need no setup: the units you order stop taking the game's orders
until their mission ends, the others carry on as usual, and the same order is not repeated more than
every 15 seconds. **Wait between repeats** counts for each mission separately.

Two limits protect the game: the computer is asked for at most 3 missions of a kind above its own
number, and a held attack is released after 600 refused attempts. Both can be raised in
`<WARNO>\wml\wml.ini` under `[loader]` (`max_extra_missions`, `max_hold`). Tick **Show every node** to mix in the advanced nodes; they share the same wires.

The newer simple nodes have not all been tried in a match.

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

Load the **Attack from the side** example. **Order units** sends that attack's units to the target
plus your offset (the map is about two million wide), and they stop taking the game's own orders.
**Take over mission** goes further and hands you a whole mission from the moment it sets off.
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
