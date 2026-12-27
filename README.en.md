# Aspiring Magic Master · 憧憬成为魔法大师

> A **data-driven talent tree framework** for **Minecraft 1.20.1 / Forge / Iron's Spells 'n Spellbooks**.
>
> **The mod ships no talent content.** There are no built-in talent pages, nodes, point sources or stats. Modpack authors create all content through the in-game visual editor or JSON.

- Version: 1.0.0
- Environment: Minecraft 1.20.1, Forge 47.4.29 (requires ≥ 47.4.0), Iron's Spells 'n Spellbooks 3.16.5+
- Requires `irons_spellbooks` (and its dependencies) on both client and server.
- Language: the full UI follows the game language — **English** (`en_us`) and **Simplified Chinese** (`zh_cn`).
- Installation: put `irontalents-1.0.0.jar` into `mods/`. On first start, `config/irontalents-common.toml` is generated.

> The internal mod ID and jar file name remain `irontalents` (Forge derives its automatic module name from the jar filename, so an ASCII name is required). The Forge mod list, UI title and translations show **憧憬成为魔法大师**.
>
> 中文文档：[README.md](README.md)

![Example talent tree](docs/panel-example-en.webp)
*Default clean view: both floating panels start collapsed and clicking a node opens its details. The example is for demonstration only and is not installed by the mod.*

---

## 1. Players

| Entry | What it does |
| --- | --- |
| Press **K** | Open / close the talent panel (rebindable in Options → Controls) |
| `/irontalents open` | Open the panel (from the server side too) |
| **Reset Talents** (top right) | Click twice to confirm. Clears all learned talents and refunds **exactly** the points recorded as invested |

The panel shows available talent points at the top, a scrollable talent page list on the left, a pannable/zoomable tree in the middle and details on the right.

- Click a node to see its name, icon, description, **effects** (numbers calculated for the current rank), **prerequisites**, cost and the Learn / Upgrade button.
- Node colors: **gold** = learned (with a rank badge such as `1/3`; maxed nodes say "Maxed"), **cyan** = available to learn, **purple** = prerequisites met but not enough points, **gray** = prerequisites not met.
- The server validates every learn: the node must exist, not be maxed, all prerequisites must meet their required ranks, and the player must have enough points.
- Multi-rank talents charge `cost` **per rank**; upgrading needs prerequisites and payment again.
- All effects are derived on the server from learned ranks on login, respawn, dimension change and `/irontalents reload`.
- Controls: drag empty space to pan, scroll to zoom, **Center** resets the view.

### Getting talent points

The framework does not force a point source. Modpacks decide (quest rewards, level-up scripts, boss drops...). Any command-capable source works:

```mcfunction
irontalents points add <player> 1     # requires OP level 2 / command block / function permissions
irontalents points set <player> 5
irontalents points                    # your own points
irontalents points get <player>
```

`starting_points` in `config/irontalents-common.toml` (default `0`) is given when a player's talent data is **first created**. Changing it later does not grant points retroactively.

> Points spent by the player are stored as `spent`; resetting refunds `spent` exactly. Ranks granted for free by an admin `/irontalents learn` do not add to `spent`.
> Player progress is saved per world in `<world>/data/irontalents_players.dat`.

### Player commands

