# 天赋星图 · Talent Atlas

面向 **Minecraft 1.20.1 / Forge** 的数据驱动可视化天赋树**框架**。modId 为 `talentatlas`，jar 里不内置任何天赋内容，也不依赖 Iron's Spells 'n Spellbooks。整合包作者用**数据包**定义天赋页，用游戏内可视化编辑器编辑和测试。

English documentation: [README.en.md](README.en.md)

## 基本信息

- 版本：`2.0.0`
- 环境：Minecraft 1.20.1，Forge 47.4.29（要求 ≥ 47.4.0）
- 依赖：仅 Forge 和 Minecraft；客户端与服务端都需要安装本模组
- 数据来源：服务端加载的数据包，内容通过同步包发给客户端
- 键位：默认按 `K` 打开天赋面板

## 数据包格式

每个天赋页一个文件：

```
<数据包>/
  pack.mcmeta                     # pack_format = 15（1.20.1）
  data/<命名空间>/talentatlas/trees/<路径>.json
```

天赋页 ID 就是 `<命名空间>:<路径>`，例如 `talentatlas_demo:starter`。
节点 ID 在页内唯一，完整节点键是 `talentatlas_demo:starter:root`。

最小示例（`examples/datapack` 里有可直接使用的完整示例包）：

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

### 文本与本地化

`name`、`description`、`effect_description` 等文本可以直接写普通文本，也可以写 Minecraft 翻译键（例如 `talent.mypack.tree.root.name`）。客户端显示时会通过当前语言解析：有对应条目就显示译文，没有就原样显示文本。

翻译文件按标准资源包位置提供：

```
<资源包或带资源的模组>/assets/<命名空间>/lang/zh_cn.json
<资源包或带资源的模组>/assets/<命名空间>/lang/en_us.json
```

不要在数据包 JSON 里直接写多语言映射。

### 字段说明

天赋页（`trees/<路径>.json`）：

| 字段 | 说明 |
|---|---|
| `name` | 天赋页名称（不能为空） |
| `icon` | 物品 ID，用作图标，默认 `minecraft:enchanted_book` |
| `description` | 可选，显示在概览中的介绍 |
| `point_rules` | 可选，点数获取规则数组 |
| `talents` | 节点数组 |

节点最终会被校验器规范化；常用字段：

| 字段 | 说明 |
|---|---|
| `id` | 页内唯一 ID（小写字母、数字、`_ . -`），必填 |
| `name` | 节点名称，必填 |
| `description` | 字符串或字符串数组，显示在详情中 |
| `effect_description` | 可选，手写的效果描述；留空时按效果自动生成 |
| `icon` | 物品 ID，默认 `minecraft:enchanted_book` |
| `texture` | 可选，节点底图 PNG 的资源路径（如 `mypack:textures/gui/node.png`，需由资源包或模组提供）；留空使用内置圆形贴图。旧字段 `shape` 会被忽略 |
| `x`, `y` | 粗网格坐标（会取整），决定节点位置 |
| `cost` | 每级消耗的点数，默认 1 |
| `max_rank` | 最大等级，默认 1 |
| `requires` | 普通前置数组；字符串表示要求至少 1 级，也可写 `{ "id": "...", "rank": 2 }`；默认全部满足才可学习，可用 `require_mode` 改为任意一个满足 |
| `require_mode` | 可选，`all`（默认，全部满足）或 `any`（任意一个满足）；仅作用于本节点的 `requires`。`requires` 为空时始终视为起点满足；`any` 时缺失的目标或等级不足的条目都算未满足 |
| `blocked_by` | 可选，封锁/互斥前置数组，格式与 `requires` 相同（字符串或 `{ "id": "...", "rank": N }`）。玩家对任意一条达到要求等级（已学等级 ≥ rank）后，该节点不能继续学习或升级；默认任意一条满足即封锁 |
| `trigger_requires` | 触发前置数组；与普通前置同时判定，组合方式由 `trigger_mode` 决定 |
| `trigger_mode` | 可选，`all`（默认，全部满足）或 `any`（任意一个满足）；仅作用于本节点的 `trigger_requires`，不影响 `point_rules`，普通 `requires` 仍按 `require_mode` 判定（默认全部满足） |
| `effects` | 效果数组；未识别类型会在校验时报错 |

### 前置组合与封锁（require_mode / blocked_by）

节点的前置分为三组，判定时同时满足以下两部分：

1. 普通前置 `requires`：按 `require_mode` 组合，缺省为 `all`（全部满足）；写 `"any"` 时，列表中任意一条满足即可（`requires` 为空仍视为起点满足，不会因为空列表而无法学习）。
2. 触发前置 `trigger_requires`：按 `trigger_mode` 组合，缺省为 `all`；与普通前置互不影响，两组都通过才可学习/升级。

