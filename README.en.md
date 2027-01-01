# Talent Atlas

A data-driven, visual talent tree **framework** for **Minecraft 1.20.1 / Forge**. The mod id is `talentatlas`; the jar ships no talent content and does not depend on Iron's Spells 'n Spellbooks. Modpack authors define talent pages in **data packs** and edit/test them with the in-game visual editor.

Chinese documentation: [README.md](README.md)

## Basics

- Version: `2.0.0`
- Environment: Minecraft 1.20.1, Forge 47.4.29 (requires >= 47.4.0)
- Dependencies: Forge and Minecraft only; install on both client and server
- Data source: server-side data packs; the dataset is synced to clients
- Key: `K` opens the talent panel by default

## Data pack format

One file per talent page:

```
<data pack>/
  pack.mcmeta                     # pack_format = 15 (1.20.1)
  data/<namespace>/talentatlas/trees/<path>.json
```

The tree id is `<namespace>:<path>` (for example `talentatlas_demo:starter`).
Node ids are unique inside their tree; a full node key is `talentatlas_demo:starter:root`.

Minimal example (a ready-to-use pack lives in `examples/datapack`):

```json
{
  "name": "Example Tree",
  "icon": "minecraft:enchanted_book",
  "description": "A minimal example.",
  "point_rules": [
    { "id": "mining", "type": "block_break", "target": "minecraft:stone", "count": 3, "points": 1 }
  ],
  "talents": [
    {
      "id": "root",
      "name": "Spark",
      "description": ["Start here."],
      "icon": "minecraft:blaze_powder",
      "x": 0,
      "y": 0,
      "cost": 0,
      "max_rank": 1,
      "requires": [],
      "effects": [
        { "type": "attribute", "attribute": "minecraft:generic.max_health", "amount": 2, "per_rank": 1, "operation": "add" }
      ]
    }
  ]
}
```

### Text and localization

Fields such as `name`, `description` and `effect_description` may contain either literal text or a Minecraft translation key (for example `talent.mypack.tree.root.name`). On the client every string is resolved through the active language: a known key shows the translation, an unknown one is displayed literally.

Put translations in the standard resource-pack location:

```
<resource pack or resource-bearing mod>/assets/<namespace>/lang/zh_cn.json
<resource pack or resource-bearing mod>/assets/<namespace>/lang/en_us.json
```

Do not embed per-language maps in the data-pack JSON.

### Fields

Tree file (`trees/<path>.json`):

| Field | Description |
|---|---|
| `name` | Tree name (required) |
| `icon` | Item id used as the icon, default `minecraft:enchanted_book` |
| `description` | Optional overview text |
| `point_rules` | Optional point reward rules |
| `talents` | Node array |

Node fields (normalized by the validator):

| Field | Description |
|---|---|
| `id` | Unique within the tree (lowercase letters, digits, `_ . -`), required |
| `name` | Talent name, required |
| `description` | String or string array shown in the details panel |
| `effect_description` | Optional manual effect summary; generated from effects when blank |
| `icon` | Item id, default `minecraft:enchanted_book` |
| `texture` | Optional PNG texture resource id for the node background (for example `mypack:textures/gui/node.png`, supplied by a resource pack or mod). Blank uses the built-in circular texture; the legacy `shape` field is ignored |
| `x`, `y` | Coarse grid coordinates (rounded) |
| `cost` | Points per rank, default 1 |
| `max_rank` | Maximum rank, default 1 |
| `requires` | Ordinary prerequisites; a string means rank 1, or use `{ "id": "...", "rank": 2 }`; all must be met by default, or any one when `require_mode` is `any` |
| `require_mode` | Optional: `all` (default, every entry required) or `any` (any one entry is enough); applies only to this node's `requires`. An empty `requires` is always satisfied as a starting node; in `any` mode a missing target or an insufficient rank never counts as satisfied |
| `blocked_by` | Optional blocking/anti-requisite array using the same format as `requires` (a string or `{ "id": "...", "rank": N }`). Once the player meets any entry's rank (`owned rank >= rank`), this node can no longer be learned or upgraded; any one satisfied entry blocks by default |
| `trigger_requires` | Trigger prerequisites; combined according to `trigger_mode` and checked together with `requires` |
| `trigger_mode` | Optional: `all` (default, every entry required) or `any` (any one entry is enough); applies only to this node's `trigger_requires`, never to `point_rules`; ordinary `requires` are still judged by `require_mode` (all by default) |
| `effects` | Effects; unknown types fail validation |

