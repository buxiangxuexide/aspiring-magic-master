# 憧憬成为魔法大师

> 面向 **Minecraft 1.20.1 / Forge / Iron's Spells 'n Spellbooks** 的数据驱动天赋树**框架**。
>
> **本模组不内置任何具体天赋内容。** 默认没有任何天赋页、节点、点数来源或数值；所有内容都由整合包作者通过可视化编辑器或 JSON 创建。
>
> English documentation: [README.en.md](README.en.md)

- 版本：1.0.0
- 环境：Minecraft 1.20.1、Forge 47.4.29（要求 ≥ 47.4.0）、Iron's Spells 'n Spellbooks 3.16.5+
- 依赖：必须同时安装 `irons_spellbooks`（及其依赖）。客户端与服务端都要安装本模组。
- 语言：界面、按钮、提示、指令反馈和校验信息会跟随游戏语言自动切换（**简体中文 / English**）。作者写在 JSON 里的名称与描述按原文显示。
- 安装：把 `irontalents-1.0.0.jar` 放进 `mods/` 即可。首次启动会生成 `config/irontalents-common.toml`。
- 内部 modId 与 jar 文件名保持 `irontalents`（Forge 会自动从 jar 文件名推导模块名，纯中文文件名会导致启动失败）；Forge 模组列表、界面标题和语言里的显示名称已改为「憧憬成为魔法大师」。这样也兼容已有存档、配置目录与指令。

![示例天赋树](docs/panel-example.webp)
*默认简洁视图：两侧浮窗预先收起，点击节点会自动展开详情。示例数据仅用于演示，不会随模组安装。*

![作者编辑器](docs/editor-example.webp)
*作者编辑器：可视化效果卡片、可搜索的属性选择器，以及独立的高级效果 JSON 窗口。*

---

## 1. 玩家：看得到、点得动的天赋面板

| 入口 | 说明 |
| --- | --- |
| 按 **K** | 打开 / 关闭天赋面板（可在「控制 → 按键绑定」中改键） |
| `/irontalents open` | 打开面板；有命令权限的情况下也可用于其他玩家 |
| 面板右上角「重置天赋」 | 点击两次确认，清空全部已学天赋并**精确返还**已投入的天赋点 |

面板功能：

- 顶部显示**可用天赋点**；左侧是天赋页列表（支持滚动），中间是可拖拽平移、滚轮缩放的天赋树画布，右侧是选中节点的详情。
- 点击节点查看：名称、图标、描述、**效果**（按当前等级计算数值）、**前置条件**是否满足、消耗，以及「学习 / 提升等级」按钮。
- 节点状态一眼可辨：
  - **金色**：已学习（显示等级徽章 `1/3`，满级后按钮变为「已满级」）；
  - **青色 + 右上角 + 徽章**：可以学习；
  - **紫色**：前置已满足但点数不足；
  - **灰色**：前置未满足。
- 学习由服务端校验：节点存在、未满级、所有前置达到要求等级、点数足够。点数不足 / 前置不足时按钮会直接说明原因。
- 多级天赋：`cost` 是**每一级**的花费；升到下一级需要再次满足前置并支付 `cost`。
- 所有效果由服务端根据「已学等级」推导，登录、重生、换维度、`/irontalents reload` 后会自动重新应用；不会因为客户端改包而刷天赋。

### 获得天赋点

**框架不强制任何点数来源**，由整合包自行决定：任务奖励、升级脚本、Boss 掉落……只要能执行指令即可：

```mcfunction
# 给某位在线玩家 +1 点（需要 OP 2 / 命令方块 / 数据包函数等权限）
irontalents points add <玩家名> 1

# 直接设为 5 点
irontalents points set <玩家名> 5

# 查看自己 / 某人的点数
irontalents points
irontalents points get <玩家名>
```

另外，`config/irontalents-common.toml` 里的 `starting_points`（默认 `0`）决定**第一次创建该玩家天赋数据时**的初始点数。只对新玩家数据生效，之后修改不会补发。

> 玩家主动学习扣除的点数记录在 `spent` 中；重置时按 `spent` 原样返还。管理员用 `/irontalents learn` 免费授予的等级不会增加 `spent`。
> 玩家进度按世界存档保存在 `<世界文件夹>/data/irontalents_players.dat`（Overworld 数据）。

### 玩家指令速查

