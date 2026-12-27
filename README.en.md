# Aspiring Magic Master · 憧憬成为魔法大师

> A **data-driven talent tree framework** for **Minecraft 1.20.1 / Forge / Iron's Spells 'n Spellbooks**.
>
> **The mod ships no talent content.** There are no built-in talent pages, nodes, point sources or stats. Modpack authors create all content through the in-game visual editor or JSON.

- Version: 1.0.2
- Environment: Minecraft 1.20.1, Forge 47.4.29 (requires ≥ 47.4.0), Iron's Spells 'n Spellbooks 3.16.5+
- Requires `irons_spellbooks` (and its dependencies) on both client and server.
- Language: the full UI follows the game language — **English** (`en_us`) and **Simplified Chinese** (`zh_cn`).
- Installation: put `irontalents-1.0.2.jar` into `mods/`. On first start, `config/irontalents-common.toml` is generated.

> The internal mod ID and jar file name remain `irontalents` (Forge derives its automatic module name from the jar filename, so an ASCII name is required). The Forge mod list, UI title and translations show **憧憬成为魔法大师**.
>
> 中文文档：[README.md](README.md)

## What's new in v1.0.2

- **Independent point pools per talent page** — the top bar shows this page's available points; learning spends only that page's pool, and reset refunds each page's own invested points. Older single-pool saves migrate to the first page on first load.
- **Point rules** — a new button in the author-mode top bar opens a visual or raw-JSON editor for seven trigger types: advancement, block placed, block broken, item used, spell cast, entity killed and XP gained. Every `count` matches (or XP amount) awards the page `points` points.
- **Trigger prerequisites** — a new button in the node editor; a talent's `requires` and `trigger_requires` must both be satisfied. Player details show trigger prerequisites and whether they are met. Trigger progress persists and is not cleared by a talent reset.
- **New JSON fields** — `point_rules` on a talent page and `trigger_requires` on a node, both also editable as raw JSON.
- **UI refresh** — pure black backdrop; the top bar now holds Talent Pages, Center/zoom, Author Edit, Acquired Talents, Point Rules (edit mode only), Reset Talents and the current page's available points. **Acquired Talents** is an independent read-only window; clicking a node still opens Talent Details.
- **Per-page commands** — `/irontalents points ...` accepts an optional `[pageID]`. When several pages exist and it is omitted, the command lists the available page IDs.

![Example talent tree](docs/panel-example-en.webp)
*Full-window canvas with floating top/bottom drawers: the Talent Pages strip and the bottom Talent Details drawer start collapsed, so the canvas is never squeezed; Acquired Talents is a separate window, and clicking a node opens Talent Details. The example is for demonstration only and is not installed by the mod.*

![Author editor drawer](docs/editor-node-example-en.webp)
*Full-width bottom editor drawer with three columns: basics, descriptions/prerequisites, and effects. The canvas stays full-size underneath and the drawer can be collapsed.*

---

## 1. Players

| Entry | What it does |
| --- | --- |
| Press **K** | Open / close the talent panel (rebindable in Options → Controls) |
| `/irontalents open` | Open the panel (from the server side too) |
| **Reset Talents** (right side of the top bar) | Click twice to confirm. Clears all learned talents and refunds each page's invested points **exactly** |

The top bar holds **Talent Pages**, **Center / - / +**, **Author Edit** (when permitted), **Acquired Talents**, **Point Rules** (edit mode only), **Reset Talents** (when anything is learned or invested), this page's available points, and Close. The pannable/zoomable tree canvas fills the whole window with a pure black backdrop; **Talent Pages** opens a floating strip at the top, and selecting a node opens a full-width **Talent Details** drawer at the bottom. Neither floating panel squeezes the canvas.

- **Acquired Talents** opens an independent read-only window listing learned nodes grouped by page with `current / max` ranks; close it with ×, Esc or by clicking outside. Clicking a node on the canvas still opens only **Talent Details** at the bottom.
- Click a node to see its name, icon, description, **effects** (numbers calculated for the current rank), **prerequisites** (talent and trigger prerequisites), cost and the Learn / Upgrade button.
- Node colors: **gold** = learned (with a rank badge such as `1/3`; maxed nodes say "Maxed"), **cyan** = available to learn, **purple** = prerequisites met but not enough points, **gray** = prerequisites not met.
- The server validates every learn: the node must exist, not be maxed, all normal prerequisites must meet their required ranks, all trigger prerequisites must be satisfied, and the player must have enough points **on this page**.
- Multi-rank talents charge `cost` **per rank**; upgrading needs prerequisites and payment again.
- All effects are derived on the server from learned ranks on login, respawn, dimension change and `/irontalents reload`.
- Controls: drag empty space to pan, scroll to zoom, **Center** resets the view.