| Command | Permission | Purpose |
| --- | --- | --- |
| `/irontalents open` | player | Open the panel |
| `/irontalents points [get]` | player | View your points / invested / total ranks |
| `/irontalents reset` | player | Reset all your talents and refund points |
| `/irontalents points get <player>` | OP 2 | View someone else's points |
| `/irontalents points add <player> <amount>` | OP 2 | Add points |
| `/irontalents points set <player> <amount>` | OP 2 | Set available points |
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
2. The panel starts clean: **Talent Pages** (left) and **Talent Details / Author Edit** (right) are collapsible floating panels, opened from the top buttons. The old top-left brand text is gone. Click **Enter Author Edit Mode** on the page, or open the Talent Pages panel and click **Author Edit** at its bottom. With an empty dataset a "New Talent Page" is created automatically and the editor panel opens.
3. Edit on the right / on the canvas (scroll the mouse wheel inside the right panel when it is tall):
   - **Page settings**: Name, Icon (type an ID or click **Select** to choose from your inventory or search all items by name/ID), Desc.
   - **+ New Talent** adds a node; click to select it; drag nodes to arrange them; X/Y can also be typed.
   - **Node fields**: Name, Icon, Cost, Rank (max rank), X/Y.
   - **Descriptions**: **Effect Description** is optional — when empty it is generated from the effects; you can also type your own override. **Author Description** holds up to three lines of flavour text. The player detail panel shows them as separate "Effect Description" and "Author Description" sections.
   - **Effects** are a list of visual cards; you can add several. Click **+ Add Effect** and choose **Attribute / Spell / Tag / Command**.
     - **Attribute**: click the picker on the card to search every registered attribute in the modpack (Iron's Spells namespace and mana/spell/cast/cooldown related attributes and addons are listed first). Enter **Value** and **Per rank**, and choose **Add / Base % / Total %**. Multiple attribute cards stack and each card can be deleted individually.
     - **Spell**: the picker lists all enabled spells and searches by name or ID (addons included). Template defaults: max mana +10 for attributes, Eldritch Blast for spells, `irontalents:example` for tags, and a `say ...` command for commands.
     - **Tag / Command**: type the fields directly; command cards also have an optional revoke command.
   - **Effects JSON (Advanced)**: a separate window opened from the effects header. It edits this node's complete `effects` array directly; the array is pretty-printed on open. Enter inserts a newline, Ctrl+Enter or **Apply** validates and applies, ESC closes. Normal authors can use visual cards only.
   - **Link**: click **Link**, then click the child talent, then its prerequisite nodes in turn (click a prerequisite again to remove it; click the source node again when done). Multiple prerequisites are allowed. A cycle is reported by validation before saving.
   - **Delete This Talent**: click twice to confirm. It removes the node from the current draft and cleans up references in other nodes.
   - **+ New Talent Page** (in the expanded Talent Pages panel) adds another page. Page and node IDs are generated by the editor and cannot be changed in the GUI (edit the JSON to rename IDs).
4. Click **Save**. The client checks locally, the server validates again, then writes pretty UTF-8 JSON to `config/irontalents/talents.json`, keeps a one-generation `talents.json.bak`, syncs to online players and reapplies existing talent effects immediately.
5. **Discard** leaves editing and throws away unsaved changes. With unsaved changes, ESC or the close button is blocked to prevent accidental loss.

Editor notes:

- Text input: click a field; `Enter` commits, `ESC` cancels the field, `Tab` commits; `Ctrl+A/C/X/V` work; Chinese text can be pasted from the clipboard. Clicking elsewhere commits a field; invalid numbers show a notice and restore the previous value. The Effects JSON window is the exception: Enter inserts a newline, Ctrl+Enter applies, ESC closes it.
- Each Save overwrites `talents.json` and keeps the previous file as `.bak` (one generation only). Avoid hand-editing the file while an editor is open.
- Deleting a whole talent page is currently done by editing JSON / removing it from the file, then `/irontalents reload`.
- The server rejects save packets from players without editing permission.

### Option B — Write `config/irontalents/talents.json` directly

Good for bulk work, copying or generating with scripts. After editing run `/irontalents reload`; `/irontalents validate` and the log show detailed errors.

A full sample is in [`examples/talents.example.json`](examples/talents.example.json) — **for demonstration only**. Copy it to `<game dir>/config/irontalents/talents.json`, run `/irontalents reload`, then `/irontalents points add <you> 6` and press K.

#### Data model

```jsonc
{
  "schema": 1,
  "trees": [
    {
      "id": "example",                    // lowercase letters, digits, _ . -; globally unique
      "name": "Example Talent Page",
      "icon": "minecraft:enchanted_book", // any registered item ID
      "description": "Shown in the right-side overview",
      "talents": [
        {
          "id": "root",                   // unique within this page
          "name": "Example: Initiation",
          "description": ["Author line 1", "Author line 2"], // a single string is accepted too
          "effect_description": "Optional authored effect summary; empty means auto-generate from effects",
          "icon": "irons_spellbooks:arcane_essence",
          "x": 0, "y": 0,                 // grid coordinates; 1 = one cell; may be negative
          "cost": 1,                      // price per rank, ≥ 0
          "max_rank": 1,                  // 1..512
          "requires": [                   // must all be satisfied to learn / upgrade; [] = starting node
            "other_node",                 // string = that prerequisite must be at least rank 1
            { "id": "another", "rank": 2 } // or an explicit required rank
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
- Defaults: `x`/`y` 0, `cost` 1, `max_rank` 1, `icon` `minecraft:enchanted_book`.
- `description` is the **author description** (flavour text) and accepts a string or an array of lines.
- `effect_description` is an optional **effect description** override. If empty/omitted, the detail panel generates the effect description automatically from `effects`. This field is presentation-only and never changes effect execution.
- Unknown fields are ignored. Unknown effect types, missing prerequisites, duplicate IDs, cycles and self-prerequisites are **errors** that block saving from the editor. Hand-edited files with errors are still loaded as far as possible and reported in the panel/log.
- Unknown item / Iron's attribute / spell references are **warnings**: missing items show a placeholder dot, unknown attributes or spells are skipped at runtime without crashing.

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
execute as @s run irontalents points add @s 1
```

See [`examples/point_rewards.mcfunction`](examples/point_rewards.mcfunction). A KubeJS 6 example (API differences between KubeJS minor versions may apply):

```js
// kubejs/server_scripts/irontalents_rewards.js
PlayerEvents.loggedIn(event => {
  event.server.runCommandSilent(`irontalents points add ${event.player.username} 1`)
})
```

You can also use `starting_points` or any quest system. KubeJS is not a hard dependency; `tag` effects and commands are enough for integration.

---

## 3. Data, sync and compatibility

- **Server-authoritative**: the server loads and validates `talents.json`; clients only display and request edits. Editing client files cannot grant points or bypass prerequisites.
- **Sync**: a full snapshot (definitions + that player's ranks / points / edit permission) is sent on login, on open request, after learn/reset/save and after `/irontalents reload`.
- **Files**:
  - Content: `<game dir>/config/irontalents/talents.json` (created by the editor; absent = empty dataset)
  - Settings: `<game dir>/config/irontalents-common.toml`
  - Player progress: `<world>/data/irontalents_players.dat` (Overworld SavedData)
  - Backup: `<game dir>/config/irontalents/talents.json.bak`
- **Localization**: all built-in UI, buttons, notices, command feedback and validator diagnostics follow the player's selected game language (English / Simplified Chinese) via `assets/irontalents/lang`. Author-written names and descriptions are displayed verbatim and are not machine-translated. Author content is not automatically localized.
- **Rendering**: the UI is laid out on a 960×540 virtual canvas and scales to fit the window; it works with common GUI scales. It was tested at 2560×1600 and 2560×1528 windows.
- **Known boundaries**:
  - Effects apply while a player is online; editing offline data is reconciled when they next log in.
  - Deleting/renaming node IDs leaves old player ranks as inert data (not shown / no effects). `/irontalents reset` affected players or keep IDs stable.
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
# Output: build/libs/irontalents-1.0.0.jar
```

- Source: `src/main/java/com/irontalents/...`
- Key classes: `data/TalentJson.java`, `data/TalentValidator.java` (model/validation); `player/TalentService.java`, `player/TalentEffects.java` (actions/effects); `client/TalentScreen.java` (player panel + author editor); `i18n/Phrase.java`, `i18n/L10n.java` (localization); `network/ModNetwork.java` (Forge SimpleChannel packets).
- Compile dependency only: `libs/irons_spellbooks-1.20.1-3.16.5.jar` (not shaded; Iron's Spells is a required runtime dependency). The jar is subject to its own license and is **not included in this repository** — get it from the official Iron's Spells 'n Spellbooks release and place it in `libs/` (keep the file name, or adjust the `fileTree` in `build.gradle`).
- Language files: `src/main/resources/assets/irontalents/lang/{en_us,zh_cn}.json`. Built-in UI templates are keyed by their Chinese source text; add a matching entry to both files when adding new text.

## 5. License

MIT. See `LICENSE`.