### Prerequisite combinations and blocking (require_mode / blocked_by)

Node prerequisites come in three groups. Learning/upgrading requires both of the following:

1. Ordinary prerequisites `requires`, combined by `require_mode` (`all` by default, every entry required; `"any"` needs just one satisfied entry). An empty `requires` is always satisfied as a starting node.
2. Trigger prerequisites `trigger_requires`, combined by `trigger_mode` (`all` by default). The two groups are independent; both must pass.

`blocked_by` is a negative condition: once satisfied, the node is forbidden. It uses the same format as `requires`. If the player meets any `blocked_by` entry's rank (omitting `rank` means rank 1), the node is blocked no matter what the ordinary prerequisites, trigger prerequisites and talent points say: it cannot be learned or upgraded any further. `blocked_by` only inspects current owned ranks and **never revokes ranks that are already learned**; it only prevents future learning/upgrades. It is not a forward dependency edge and is not part of prerequisite cycle detection. Resetting talents clears owned ranks, so the blocking condition stops applying as well.

```json
{
  "id": "frost_mastery",
  "name": "Frost Mastery",
  "description": ["Master fire or water, but once you specialise in one you cannot go back."],
  "requires": ["fire_root", { "id": "water_root", "rank": 2 }],
  "require_mode": "any",
  "blocked_by": ["fire_mastery", { "id": "berserker", "rank": 3 }],
  "effects": []
}
```

In this example the ordinary prerequisite passes once either `fire_root` (rank >= 1) or `water_root` (rank >= 2) is learned. However, once `fire_mastery` is owned or `berserker` reaches rank 3, the node becomes blocked and can no longer be learned or upgraded (owned ranks stay).

### Built-in effects

| type | Fields | Behaviour |
|---|---|---|
| `attribute` | `attribute`, `amount`, `per_rank`, `operation` | Applies an attribute modifier; operation is `add` / `multiply_base` / `multiply_total` (0.1 = 10% for the percentage operations) |
| `tag` | `tag` | Grants a scoreboard tag while owned; removed on reset/removal |
| `command` | `command`, optional `revoke_command` | Runs a command as permission level 4 on learn/upgrade and optionally on reset; supports `%player%`, `%uuid%`, `%rank%` |

The core intentionally provides only these three generic effect types. Other mods can be bridged through `command`, or through future extension APIs.

### Triggers

Shared by `point_rules` and `trigger_requires`:

| type | target |
|---|---|
| `advancement` | Advancement id; blank or `*` means any |
| `block_place` / `block_break` | Block id; blank or `*` means any |
| `item_use` | Item id; blank or `*` means any (items with a use duration count on finish) |
| `entity_kill` | Entity type id; blank or `*` means any |
| `xp_gain` | Target ignored; `count` is the required XP amount |
| `item_pickup` | Item id; blank or `*` means any (when the player picks up an item) |
| `item_crafted` | Item id; blank or `*` means any (when the player takes a crafted result) |
| `item_smelted` | Item id; blank or `*` means any (when the player takes a smelted result) |
| `block_interact` | Block id; blank or `*` means any (right-click/interact with a block; main hand only, once per interaction) |
| `entity_interact` | Entity type id; blank or `*` means any (interact with an entity; main hand only, once per interaction) |
| `dimension_enter` | Dimension id, e.g. `minecraft:the_nether`; blank or `*` means any (when the player enters a dimension) |
| `item_equip` | Item id; blank or `*` means any (when a new item is equipped in an armor or hand slot; clearing a slot does not count) |
| `player_death` | Target ignored; `count` = number of deaths (each death counts once for the dying player only) |
| `entity_hit` | Entity type id; blank or `*` means any (when the player attacks and hits an entity; once per attack) |
| `damage_taken` | Damage type id, e.g. `minecraft:lava` or `minecraft:fall`; blank or `*` means any (once per hurt event, not per damage point) |
| `player_level` | Target ignored; `count` = the required experience level threshold (reaching that level satisfies it: current or highest level >= threshold; it is not a count of level-ups) |
| `biome_visit` | Biome id, e.g. `minecraft:plains`; blank or `*` means any; `count` = number of entries into different biomes (staying in the same biome does not count again) |