### Getting talent points

**Every talent page has its own independent point pool.** Authors can configure automatic sources in the **Point Rules** editor (see below), and modpacks can grant points with commands:

```mcfunction
irontalents points add <player> 1 <pageID>   # requires OP level 2 / command block / function permissions
irontalents points set <player> 5 <pageID>
irontalents points                            # your own points, listed per page
irontalents points get <player>
irontalents points get <player> <pageID>
```

- With only one page the trailing page ID may be omitted; with multiple pages it is required, and omitting it makes the command list the available page IDs.
- `starting_points` in `config/irontalents-common.toml` (default `0`) is given to **each existing page** when a player's talent data is **first created**. Changing it later does not grant points retroactively.
- Older single-pool saves (global `points` / `spent`) migrate to the first page on first load.

> Points spent by the player are recorded per page as invested points; resetting refunds each page's invested points exactly. Ranks granted for free by an admin `/irontalents learn` do not add to the invested amount.
> Player progress is saved per world in `<world>/data/irontalents_players.dat`.

### Player commands

| Command | Permission | Purpose |
| --- | --- | --- |
| `/irontalents open` | player | Open the panel |
| `/irontalents points [get]` | player | View your available points / invested / total ranks per page |
| `/irontalents reset` | player | Reset all your talents and refund points |
| `/irontalents points get <player> [pageID]` | OP 2 | View all pages or one page for another player |
| `/irontalents points add <player> <amount> [pageID]` | OP 2 | Add points to one page (page ID optional with a single page) |
| `/irontalents points set <player> <amount> [pageID]` | OP 2 | Set one page's available points (page ID optional with a single page) |
| `/irontalents reset <player>` | OP 2 | Reset another player |
| `/irontalents reload` | OP 2 | Reload `talents.json` and sync + reapply online players |
| `/irontalents validate` | OP 2 | Print data errors / warnings |
| `/irontalents editor` | OP 2 | Open the panel in author editing mode |
| `/irontalents learn <player> <pageID:talentID>` | OP 2 | Grant one rank for free, ignoring prerequisites/points |

---

## 2. Authors: two ways to create content

### Option A — In-game visual editor (recommended)

Requirements: the **singleplayer host** (even without cheats) or an **OP level 2** player.

