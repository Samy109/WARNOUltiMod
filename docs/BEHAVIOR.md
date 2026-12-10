# Behavior Editor: change units and weapons

Rules over the game's data, built into an ordinary WARNO mod.

![The Behavior Editor](screenshots/behavior.png)

## A rule in three choices

1. Press **New rule**, or **Ready-made** and pick one.
2. Choose **which units or weapons**, **what to change** and **how**.
3. Press **Show what this changes** to see each unit with its old and new value.
4. Tick the rules you want and press **Add to game**. WARNO's tools build the mod, which takes a few minutes.
5. Start WARNO from Steam. The mod is called **UltiMod Rules** and is already switched on.

**Remove from game** switches it off. Rules apply in the order listed, so two rules on the same value
stack. After a WARNO update, press **Add to game** again.

## Show details

For anything the three choices cannot say:

| Part | Meaning |
|---|---|
| In this file | which of the game's data files |
| Which | conditions that must all be true: `name`, `tag`, `text`, or any value name |
| Do | `multiply`, `set` or `add` a value; several rows are allowed |

A rule that changes nothing stops the build and names itself. For one-off edits of single objects,
use the **Editor** tab.

## Sharing

**Export** saves your ticked rules as one zip. **Import** takes that zip or a `.wmlrules` file.
Because the result is a normal WARNO mod, it can also be combined with other mods in **Combine**.