| 指令 | 权限 | 用途 |
| --- | --- | --- |
| `/irontalents open` | 玩家自己 | 打开面板 |
| `/irontalents points [get]` | 玩家自己 | 查看自己的点数 / 已投入 / 等级数 |
| `/irontalents reset` | 玩家自己 | 重置自己的全部天赋并返还点数 |
| `/irontalents points get <玩家>` | OP 2 | 查看他人点数 |
| `/irontalents points add <玩家> <数量>` | OP 2 | 增加点数 |
| `/irontalents points set <玩家> <数量>` | OP 2 | 设置可用点数 |
| `/irontalents reset <玩家>` | OP 2 | 重置他人天赋 |
| `/irontalents reload` | OP 2 | 重新读取 `talents.json`，并将变化同步给在线玩家 |
| `/irontalents validate` | OP 2 | 检查数据并输出错误 / 警告 |
| `/irontalents editor` | OP 2 | 以作者编辑模式打开面板 |
| `/irontalents learn <玩家> <天赋页ID:天赋ID>` | OP 2 | 免费直接授予一级（无视前置与点数、不扣点），用于测试或奖励 |

---

## 2. 作者：两种创建方式，同一份数据

### 方式 A：游戏内可视化编辑器（推荐入门）

条件：**单人存档的房主**（无论是否开作弊）或 **OP 2 级**玩家。

1. 按 **K** 打开面板（或 `/irontalents editor`）。
2. 面板默认采用简洁模式：左侧 **「天赋页」** 和右侧 **「天赋详情 / 作者编辑」** 都是可收起的浮窗，用顶部按钮展开，左上角不再显示模组名字。进入作者模式可以点页面里的 **「进入作者编辑模式」**，或展开「天赋页」浮窗后点底部的 **「作者编辑」**。空数据时会自动创建一个「新天赋页」并打开右侧编辑浮窗。
3. 右侧编辑（内容较长时，在面板内滚动鼠标滚轮）：
   - **页设置**：名称、图标（可输入物品 ID，也可点「选择」从物品栏选择或按名称/ID 搜索整合包全部物品）、简介。
   - 画布：点击 **「+ 新天赋」** 添加节点，点击选中，拖动摆位；也可以在右侧手动填 X/Y。
   - **节点设置**：名称、图标、消耗、最大等级、X/Y。
   - **描述**：`效果描述` 可以留空（留空时自动按效果生成），也可以手写覆盖；`作者描述` 最多三行风味文字。玩家详情页会分开展示「效果描述」和「作者描述」。
   - **效果**：改用可视化卡片列表，可同时添加多条。点 **「+ 添加效果」**，在弹出的选项里选 **属性 / 法术 / 标签 / 指令**。
     - **属性**：点卡片上的选择器，搜索整合包中已注册的全部属性（铁魔法命名空间与法力、法术、吟唱、冷却等相关的属性/附属优先显示）。填 **数值**、**每级**，再用 **加算 / 基础% / 总值%** 选择运算方式。多张属性卡可叠加；每张卡都能单独删除。
     - **法术**：选择器列出当前启用的全部法术，可按名称或 ID 搜索（含附属）。属性默认最大法力 +10，法术默认邪术冲击波，标签默认 `irontalents:example`，指令默认 `say ...`。
     - **标签** / **指令**：直接填字段；指令卡还提供可选的撤销指令。
   - **效果 JSON（高级）**：效果区右上角的独立窗口，直接编辑当前节点的完整 `effects` 数组。窗口内会先格式化；Enter 换行、Ctrl+Enter 或「应用」提交，ESC 取消。普通作者用可视化卡片即可，不需要写 JSON。
   - **连接前置**：点击后，先点作为「子天赋」的节点，再依次点击它的前置节点（再点一次前置可取消）。可以连续给同一个子天赋添加多个前置；再次点击源节点或「完成连接」结束。连错或造成循环时，保存前的校验会给出明确报错。
   - **删除此天赋**：第一次点会变成「再次点击确认删除」，确认后从当前编辑稿移除该节点，并自动清理其他节点上对它的前置引用。
   - **+ 新建天赋页**：展开左侧「天赋页」浮窗后，可在底部重新建页。页 ID 和节点 ID 由编辑器自动生成，不能在 GUI 中修改（需要改 ID 时请直接编辑 JSON）。