`blocked_by` 是“已满足则禁止”的否定条件，与 `requires` 格式相同。玩家对任意一个 `blocked_by` 条目达到要求等级（不写 `rank` 即为 1 级）时，该节点就会被封锁：无论普通前置、触发前置和天赋点如何，都不能再学习或升级。`blocked_by` 只检查当前已学等级，**不会自动撤销已经学到的等级**，只阻止后续学习/升级；它也不是正向依赖边，不参与前置循环检测。重置天赋后已学等级清零，封锁条件随之不再满足。

```json
{
  "id": "frost_mastery",
  "name": "冰霜精通",
  "description": ["同时掌握火焰或水流之力，但一旦专精其一便无法回头。"],
  "requires": ["fire_root", { "id": "water_root", "rank": 2 }],
  "require_mode": "any",
  "blocked_by": ["fire_mastery", { "id": "berserker", "rank": 3 }],
  "effects": []
}
```

上例中，只要已学 `fire_root`（≥1 级）或 `water_root`（≥2 级）任意一个，普通前置即通过；但一旦已学 `fire_mastery`，或 `berserker` 已学到 3 级，就会触发封锁，该节点之后无法继续学习/升级（已学等级保留）。

### 内置效果

| type | 字段 | 作用 |
|---|---|---|
| `attribute` | `attribute`, `amount`, `per_rank`, `operation` | 对已注册属性添加修饰符；`operation` 为 `add` / `multiply_base` / `multiply_total`（后两者在 JSON 中用 0.1 表示 10%） |
| `tag` | `tag` | 学习期间授予玩家计分板标签，重置/移除后收回 |
| `command` | `command`, `revoke_command`（可选） | 学习/升级时以 OP 4 执行指令；`revoke_command` 在重置时执行。支持 `%player%`、`%uuid%`、`%rank%` 占位符 |

核心只提供以上三种通用效果；其他模组的能力可用 `command` 桥接，或等待后续扩展接口。

### 触发器

`point_rules` 和 `trigger_requires` 共用以下类型：

| type | target |
|---|---|
| `advancement` | 进度 ID；留空或 `*` = 任意成就 |
| `block_place` / `block_break` | 方块 ID；留空或 `*` = 任意方块 |
| `item_use` | 物品 ID；留空或 `*` = 任意物品（有使用时间的物品在使用完成时计数） |
| `entity_kill` | 实体类型 ID；留空或 `*` = 任意实体 |
| `xp_gain` | 忽略 target；`count` 表示需要的经验值 |
| `item_pickup` | 物品 ID；留空或 `*` = 任意物品（玩家捡起物品时） |
| `item_crafted` | 物品 ID；留空或 `*` = 任意物品（玩家从合成格取出成品时） |
| `item_smelted` | 物品 ID；留空或 `*` = 任意物品（玩家从熔炉等取出成品时） |
| `block_interact` | 方块 ID；留空或 `*` = 任意方块（主手右键/交互方块时，每次交互只计一次） |
| `entity_interact` | 实体类型 ID；留空或 `*` = 任意实体（主手与实体交互时，每次交互只计一次） |
| `dimension_enter` | 维度 ID，例如 `minecraft:the_nether`；留空或 `*` = 任意维度（玩家切换维度进入时） |
| `item_equip` | 物品 ID；留空或 `*` = 任意物品（装备栏/主手/副手换上新物品时；清空装备不计） |
| `player_death` | 忽略 target；`count` = 需要死亡的次数（玩家每次死亡计 1，仅统计死亡玩家本人） |
| `entity_hit` | 实体类型 ID；留空或 `*` = 任意实体（玩家攻击命中实体时计 1，每次攻击只计一次） |
| `damage_taken` | 伤害类型 ID，例如 `minecraft:lava`、`minecraft:fall`；留空或 `*` = 任意伤害（每次受伤计 1，不按伤害数值） |
| `player_level` | 忽略 target；`count` = 目标经验等级阈值（达到过该等级即满足：当前或历史最高等级 ≥ 阈值；不是累计升级次数） |
| `biome_visit` | 生物群系 ID，例如 `minecraft:plains`；留空或 `*` = 任意群系；`count` = 进入不同群系的次数（同一群系持续停留不重复计数） |