1. Press **K** (or run `/irontalents editor`).
2. The panel uses a **full-window canvas with floating top/bottom drawers**. The **Talent Pages** button opens a horizontal floating page strip at the top; the full-width editor drawer can be folded/unfolded with **Author Edit** in the top bar or its own **×**. A permitted player enters author mode via **Author Edit** in the top bar (or the empty-state **Enter Author Edit Mode** button when there is no data). With an empty dataset a "New Talent Page" is created automatically and the bottom editor drawer opens.
3. The bottom editor drawer has three columns: basics on the left, descriptions and prerequisites in the middle, effects on the right. Scroll the mouse wheel over the effects column when it is long:
   - **Page settings**: Name, Icon (type an ID or click **Select** to choose from your inventory or search all items by name/ID), Desc.
   - **Canvas**: **right-click a blank area** to create a talent node on the nearest free coarse-grid cell. Left-click to select and drag nodes to arrange them; dragging also snaps to the coarse grid and will not stack onto an occupied cell. Grid dots show the snap targets. X/Y can also be typed as whole-cell coordinates in the bottom editor.
    - **Node fields**: left column — Name, **Icon** (the item shown inside), **Shape** (visual frame picker), Cost, Rank (max rank), X/Y, Delete This Talent; middle column — Effect Description, Author Description, prerequisites and Trigger Prereqs; right column — effect cards, Add Effect and Effects JSON.
     - **Shape**: click the Shape button to preview and pick **Circle / Diamond / Hexagon / Star / Shield**. The change applies immediately and can be changed again at any time. Node frames now use finer edge rendering and the inner item icon is sized to fit each shape, so it no longer looks as over-enlarged/pixelated as before. The shape is stored in the node data as `shape` and appears for players too.
   - **Descriptions**: **Effect Description** is optional — when empty it is generated from the effects; you can also type your own override. **Author Description** holds up to three lines of flavour text. The player detail panel shows them as separate "Effect Description" and "Author Description" sections.
   - **Point Rules**: click **Point Rules** in the top bar to edit the current page's point sources. **+ Add Rule** lets you choose one of seven trigger types and fill in target, count / XP and point reward; **Rules JSON** edits the raw `point_rules` array. The × on each card deletes it. Rule IDs are generated by the editor (use JSON to customize them).
   - **Trigger Prereqs**: the **Trigger Prereqs** button beside Prerequisites opens the current node's `trigger_requires` window. Added conditions appear as cards with target and count / XP fields; **Trigger JSON** edits the raw array. Trigger prerequisites and normal prerequisites are both shown in the draft.
   - **Effects** are a list of visual cards; you can add several. Click **+ Add Effect** and choose **Attribute / Spell / Tag / Command**.
     - **Attribute**: click the picker on the card to search every registered attribute in the modpack (Iron's Spells namespace and mana/spell/cast/cooldown related attributes and addons are listed first). Enter **Value** and **Per rank**, and choose **Add / Base % / Total %**. Multiple attribute cards stack and each card can be deleted individually.
     - **Spell**: the picker lists all enabled spells and searches by name or ID (addons included). Template defaults: max mana +10 for attributes, Eldritch Blast for spells, `irontalents:example` for tags, and a `say ...` command for commands.
     - **Tag / Command**: type the fields directly; command cards also have an optional revoke command.
   - **Effects JSON (Advanced)**: a separate window opened from the effects header. It edits this node's complete `effects` array directly; the array is pretty-printed on open. Enter inserts a newline, Ctrl+Enter or **Apply** validates and applies, ESC closes. Normal authors can use visual cards only.
   - **Link Prerequisite**: the bottom-bar Link button is gone. **Right-click an existing node on the canvas → Link Prerequisite**, then left-click its prerequisite nodes in turn (click a prerequisite again to remove it). Multiple prerequisites are allowed. Click the source node again, right-click anywhere on the canvas, or press Esc to finish. A cycle is reported by validation before saving.
   - **Delete This Talent**: click twice to confirm. It removes the node from the current draft and cleans up references in other nodes.
    - **+ New Talent Page** (at the right end of the floating Talent Pages strip in author mode) adds another page. Page and node IDs are generated by the editor and cannot be changed in the GUI (edit the JSON to rename IDs).
4. Click **Save** at the left of the bottom drawer's header. The client checks locally, the server validates again, then writes pretty UTF-8 JSON to `config/irontalents/talents.json`, keeps a one-generation `talents.json.bak`, syncs to online players and reapplies existing talent effects immediately.
5. **Discard** leaves editing and throws away unsaved changes. With unsaved changes, ESC or the close button is blocked to prevent accidental loss.

Editor notes:

- Text input: click a field; `Enter` commits, `ESC` cancels the field, `Tab` commits; `Ctrl+A/C/X/V` work; Chinese text can be pasted from the clipboard. Clicking elsewhere commits a field; invalid numbers show a notice and restore the previous value. The Effects JSON window is the exception: Enter inserts a newline, Ctrl+Enter applies, ESC closes it.
- Right-click actions: **right-click empty canvas = create a talent on the nearest free grid cell**; **right-click an existing node = node menu (Link Prerequisite)**. While linking, right-clicking first cancels linking. The canvas has no New Talent / Link Prerequisite buttons; Save and Discard live in the bottom drawer's header and the zoom/fit controls are in the top bar.
- Each Save overwrites `talents.json` and keeps the previous file as `.bak` (one generation only). Avoid hand-editing the file while an editor is open.
- Deleting a whole talent page is currently done by editing JSON / removing it from the file, then `/irontalents reload`.
- The server rejects save packets from players without editing permission.

### Option B — Write `config/irontalents/talents.json` directly

Good for bulk work, copying or generating with scripts. After editing run `/irontalents reload`; `/irontalents validate` and the log show detailed errors.

A full sample is in [`examples/talents.example.json`](examples/talents.example.json) — **for demonstration only**. Copy it to `<game dir>/config/irontalents/talents.json` and run `/irontalents reload`; with this single page, run `/irontalents points add <you> 6` (append `example` when multiple pages exist) and press K. The sample page contains four regular nodes plus one trigger-prerequisite demo node that unlocks after breaking 3 dirt blocks; the page also awards 1 point for every 8 blocks of any type broken.

#### Data model

```jsonc
{
  "schema": 1,
  "trees": [
    {
      "id": "example",                    // lowercase letters, digits, _ . -; globally unique
      "name": "Example Talent Page",
      "icon": "minecraft:enchanted_book", // any registered item ID
      "description": "Shown in the bottom overview drawer",
      "point_rules": [                    // optional: this page's own point sources
        { "id": "rule_break", "type": "block_break", "target": "minecraft:stone", "count": 10, "points": 1 }
      ],
      "talents": [
        {
          "id": "root",                   // unique within this page
          "name": "Example: Initiation",
          "description": ["Author line 1", "Author line 2"], // a single string is accepted too
          "effect_description": "Optional authored effect summary; empty means auto-generate from effects",
          "icon": "irons_spellbooks:arcane_essence",
          "shape": "hexagon",             // optional: circle / diamond / hexagon / star / shield; default circle
          "x": 0, "y": 0,                 // coarse grid coordinates; 1 = one cell
          "cost": 1,                      // price per rank, ≥ 0
          "max_rank": 1,                  // 1..512
          "requires": [                   // must all be satisfied to learn / upgrade; [] = starting node
            "other_node",                 // string = that prerequisite must be at least rank 1
            { "id": "another", "rank": 2 } // or an explicit required rank
          ],
          "trigger_requires": [           // optional: extra trigger prerequisites; must also be satisfied
            { "type": "xp_gain", "count": 100 }
          ],
          "effects": [
            { "type": "attribute", "attribute": "irons_spellbooks:max_mana", "amount": 10, "per_rank": 5, "operation": "add" }
          ]
        }
      ]
    }
  ]
}
```

- IDs may contain only lowercase letters, digits, `_`, `.`, `-`. References use `pageID:talentID` (e.g. `example:root`).
- Defaults: `x`/`y` 0, `cost` 1, `max_rank` 1, `icon` `minecraft:enchanted_book`, `shape` `circle`.
- `shape` accepts `circle`, `diamond`, `hexagon`, `star` or `shield`; any other value is a validation error. In-game, pick it visually in the editor instead of typing it.
- `x`/`y` are whole grid cells. If an older JSON file contains decimals they are rounded to the nearest cell when loaded; right-click creation and dragging snap to the coarse grid and save integer coordinates.
- `description` is the **author description** (flavour text) and accepts a string or an array of lines.
- `effect_description` is an optional **effect description** override. If empty/omitted, the detail panel generates the effect description automatically from `effects`. This field is presentation-only and never changes effect execution.
- `point_rules` is an optional **per-page point-source** array and `trigger_requires` is an optional **node trigger-prerequisite** array. Both use the same trigger fields; with neither present, older data behaves exactly as before. The next section defines their semantics.
- Unknown fields are ignored. Unknown effect types, missing prerequisites, duplicate IDs, cycles and self-prerequisites are **errors** that block saving from the editor. Hand-edited files with errors are still loaded as far as possible and reported in the panel/log.
- Unknown item / Iron's attribute / spell references are **warnings**: missing items show a placeholder dot, unknown attributes or spells are skipped at runtime without crashing. A missing item does not affect the selected frame shape.

#### Point sources and trigger prerequisites

`point_rules` lives on a talent page; `trigger_requires` lives on a node. Both use these fields:

| Field | Meaning |
| --- | --- |
| `id` | Only for `point_rules`; unique within the page. If omitted the loader generates `rule_1`, `rule_2`, ... (hand-written rules are easier to maintain with explicit IDs). |
| `type` | `advancement` / `block_place` / `block_break` / `item_use` / `spell_cast` / `entity_kill` / `xp_gain` |
| `target` | Block / item / spell / entity resource ID (e.g. `minecraft:stone`, `irons_spellbooks:fireball`); for advancements use the advancement ID (e.g. `minecraft:story/root`). Blank or `*` means any target; `xp_gain` needs no target. |
| `count` | For `xp_gain`, the XP amount required; otherwise the number of matches. Default 1; for `advancement` it is fixed at 1 (once per achievement). |
| `points` | Only for `point_rules`: points awarded per completed `count`, default 1. `trigger_requires` ignores it. |

- `point_rules`: whenever matching events accumulate to `count` (XP is counted by experience gained), the owning page is awarded `points`; the remainder keeps accumulating. Point-rule progress and trigger-prerequisite progress are both saved in player data. Resetting talents clears learned ranks and refunds points but does NOT clear this accumulated progress.
- `trigger_requires`: a node requires **all** of its trigger conditions to be met, in addition to the normal `requires`.
- `advancement` is checked directly against the player's completed advancements (blank / `*` = any advancement, at least one). Other types accumulate from player events. Trigger prerequisites are keyed per player by `(type, target)` and can be shared by multiple nodes or pages.
- Point-rule progress is tracked per `(page, rule ID)`, so different pages can use completely different sources; one block place, break, item use, spell cast, kill or XP event can match rules on several pages and award each of them independently.

### Built-in effect types

Each entry goes in a node's `"effects"` array. `per_rank` is optional (default 0). Let `r` be the learned rank (the UI previews rank 1 when unlearned):

| type | Fields | Behavior |
| --- | --- | --- |
| `attribute` | `attribute` (required), `amount` (required number), `per_rank` (optional number), `operation` (optional: `add` / `multiply_base` / `multiply_total`, default `add`) | Adds a transient attribute modifier. Value = `amount + per_rank × (r−1)`. `add` = vanilla ADDITION; `multiply_base` / `multiply_total` = vanilla MULTIPLY_BASE / MULTIPLY_TOTAL (`0.05` = +5%). Removed on reset / when no longer owned; other mods' modifiers are untouched. |
| `spell` | `spell` (required, e.g. `irons_spellbooks:eldritch_blast`) | Unlocks a learnable Iron's spell through Iron's own `SyncedSpellData.learnSpell`. Only spells actually granted by the talent system are remembered and revoked later; spells already learned naturally are kept on reset. **Note (verified on 3.16.5):** only the **Eldritch** school is flagged as requiring learning. Fireball and other schools are already known by Iron's rules, so this effect gives no visible unlock for them (the validator warns). Learnable IDs include `irons_spellbooks:eldritch_blast`, `abyssal_shroud`, `sonic_boom`, `planar_sight`, `telekinesis`, `sculk_tentacles`, `pocket_dimension`. |
| `tag` | `tag` (required, no whitespace) | Adds a scoreboard tag (`/tag`). Removed when revoked. Use a namespaced unique tag such as `irontalents:example/ember` to avoid touching other mods' tags. |
| `command` | `command` (required), `revoke_command` (optional) | Runs `command` once each time a rank is learned, as the player's command source with permission level 4 and suppressed output. Supports `%player%`, `%uuid%`, `%rank%` (new rank). On reset (or losing the talent), `revoke_command` runs once. A leading `/` is allowed. |

`command` details: commands are **not** re-run on login/respawn/normal reload (avoids reward exploits). `revoke_command` only runs when the player is reset or loses the talent. If you simply delete a talent containing `revoke_command` from JSON, existing online ranks remain as inert data; reset affected players first if needed.

### Common Iron's attribute IDs for `attribute`

`irons_spellbooks:max_mana`, `mana_regen`, `spell_power`, `spell_resist`, `cooldown_reduction`, `cast_time_reduction`, `summon_damage`, `casting_movespeed`, plus the nine schools × `_spell_power` and × `_magic_resist` (prefix: `fire_`, `ice_`, `lightning_`, `holy_`, `ender_`, `blood_`, `evocation_`, `nature_`, `eldritch_`). Any vanilla or modded attribute ID works too (e.g. `minecraft:generic.max_health`). The mod only applies the formula above as vanilla attribute modifiers; semantics of the value are defined by the attribute's owner.

### Granting points from a modpack

Any command-capable source works:

```mcfunction
# With multiple talent pages, pass the page ID after the amount; omit it when there is only one page.
execute as @s run irontalents points add @s 1 example
```

See [`examples/point_rewards.mcfunction`](examples/point_rewards.mcfunction). A KubeJS 6 example (API differences between KubeJS minor versions may apply):

```js
// kubejs/server_scripts/irontalents_rewards.js
const examplePageId = 'example'
PlayerEvents.loggedIn(event => {
  event.server.runCommandSilent(`irontalents points add ${event.player.username} 1 ${examplePageId}`)
})
```

You can also use `starting_points` or any quest system. KubeJS is not a hard dependency; `tag` effects and commands are enough for integration.

---

## 3. Data, sync and compatibility

- **Server-authoritative**: the server loads and validates `talents.json`; clients only display and request edits. Editing client files cannot grant points or bypass prerequisites.
- **Sync**: a snapshot (definitions + that player's ranks / per-page points and invested amounts / satisfied trigger-prerequisite nodes / edit permission) is sent on login, on open request, after learn/reset/save, after `/irontalents reload`, and whenever a point rule rewards points or a trigger prerequisite unlocks.
- **Files**:
  - Content: `<game dir>/config/irontalents/talents.json` (created by the editor; absent = empty dataset)
  - Settings: `<game dir>/config/irontalents-common.toml`
  - Player progress: `<world>/data/irontalents_players.dat` (Overworld SavedData; ranks, per-page points, point-rule progress and trigger-prerequisite progress)
  - Backup: `<game dir>/config/irontalents/talents.json.bak`
- **Localization**: all built-in UI, buttons, notices, command feedback and validator diagnostics follow the player's selected game language (English / Simplified Chinese) via `assets/irontalents/lang`. Author-written names and descriptions are displayed verbatim and are not machine-translated. Author content is not automatically localized.
- **Icons and shapes**: `icon` is the item drawn inside the node (any registered item ID from vanilla, Iron's Spells or addons; a missing item falls back to a placeholder dot). `shape` is the outer frame (`circle`, `diamond`, `hexagon`, `star` or `shield`) and is chosen visually in the editor.
- **Rendering**: the UI is laid out on a 960×540 virtual canvas and scales to fit the window. The backdrop is opaque pure black. Prerequisite links are **straight lines** between nodes. Node frames and links use cached polygons/sampled scanlines, with sampling density automatically lowered during active drags so panning and node dragging remain responsive. Node icons are scaled down per shape to avoid looking overly enlarged/pixelated.
- **Known boundaries**:
  - Effects apply while a player is online; editing offline data is reconciled when they next log in.
  - Deleting/renaming node IDs leaves old player ranks as inert data (not shown / no effects). `/irontalents reset` affected players or keep IDs stable.
  - Non-advancement triggers are not retroactive: adding a previously untracked `(type, target)` condition starts counting from future events only. `advancement` checks current completion state directly. Resetting talents does not clear point-rule or trigger-prerequisite progress.
  - Only the four effect types above exist; there is no hard-coded "reduce cooldown by X per spell" effect — compose attributes/formulas.
  - `command` effects are data-driven admin commands; only let trusted people edit `talents.json` or enter the editor as OP.

---

## 4. Build from source

```powershell
# Requires JDK 17+ (Gradle 8.8; tested with JDK 21 running Gradle and toolchain 17 compiling)
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'
# First put the Iron's Spells 'n Spellbooks 3.16.5 jar into libs/ (third-party jars are not bundled in this repo):
#   libs/irons_spellbooks-1.20.1-3.16.5.jar
.\gradlew.bat build
# Output: build/libs/irontalents-1.0.2.jar
```

- Source: `src/main/java/com/irontalents/...`
- Key classes: `data/TalentJson.java`, `data/TalentValidator.java`, `data/TalentTrigger.java` (model/triggers/validation); `player/TalentService.java`, `player/TalentEffects.java`, `player/TalentTriggers.java`, `player/TriggerEvents.java`, `player/PlayerTalentData.java` (per-page points, actions/effects, event triggers); `client/TalentScreen.java` (player panel + author editor); `i18n/Phrase.java`, `i18n/L10n.java` (localization); `network/ModNetwork.java` (Forge SimpleChannel packets).
- Compile dependency only: `libs/irons_spellbooks-1.20.1-3.16.5.jar` (not shaded; Iron's Spells is a required runtime dependency). The jar is subject to its own license and is **not included in this repository** — get it from the official Iron's Spells 'n Spellbooks release and place it in `libs/` (keep the file name, or adjust the `fileTree` in `build.gradle`).
- Language files: `src/main/resources/assets/irontalents/lang/{en_us,zh_cn}.json`. Built-in UI templates are keyed by their Chinese source text; add a matching entry to both files when adding new text.

## 5. License

MIT. See `LICENSE`.