4. 点击 **「保存」**：客户端先检查、服务端再完整复查；通过后以 UTF-8 写入
   `config/irontalents/talents.json`，同时把旧文件备份为 `talents.json.bak`，并立刻把新数据同步给在线玩家，重新应用已有天赋效果。
5. 点 **「放弃」** 退出编辑并丢弃本次未保存的修改。有未保存修改时按 ESC 或点右上角关闭会被拦住，防止误丢稿。

编辑器注意事项：

- 文本输入：点击输入框开始编辑；`Enter` 提交并退出该输入框，`ESC` 取消本输入框，`Tab` 提交；`Ctrl+A/C/X/V` 支持；中文名可以直接用剪贴板粘贴。点击别处会提交（无效数字会提示并还原该字段）。效果 JSON 窗口例外：`Enter` 换行、`Ctrl+Enter` 应用、`ESC` 关闭窗口。
- 每次「保存」都会覆盖 `talents.json` 并把之前版本留一份 `.bak`；不保留多代历史。不建议同时手改文件又开着编辑模式保存。
- 删除天赋页目前只能在 JSON / 文件层操作（并自行运行 `/irontalents reload` 或重启）。
- 编辑权限被拒绝时按钮不会出现，服务端也会拒绝保存包。

### 方式 B：直接写 `config/irontalents/talents.json`

适合批量制作、复制粘贴、脚本生成。保存后用 `/irontalents reload` 热加载；如果无效，`/irontalents validate` 和日志会给出行号/节点级别的错误说明。

完整示例在 [`examples/talents.example.json`](examples/talents.example.json)。它**只是格式演示，不会随模组自动安装**。把它复制为
`<游戏目录>/config/irontalents/talents.json` 后执行 `/irontalents reload`，再执行 `/irontalents points add <你> 6`，按 K 即可看到一棵 4 节点的示例树并把它全部点亮。

#### 数据模型