Rule fields: `id` (only for `point_rules`, unique per tree), `type`, `target`, `count` (default 1), `points` (only for `point_rules`, default 1).
For block (`block_place` / `block_break` / `block_interact`), item (`item_use` / `item_pickup` / `item_crafted` / `item_smelted` / `item_equip`), entity type (`entity_kill` / `entity_interact` / `entity_hit`) and biome (`biome_visit`) triggers, `target` also accepts a tag written as `#namespace:path`, for example `#minecraft:logs`, `#minecraft:skeletons` or `#minecraft:is_forest`. The event counts when its actual ID belongs to that tag; tag contents are read from the current data pack at runtime (so `/reload` changes take effect). `advancement`, `dimension_enter` and `damage_taken` do not support tags; `xp_gain`, `player_death` and `player_level` ignore `target` (any value is treated as `*`) and do not support tags.
For `player_level`, `count` is the required experience level: a node trigger prerequisite checks the player's current or highest-ever level against it in real time, so a player who is already above the threshold on login/sync is immediately satisfied (no accumulation from zero), and it stays satisfied if the level later drops. In `point_rules`, each rule pays its `points` once when that level is first reached (a rule-progress flag records the claim), so dropping below and rising back does not pay again. For `player_death`, `count` is the accumulated number of deaths.
For `biome_visit`, `count` counts entries into different biomes: the first check (no record in an old save) counts as entering the current biome once; only a change of the current biome id adds 1, and staying in the same biome does not repeat. Dimension changes and teleports are judged by biome id changes the same way. The server checks every 20 ticks, and only reads the biome when the current dataset configures a `biome_visit` rule or trigger prerequisite. The last biome is persisted with the player data.
`trigger_mode` belongs to nodes only: `"any"` means any single entry in `trigger_requires` is enough (invalid entries never count as satisfied), while ordinary `requires` must still pass according to `require_mode` (all by default); omitting it or writing `"all"` keeps the original all-required behaviour.
Trigger progress is persisted and is not cleared by resetting talents.

Example `point_rules` for the new triggers:

```json
[
  { "id": "first_death", "type": "player_death", "count": 1, "points": 1 },
  { "id": "hit_skeleton", "type": "entity_hit", "target": "#minecraft:skeletons", "count": 10, "points": 2 },
  { "id": "lava_bath", "type": "damage_taken", "target": "minecraft:lava", "count": 1, "points": 1 },
  { "id": "level_30", "type": "player_level", "count": 30, "points": 3 },
  { "id": "explorer", "type": "biome_visit", "target": "minecraft:plains", "count": 1, "points": 1 }
]
```

Copy `examples/datapack` to `saves/<world>/datapacks/TalentAtlasDemo` (or `world/datapacks/` on a server) to try it. If it is not picked up, run `/datapack list`, optionally `/datapack enable "file/TalentAtlasDemo"`, then `/reload`.

## In-game editor

- Press `K` to open the panel; OP 2 players can enter **Author Edit** mode or use `/talentatlas editor`.
- Create/edit/delete trees and nodes, drag nodes, connect prerequisites, edit point rules, trigger prerequisites, effect cards and raw JSON.
- **Save location:** `<world>/datapacks/talentatlas_editor/data/<namespace>/talentatlas/trees/<path>.json`. Saving creates/enables the `talentatlas_editor` data pack automatically and reloads server resources.
- Saving writes **all currently loaded trees** into the editor pack (a copy of what is loaded); stale editor files for removed trees are deleted. To publish, copy `datapacks/talentatlas_editor` and rename it as your own data pack.
- The legacy `config/talentatlas/talents.json` is read only as a fallback when no data-pack trees exist. Old data is not migrated automatically and it is no longer the main save target.
- Saving syncs online players immediately; the server remains authoritative and validates every save.

## Commands (OP 2 where required)

| Command | Description |
|---|---|
| `/talentatlas open` | Ask the server to open the panel for you |
| `/talentatlas editor` | Open in author edit mode |
| `/talentatlas points` / `points get <player> [treeId]` | Show available points |
| `/talentatlas points add\|set <player> <amount> [treeId]` | Add or set page points |
| `/talentatlas reset [player]` | Reset all talents and refund points spent on the current tree |
| `/talentatlas learn <player> <treeId:nodeId>` | Admin grant one rank, ignoring prerequisites and cost; namespaced example: `talentatlas_demo:starter:root` |
| `/talentatlas reload` | Rediscover and reload data packs, then resync online players |
| `/talentatlas validate` | Validate the current dataset and print diagnostics |

## Build

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'   # any JDK 17+
cd irontalents
.\gradlew.bat build --no-daemon --console=plain
# Output: build/libs/talentatlas-2.0.0.jar
```

No third-party jars are needed in `libs/`; Gradle resolves Minecraft/Forge dependencies itself.

## License

MIT; see [LICENSE](LICENSE).