规则字段：`id`（仅 `point_rules` 需要，页内唯一）、`type`、`target`、`count`（默认 1）、`points`（仅 `point_rules` 使用，默认 1）。
`target` 在方块（`block_place` / `block_break` / `block_interact`）、物品（`item_use` / `item_pickup` / `item_crafted` / `item_smelted` / `item_equip`）、实体类型（`entity_kill` / `entity_interact` / `entity_hit`）和生物群系（`biome_visit`）触发器上还支持标签写法 `#namespace:path`，例如 `#minecraft:logs`、`#minecraft:skeletons`、`#minecraft:is_forest`；事件的实际 ID 属于该标签即算命中，标签内容按当前数据包实时解析（`/reload` 后生效）。`advancement`、`dimension_enter` 和 `damage_taken` 不支持标签；`xp_gain`、`player_death`、`player_level` 忽略 target（写成任意值都会按 `*` 处理），也不支持标签。
`player_level` 的 `count` 是目标经验等级：节点触发前置按“当前等级或历史最高等级 ≥ count”实时判定，因此玩家登录/同步时已经高于阈值也能直接满足，不需要从 0 开始累计；达到后即使等级下降也仍算满足。作为 `point_rules` 使用时，每条规则在首次达到 `count` 级时奖励一次 `points`（用规则进度标记已领取），之后等级下降再升回来不会重复发点；`player_death` 的 `count` 是累计死亡次数。
`biome_visit` 的 `count` 是“进入不同群系”的次数：玩家首次被检查（旧存档没有记录）视为进入当前群系一次；只有当前群系 ID 与上次记录不同才 +1，持续停留不会重复。跨维度或传送后同样按群系 ID 变化判断。服务端每 20 tick 检查一次，且只有当前数据集配置了 `biome_visit` 规则或触发前置时才读取群系；上次群系随玩家数据持久化。
`trigger_mode` 只属于节点：写 `"any"` 时，`trigger_requires` 中任意一条满足即可（无效条目永远不会被算作满足），但普通 `requires` 仍须按 `require_mode` 通过（默认全部满足）；省略或写 `"all"` 保持原有的全部满足行为。
触发器进度会持久保存，重置天赋不会清空。

新增触发器的 `point_rules` 示例：

```json
[
  { "id": "first_death", "type": "player_death", "count": 1, "points": 1 },
  { "id": "hit_skeleton", "type": "entity_hit", "target": "#minecraft:skeletons", "count": 10, "points": 2 },
  { "id": "lava_bath", "type": "damage_taken", "target": "minecraft:lava", "count": 1, "points": 1 },
  { "id": "level_30", "type": "player_level", "count": 30, "points": 3 },
  { "id": "explorer", "type": "biome_visit", "target": "minecraft:plains", "count": 1, "points": 1 }
]
```

把 `examples/datapack` 复制到存档的 `saves/<世界>/datapacks/TalentAtlasDemo`（或服务端 `world/datapacks/`）即可测试；如果未被识别，在游戏里运行 `/datapack list`，必要时执行 `/datapack enable "file/TalentAtlasDemo"`，然后 `/reload`。

## 游戏内可视化编辑器

- 按 `K` 打开面板；拥有 OP 2 的玩家可在面板里进入「作者编辑」，或使用 `/talentatlas editor`。
- 支持天赋页/节点的增删改、节点拖动、前置连线、点数获取规则、触发前置、效果卡片、原始 JSON 编辑。
- **保存位置**：`<存档>/datapacks/talentatlas_editor/data/<命名空间>/talentatlas/trees/<路径>.json`。保存时会自动创建/启用 `talentatlas_editor` 数据包并触发服务端重载。
- 保存会把当前加载的**所有**天赋页写进编辑器数据包（即对已加载内容生成可编辑副本）；已经不在数据集中的编辑器旧文件会被删除。要发布给其他整合包时，复制 `datapacks/talentatlas_editor` 改名为你的数据包即可。
- 旧版 `config/talentatlas/talents.json` 只在**没有任何数据包天赋页**时作为兼容读取，不提供旧版数据自动迁移，也不作为主要编辑保存目标。
- 编辑器/命令保存后立即同步给在线玩家；服务端是数据权威，客户端不能绕过校验。

## 命令（OP 2 需要权限）

| 命令 | 说明 |
|---|---|
| `/talentatlas open` | 向自己发送打开面板的请求 |
| `/talentatlas editor` | 以作者编辑模式打开 |
| `/talentatlas points` / `points get <玩家> [页ID]` | 查看可用天赋点 |
| `/talentatlas points add\|set <玩家> <数量> [页ID]` | 增加/设置本页点数 |
| `/talentatlas reset [玩家]` | 重置全部天赋并返还本页已投入点数 |
| `/talentatlas learn <玩家> <页ID:节点ID>` | 管理员直接授予一级（无视前置和点数）；含命名空间页的完整写法如 `talentatlas_demo:starter:root` |
| `/talentatlas reload` | 重新发现并重载数据包、同步在线玩家 |
| `/talentatlas validate` | 检查当前数据集并输出错误/警告 |

## 构建

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'   # 任意 JDK 17+ 均可
cd irontalents
.\gradlew.bat build --no-daemon --console=plain
# 产物：build/libs/talentatlas-2.0.0.jar
```

不需要在 `libs/` 放任何第三方 jar；依赖由 Gradle 从 Minecraft/Forge 仓库解析。

## 许可

MIT，详见 [LICENSE](LICENSE)。