```jsonc
{
  "schema": 1,
  "trees": [
    {
      "id": "example",                  // 小写字母/数字/_.-；全局唯一
      "name": "示例天赋页",
      "icon": "minecraft:enchanted_book", // 任意已注册物品 ID
      "description": "显示在右侧总览里的一段简介",
      "talents": [
        {
          "id": "root",                 // 在本天赋页内唯一
          "name": "示例：根节点",
          "description": ["作者描述第一行", "作者描述第二行"], // 也可以是单个字符串
          "effect_description": "可选：手写的效果描述；留空时按 effects 自动生成", // 可省略
          "icon": "irons_spellbooks:arcane_essence",
          "x": 0, "y": 0,             // 网格坐标；1 = 一格，越大越靠右/下，可以是负数
          "cost": 1,                  // 每一级的价格（天赋点），≥ 0
          "max_rank": 1,              // 最大等级 1..512
          "requires": [               // 全部满足才能学习/升级；空数组 = 起始节点
            "other_node",              // 字符串 = 要求该前置至少 1 级
            { "id": "another", "rank": 2 } // 或明确要求等级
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

说明：

- `id` 只能包含小写字母、数字、`_`、`.`、`-`。引用格式是 `天赋页ID:天赋ID`（例如 `example:root`）。
- 缺省的 `x`/`y` 为 0，`cost` 为 1，`max_rank` 为 1，`icon` 为 `minecraft:enchanted_book`。
- `description` 是**作者描述**（风味文字），支持字符串或字符串数组；数组每个元素是一行，客户端还会自动折行。
- `effect_description` 是可选的**效果描述**覆盖文本；留空或省略时，详情页会按 `effects` 自动生成效果描述。必填、自动生成或手写都不影响实际效果。
- 读取时会忽略未识别字段；未知效果类型、缺失前置、重复 ID、前置循环、把某个节点填成自己的前置等都是**错误**，编辑器的「保存」会拒绝写入并说明原因。加载手写文件时如果有错误，数据仍会尽量被读取并在面板/日志中提示（保存前需修正）。
- 引用了不存在的物品 / 铁魔法属性 / 法术只是**警告**：物品显示占位图标，未知属性或法术的效果会被跳过，不导致崩溃。

### 内置效果类型

所有效果都写在节点的 `"effects"` 数组里。`per_rank` 均为可选，缺省 0。设已学等级为 `r`（未学时提示按 1 级显示）：

| type | 字段 | 行为 |
| --- | --- | --- |
| `attribute` | `attribute`（必填）、`amount`（必填数字）、`per_rank`（可选数字）、`operation`（可选，`add` / `multiply_base` / `multiply_total`，默认 `add`） | 给玩家对应属性添加临时属性修饰器。实际数值 = `amount + per_rank × (r−1)`。`add` 对应原版 ADDITION；`multiply_base` / `multiply_total` 对应原版 MULTIPLY_BASE / MULTIPLY_TOTAL（例如 `multiply_total` 的 `0.05` = +5% 总乘区）。移除 / 重置时撤销我们添加的修饰器，不会动其他模组给的修饰器。 |
| `spell` | `spell`（必填，例如 `irons_spellbooks:eldritch_blast`） | 解锁一个铁魔法中**需要学习**的法术（通过铁魔法自己的 `SyncedSpellData.learnSpell`，玩家会正常获得该法术的已学状态）。只记录**由天赋系统实际授予**的法术；玩家原本已学会的法术不会因为重置天赋而被忘记。重置或不再拥有该天赋时，只收回由我们授予的那些法术。**注意（3.16.5 实测）：** Iron's Spells 中只有 **邪术（Eldritch）学派**的学派标记启用了“需要学习”；火球术等其它学派的法术按铁魔法自身规则是默认已会的，`spell` 效果对它们不会产生可见解锁，校验器会给出警告。可用 ID 例：`irons_spellbooks:eldritch_blast`（邪术冲击波）、`irons_spellbooks:abyssal_shroud`（深渊庇佑）、`irons_spellbooks:sonic_boom`、`irons_spellbooks:planar_sight`、`irons_spellbooks:telekinesis`、`irons_spellbooks:sculk_tentacles`、`irons_spellbooks:pocket_dimension`。 |
| `tag` | `tag`（必填，不能含空格） | 给玩家添加计分板 tag（`/tag` 同名系统），移除时收回。适合配合 KubeJS / 数据包 / 其他 mod 的 tag 条件。建议用带命名空间的唯一 tag，例如 `irontalents:example/ember`，避免误删别人的同名 tag。 |
| `command` | `command`（必填）、`revoke_command`（可选） | 每次获得这个天赋的一级时，以**玩家自己的命令源 + 权限等级 4**、屏蔽输出地执行一次 `command`；重置（或不再拥有该天赋时）对 `revoke_command` 执行一次。占位符：`%player%` 玩家名、`%uuid%` UUID 字符串、`%rank%` 刚学到的等级。每条命令前可带 `/`。 |

关于 `command` 的边界：命令**不会**在登录 / 重生 / 普通 reload 时重新执行（避免刷奖励）；`revoke_command` 只在玩家被重置、其天赋被移除时执行。如果作者直接改 JSON 删掉一个带 `revoke_command` 的天赋，在线玩家已有的该天赋等级会留在存档里变成无效果数据，建议先让玩家 `/irontalents reset` 再删内容（或接受这一限制）。

### 铁魔法常用属性 ID（`attribute` 效果的 `attribute` 字段）

| 属性 ID | 含义 |
| --- | --- |
| `irons_spellbooks:max_mana` | 最大法力 |
| `irons_spellbooks:mana_regen` | 法力回复 |
| `irons_spellbooks:spell_power` | 全系法术强度 |
| `irons_spellbooks:spell_resist` | 法术抗性 |
| `irons_spellbooks:cooldown_reduction` | 冷却缩减 |
| `irons_spellbooks:cast_time_reduction` | 施法时间缩减 |
| `irons_spellbooks:summon_damage` | 召唤物伤害 |
| `irons_spellbooks:casting_movespeed` | 施法时移动速度 |
| `irons_spellbooks:fire_spell_power` 等九系 | 各系法术强度（`fire_`、`ice_`、`lightning_`、`holy_`、`ender_`、`blood_`、`evocation_`、`nature_`、`eldritch_` 前缀 + `_spell_power`） |
| `irons_spellbooks:fire_magic_resist` 等九系 | 各系法术抗性（前缀 + `_magic_resist`） |

也可以使用任何原版或其他模组注册的属性 ID（例如 `minecraft:generic.max_health`、`minecraft:generic.movement_speed`）。具体数值语义以属性注册方的定义为准：本模组只是按上面公式添加原版属性修饰器。重复效果会分别叠加。

### 点数发放集成示例

任何能执行服务端指令的地方都可以（另见 [`examples/point_rewards.mcfunction`](examples/point_rewards.mcfunction)）：

```mcfunction
# 数据包函数 / 命令方块 / FTB Quests 的命令奖励等
execute as @s run irontalents points add @s 1
```

KubeJS（1.20.1）玩家首次登录示例 —— 以服务端身份执行，避免玩家没有 OP 的问题：

```js
// kubejs/server_scripts/irontalents_rewards.js
PlayerEvents.loggedIn(event => {
  event.server.runCommandSilent(`irontalents points add ${event.player.username} 1`)
})
```

（这段 KubeJS 只是集成思路；不同版本的 KubeJS API 可能有差异，请按你的整合包环境调整。你也可以用 `starting_points` 配置或任意任务系统发点。） 

---

## 3. 数据、同步与兼容性

- **服务端权威**：`talents.json` 由服务端读取并校验；客户端只负责显示与编辑请求。修改客户端文件不会获得天赋点或绕过前置。
- **同步**：玩家登录时、打开面板请求时、学习 / 重置后、保存后、`/irontalents reload` 后会发送完整数据快照（天赋定义 + 该玩家等级 / 点数 / 权限）。多人服务器可用。
- **本地化**：`assets/irontalents/lang/en_us.json` 与 `zh_cn.json` 覆盖全部内置界面与提示；每个客户端按自己的游戏语言解析服务端发来的消息，作者内容不会被机翻。
- **数据位置**：
  - 天赋内容：`<游戏目录>/config/irontalents/talents.json`（首次进入编辑并保存时创建；默认不存在 = 空数据）
  - 设置：`<游戏目录>/config/irontalents-common.toml`
  - 玩家进度：`<存档>/data/irontalents_players.dat`（Overworld 的 SavedData）
  - 自动备份：`<游戏目录>/config/irontalents/talents.json.bak`
- **图标**：任意已注册物品 ID（原版 / 铁魔法 / 其他模组均可）；物品需要在客户端存在，找不到时显示占位圆点，不会崩溃。
- **渲染**：整个 UI 在 960×540 的虚拟画布中布局，自动按窗口缩放居中；适配常见 GUI 缩放和窗口大小。
- **KubeJS**：没有硬依赖；通过 `tag` 效果、命令或 `spent` 等数据和 KubeJS 配合即可。
- **已知边界**：
  - 天赋效果只在玩家在线时应用；离线改数据后玩家上线会重新推导。
  - 删除 / 重命名节点 ID 后，旧存档中该 ID 的等级会变成无法显示的遗留数据（不参与效果）；需要清理可对玩家 `/irontalents reset`，或保持 ID 稳定。
  - 只有 `attribute`、`spell`、`tag`、`command` 这四种内置效果；没有硬编码的“每个法术减 X 冷却”专用效果，可用多个 `attribute` 加公式自行表达。
  - `command` 效果由作者数据驱动，等价于作者拥有管理员指令执行能力；请只让可信任的人编辑 `talents.json` 或在 OP 权限下进入编辑器。

---

## 4. 从源码构建

```powershell
# 需要 JDK 17+（本项目用 Gradle 8.8；实测用 JDK 21 运行 Gradle、toolchain 17 编译）
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'   # 任意 JDK 17+ 均可
# 先把 Iron's Spells 'n Spellbooks 3.16.5 的 jar 放到 libs/（仓库不附带第三方 jar）
# 文件名：libs/irons_spellbooks-1.20.1-3.16.5.jar
.\gradlew.bat build
# 产物：build/libs/irontalents-1.0.0.jar
```

- 源码：`src/main/java/com/irontalents/...`
- 关键类：
  - `data/TalentJson.java`、`data/TalentValidator.java`：JSON 模型 / 校验；
  - `player/TalentService.java`、`player/TalentEffects.java`：学习 / 重置 / 命令 / 属性与法术效果；
  - `client/TalentScreen.java`：玩家面板与作者编辑器的完整 UI；
  - `network/ModNetwork.java`：Forge SimpleChannel 数据包。
- 第三方依赖：编译期仅引用 `libs/irons_spellbooks-1.20.1-3.16.5.jar`（不打包进 jar；运行时不带它时 Iron's Spells 本身就是必需依赖）。该 jar 受其自身许可约束，**不包含在本仓库中**，请从 Iron's Spells 'n Spellbooks 的官方发布渠道获取并放到 `libs/`（文件名需一致，或修改 `build.gradle` 的 `fileTree`）。

## 5. 许可

MIT。见 `LICENSE`。
