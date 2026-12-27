# 憧憬成为魔法大师

> 面向 **Minecraft 1.20.1 / Forge / Iron's Spells 'n Spellbooks** 的数据驱动天赋树**框架**。
>
> **本模组不内置任何具体天赋内容。** 默认没有任何天赋页、节点、点数来源或数值；所有内容都由整合包作者通过可视化编辑器或 JSON 创建。
>
> English documentation: [README.en.md](README.en.md)

- 版本：1.0.2
- 环境：Minecraft 1.20.1、Forge 47.4.29（要求 ≥ 47.4.0）、Iron's Spells 'n Spellbooks 3.16.5+
- 依赖：必须同时安装 `irons_spellbooks`（及其依赖）。客户端与服务端都要安装本模组。
- 语言：界面、按钮、提示、指令反馈和校验信息会跟随游戏语言自动切换（**简体中文 / English**）。作者写在 JSON 里的名称与描述按原文显示。
- 安装：把 `irontalents-1.0.2.jar` 放进 `mods/` 即可。首次启动会生成 `config/irontalents-common.toml`。
- 内部 modId 与 jar 文件名保持 `irontalents`（Forge 会自动从 jar 文件名推导模块名，纯中文文件名会导致启动失败）；Forge 模组列表、界面标题和语言里的显示名称已改为「憧憬成为魔法大师」。这样也兼容已有存档、配置目录与指令。

## v1.0.2 主要更新

- **每个天赋页拥有独立点数池**：顶栏显示「本页可用天赋点」；学习扣除和重置返还都按页独立结算；旧单池存档首次读取时迁移到第一个天赋页。
- **「点数获取」规则**：作者编辑模式顶栏新增按钮，可用卡片或 JSON 配置成就、放置方块、破坏方块、使用物品、施放法术、击杀实体、获得经验 7 类触发器；每累计 `count` 次（经验则为经验值）奖励本页 `points` 点。
- **「触发前置」**：节点编辑器新增按钮；节点的 `requires` 与 `trigger_requires` 需同时满足。玩家详情会显示触发前置及是否已满足；触发进度持久保存，重置天赋不会清空。
- **新 JSON 字段**：天赋页新增 `point_rules`，节点新增 `trigger_requires`，并继续支持完整原始 JSON 编辑。
- **界面更新**：背景改为纯黑；顶栏整理为「天赋页 / 居中缩放 / 作者编辑 / 已获得天赋 / 点数获取（仅编辑模式）/ 重置天赋 / 本页可用天赋点」；「已获得天赋」是只读的独立浮窗，节点详情仍点击节点查看。
- **按页点数命令**：`/irontalents points ...` 增加可选 `[天赋页ID]`；有多个天赋页且省略时，命令会列出可用 ID。

![示例天赋树](docs/panel-example.webp)
*全屏画布 + 上下悬浮窗：顶部「天赋页」浮条与底部节点详情浮窗默认收起，画布不被挤占；「已获得天赋」是独立浮窗，点击节点才从底部展开「天赋详情」。示例数据仅用于演示，不会随模组安装。*

![天赋图形选择器](docs/editor-example.webp)
*作者编辑器：选择天赋图形（圆形 / 菱形 / 六边形 / 星形 / 盾形），选中后立即应用到当前节点。*

![节点编辑界面](docs/editor-node-example.webp)
*底部全宽编辑浮窗采用三栏布局（基础信息 / 描述与前置 / 效果卡片）；顶部提供天赋页、缩放、详情开关，底部浮窗标题栏提供保存/放弃；右键空白处新建节点，右键节点连接前置。*

---

## 1. 玩家：看得到、点得动的天赋面板

| 入口 | 说明 |
| --- | --- |
| 按 **K** | 打开 / 关闭天赋面板（可在「控制 → 按键绑定」中改键） |
| `/irontalents open` | 打开面板；有命令权限的情况下也可用于其他玩家 |
| 顶栏右侧「重置天赋」 | 点击两次确认，清空全部已学天赋并按页**精确返还**已投入的天赋点 |

面板功能：

- 顶栏依次提供「天赋页」「居中 / - / +」「作者编辑」（有权限时）「已获得天赋」「点数获取」（仅作者编辑模式）「重置天赋」（有已学天赋或投入点数时）「本页可用天赋点」和关闭；天赋画布占满整个窗口（纯黑背景，可拖拽平移、滚轮缩放）。点击「天赋页」会在顶部展开一条悬浮页面栏；选中节点后，底部会弹出全宽的「天赋详情」浮窗，不占用画布宽度。
- 「已获得天赋」打开**独立的只读浮窗**：按天赋页分组列出已学节点及 `当前等级/最大等级`，可用 ×、Esc 或点击窗外关闭。点击画布节点仍然只打开底部的「天赋详情」，两者不是同一个入口。
- 点击节点查看：名称、图标、描述、**效果**（按当前等级计算数值）、**前置条件**（普通前置与触发前置）是否满足、消耗，以及「学习 / 提升等级」按钮。
- 节点状态一眼可辨：
  - **金色**：已学习（显示等级徽章 `1/3`，满级后按钮变为「已满级」）；
  - **青色 + 右上角 + 徽章**：可以学习；
  - **紫色**：前置已满足但点数不足；
  - **灰色**：前置未满足。
- 学习由服务端校验：节点存在、未满级、所有普通前置达到要求等级、所有触发前置已满足、**本页点数**足够。点数不足 / 前置不足时按钮会直接说明原因。
- 多级天赋：`cost` 是**每一级**的花费；升到下一级需要再次满足前置并支付 `cost`。
- 所有效果由服务端根据「已学等级」推导，登录、重生、换维度、`/irontalents reload` 后会自动重新应用；不会因为客户端改包而刷天赋。

### 获得天赋点

**每个天赋页有独立的点数池。** 作者可以在编辑模式顶栏的「点数获取」里配置自动获取规则（见下文），也可以用指令发放：

```mcfunction
# 给某位在线玩家在指定天赋页 +1 点（需要 OP 2 / 命令方块 / 数据包函数等权限）
irontalents points add <玩家名> 1 <天赋页ID>

# 直接设为 5 点
irontalents points set <玩家名> 5 <天赋页ID>

# 查看自己 / 某人的点数（按页列出）
irontalents points
irontalents points get <玩家名>
irontalents points get <玩家名> <天赋页ID>
```

- 只有一个天赋页时，省略 `[天赋页ID]` 会自动使用该页；有多个天赋页时必须指定，省略时命令会列出可用的页 ID。
- `config/irontalents-common.toml` 里的 `starting_points`（默认 `0`）决定**第一次创建该玩家天赋数据时每个已存在天赋页**的初始可用点数。只对新玩家数据生效，之后修改不会补发。
- 旧版本的单池玩家数据（全局 `points` / `spent`）首次加载时会迁移到第一个天赋页。

> 玩家主动学习扣除的点数会按页记录为已投入点数；重置时按页原样返还。管理员用 `/irontalents learn` 免费授予的等级不会增加已投入点数。
> 玩家进度按世界存档保存在 `<世界文件夹>/data/irontalents_players.dat`（Overworld 数据）。

### 玩家指令速查

| 指令 | 权限 | 用途 |
| --- | --- | --- |
| `/irontalents open` | 玩家自己 | 打开面板 |
| `/irontalents points [get]` | 玩家自己 | 按天赋页查看自己的可用点数 / 已投入 / 等级数 |
| `/irontalents reset` | 玩家自己 | 重置自己的全部天赋并返还点数 |
| `/irontalents points get <玩家> [页ID]` | OP 2 | 查看他人全部或某一页点数 |
| `/irontalents points add <玩家> <数量> [页ID]` | OP 2 | 给某一页增加点数；单页时可省略页 ID |
| `/irontalents points set <玩家> <数量> [页ID]` | OP 2 | 设置某一页的可用点数；单页时可省略页 ID |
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
2. 面板采用 **全屏画布 + 上下悬浮窗**：画布占满窗口，不再被侧栏挤占。顶部 **「天赋页」** 按钮展开横向悬浮页栏；底部全宽编辑浮窗可用顶栏的 **「作者编辑」** 或浮窗右上角的「×」收起 / 展开。有权限的玩家在非编辑模式点顶栏 **「作者编辑」** 进入作者模式；空数据时也可点空状态里的 **「进入作者编辑模式」**。空数据时会自动创建一个「新天赋页」并打开底部编辑浮窗。
3. 底部编辑浮窗（三栏横向布局：左栏基础信息、中栏描述与前置、右栏效果；效果列较长时在效果列内滚动鼠标滚轮）：
   - **页设置**：名称、图标（可输入物品 ID，也可点「选择」从物品栏选择或按名称/ID 搜索整合包全部物品）、简介。
   - **画布**：**在空白处右键** 即可在最近的空闲粗网格位置创建一个天赋节点；左键点击选中、拖动摆位（同样吸附到粗网格，且不会叠到已有节点上）；画布上的网格点会标出吸附位置。X/Y 可在底部编辑浮窗手动填整格坐标。
   - **节点设置**：左栏 **名称、图标、图形、消耗、最大等级、X/Y、删除此天赋**；中栏 **效果描述、作者描述、前置、触发前置**；右栏 **效果卡片、添加效果、效果 JSON**。
     - **图形**：点开「图形」按钮，可视预览并选择 **圆形 / 菱形 / 六边形 / 星形 / 盾形**；应用后立刻生效，可随时更换。节点外框改为更细腻的抗锯齿绘制，内部物品图标也按图形适配大小，不再像旧版那样放大得过度像素化。图形是节点数据的一部分（JSON 字段 `shape`），玩家端会看到同样的外形。
   - **描述**：`效果描述` 可以留空（留空时自动按效果生成），也可以手写覆盖；`作者描述` 最多三行风味文字。玩家详情页会分开展示「效果描述」和「作者描述」。
   - **点数获取**：点顶栏 **「点数获取」** 打开当前天赋页的规则窗口；点 **「+ 添加规则」** 选择 7 类触发器并填写目标、次数 / 经验值、奖励点数，也可用 **「规则 JSON」** 直接编辑 `point_rules`。规则卡片右上角可删除规则；规则 ID 由编辑器自动生成（需要自定义 ID 时编辑 JSON）。
   - **触发前置**：中栏「前置」旁的 **「触发前置」** 按钮打开当前节点的 `trigger_requires` 窗口；添加后可用卡片填写目标、次数 / 经验值，或用 **「触发 JSON」** 直接编辑数组。触发前置与普通前置会同时显示在编辑稿里。
   - **效果**：改用可视化卡片列表，可同时添加多条。点 **「+ 添加效果」**，在弹出的选项里选 **属性 / 法术 / 标签 / 指令**。
     - **属性**：点卡片上的选择器，搜索整合包中已注册的全部属性（铁魔法命名空间与法力、法术、吟唱、冷却等相关的属性/附属优先显示）。填 **数值**、**每级**，再用 **加算 / 基础% / 总值%** 选择运算方式。多张属性卡可叠加；每张卡都能单独删除。
     - **法术**：选择器列出当前启用的全部法术，可按名称或 ID 搜索（含附属）。属性默认最大法力 +10，法术默认邪术冲击波，标签默认 `irontalents:example`，指令默认 `say ...`。
     - **标签** / **指令**：直接填字段；指令卡还提供可选的撤销指令。
   - **效果 JSON（高级）**：效果区右上角的独立窗口，直接编辑当前节点的完整 `effects` 数组。窗口内会先格式化；Enter 换行、Ctrl+Enter 或「应用」提交，ESC 取消。普通作者用可视化卡片即可，不需要写 JSON。
   - **连接前置**：底部不再有连线按钮。**在画布上右键一个已有节点 → 选择「连接前置」**，再左键依次点击它的前置节点（再点一次前置可取消）；可以连续给同一个子天赋添加多个前置；再次点击源节点、在画布任意位置右键或按 Esc 结束。连错或造成循环时，保存前的校验会给出明确报错。
   - **删除此天赋**：第一次点会变成「再次点击确认删除」，确认后从当前编辑稿移除该节点，并自动清理其他节点上对它的前置引用。
   - **+ 新建天赋页**：在作者编辑模式展开顶部「天赋页」浮条，点右端「+ 新建天赋页」即可重新建页。页 ID 和节点 ID 由编辑器自动生成，不能在 GUI 中修改（需要改 ID 时请直接编辑 JSON）。
4. 点击底部编辑浮窗左上角的 **「保存」**：客户端先检查、服务端再完整复查；通过后以 UTF-8 写入
   `config/irontalents/talents.json`，同时把旧文件备份为 `talents.json.bak`，并立刻把新数据同步给在线玩家，重新应用已有天赋效果。
5. 点 **「放弃」** 退出编辑并丢弃本次未保存的修改。有未保存修改时按 ESC 或点右上角关闭会被拦住，防止误丢稿。

编辑器注意事项：

- 文本输入：点击输入框开始编辑；`Enter` 提交并退出该输入框，`ESC` 取消本输入框，`Tab` 提交；`Ctrl+A/C/X/V` 支持；中文名可以直接用剪贴板粘贴。点击别处会提交（无效数字会提示并还原该字段）。效果 JSON 窗口例外：`Enter` 换行、`Ctrl+Enter` 应用、`ESC` 关闭窗口。
- 右键操作：**空白处右键 = 在最近的空闲网格位置新建天赋**；**已有节点上右键 = 节点菜单（连接前置）**。连线模式中右键会先结束连线。画布底部不再有「+ 新天赋」和「连接前置」两个按钮；「保存」「放弃」位于底部编辑浮窗标题栏，缩放/居中等按钮位于顶部标题栏。
- 每次「保存」都会覆盖 `talents.json` 并把之前版本留一份 `.bak`；不保留多代历史。不建议同时手改文件又开着编辑模式保存。
- 删除天赋页目前只能在 JSON / 文件层操作（并自行运行 `/irontalents reload` 或重启）。
- 编辑权限被拒绝时按钮不会出现，服务端也会拒绝保存包。

### 方式 B：直接写 `config/irontalents/talents.json`

适合批量制作、复制粘贴、脚本生成。保存后用 `/irontalents reload` 热加载；如果无效，`/irontalents validate` 和日志会给出行号/节点级别的错误说明。

完整示例在 [`examples/talents.example.json`](examples/talents.example.json)。它**只是格式演示，不会随模组自动安装**。把它复制为
`<游戏目录>/config/irontalents/talents.json` 后执行 `/irontalents reload`；只有这一个天赋页时，执行 `/irontalents points add <你> 6` 即可（多页时在末尾补 `example`）。按 K 可看到示例页：4 个常规节点 + 1 个累计破坏 3 个泥土后解锁的触发前置演示节点；示例页还会每破坏 8 个任意方块自动奖励 1 点本页点数。

#### 数据模型

```jsonc
{
  "schema": 1,
  "trees": [
    {
      "id": "example",                  // 小写字母/数字/_.-；全局唯一
      "name": "示例天赋页",
      "icon": "minecraft:enchanted_book", // 任意已注册物品 ID
      "description": "显示在底部总览里的一段简介",
      "point_rules": [              // 可选：本页的点数获取规则
        { "id": "rule_break", "type": "block_break", "target": "minecraft:stone", "count": 10, "points": 1 }
      ],
      "talents": [
        {
          "id": "root",                 // 在本天赋页内唯一
          "name": "示例：根节点",
          "description": ["作者描述第一行", "作者描述第二行"], // 也可以是单个字符串
          "effect_description": "可选：手写的效果描述；留空时按 effects 自动生成", // 可省略
          "icon": "irons_spellbooks:arcane_essence",
          "shape": "hexagon",         // 可选：circle / diamond / hexagon / star / shield，缺省 circle
          "x": 0, "y": 0,             // 粗网格坐标；1 = 一格，越大越靠右/下
          "cost": 1,                  // 每一级的价格（天赋点），≥ 0
          "max_rank": 1,              // 最大等级 1..512
          "requires": [               // 全部满足才能学习/升级；空数组 = 起始节点
            "other_node",              // 字符串 = 要求该前置至少 1 级
            { "id": "another", "rank": 2 } // 或明确要求等级
          ],
          "trigger_requires": [       // 可选：额外的触发前置；与 requires 同时满足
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

说明：

- `id` 只能包含小写字母、数字、`_`、`.`、`-`。引用格式是 `天赋页ID:天赋ID`（例如 `example:root`）。
- 缺省的 `x`/`y` 为 0，`cost` 为 1，`max_rank` 为 1，`icon` 为 `minecraft:enchanted_book`，`shape` 为 `circle`。
- `shape` 可选 `circle`（圆形）、`diamond`（菱形）、`hexagon`（六边形）、`star`（星形）、`shield`（盾形）。未知取值是校验错误；在游戏内用编辑器的图形选择器即可，不必手写。
- `x`/`y` 以整格为单位（原始 JSON 中如写成小数，加载时会四舍五入到最近整格）；右键新建和拖动都会吸附到粗网格，保存时写为整数坐标。
- `description` 是**作者描述**（风味文字），支持字符串或字符串数组；数组每个元素是一行，客户端还会自动折行。
- `effect_description` 是可选的**效果描述**覆盖文本；留空或省略时，详情页会按 `effects` 自动生成效果描述。必填、自动生成或手写都不影响实际效果。
- `point_rules` 是可选的**天赋页点数获取规则**数组，`trigger_requires` 是可选的**节点触发前置**数组；两者使用同一套触发器字段，未配置时不影响旧数据。下一节给出完整语义。
- 读取时会忽略未识别字段；未知效果类型、缺失前置、重复 ID、前置循环、把某个节点填成自己的前置等都是**错误**，编辑器的「保存」会拒绝写入并说明原因。加载手写文件时如果有错误，数据仍会尽量被读取并在面板/日志中提示（保存前需修正）。
- 引用了不存在的物品 / 铁魔法属性 / 法术只是**警告**：物品显示占位图标，未知属性或法术的效果会被跳过，不导致崩溃。

#### 点数获取与触发前置（触发器）

`point_rules` 挂在天赋页上，`trigger_requires` 挂在节点上；两者共用以下字段：

| 字段 | 说明 |
| --- | --- |
| `id` | 仅 `point_rules` 使用，同一天赋页内唯一；省略时加载器会生成 `rule_1`、`rule_2`…（建议手写时自行命名） |
| `type` | `advancement` / `block_place` / `block_break` / `item_use` / `spell_cast` / `entity_kill` / `xp_gain` |
| `target` | 方块 / 物品 / 法术 / 实体的资源 ID（例如 `minecraft:stone`、`irons_spellbooks:fireball`）；成就用进度 ID（例如 `minecraft:story/root`）。留空或 `*` 表示任意；`xp_gain` 不需要目标 |
| `count` | `xp_gain` 为需要获得的经验值；其他为触发次数。默认 1；`advancement` 固定为 1（每个成就触发一次） |
| `points` | 仅 `point_rules` 使用：每完成一个 `count` 奖励多少点，默认 1；`trigger_requires` 忽略它 |

规则语义：

- `point_rules`：每当匹配事件累计到 `count`（经验按获得的经验值累计）时，奖励该天赋页 `points` 点；余数继续累计。剩余进度与触发前置进度都保存在玩家数据中；重置天赋只清空已学等级并按页返还点数，不清空这些累计进度。
- `trigger_requires`：节点需要**所有** `trigger_requires` 都达到要求，并且普通 `requires` 也同时满足，才能学习或升级。
- `advancement` 直接检查玩家是否已完成对应成就（`target` 留空 / `*` = 任意成就，至少完成一个即可）；其他类型随玩家事件累计。触发前置进度按 `(type, target)` 记在玩家数据中，多个节点或页可以共享同一累计进度。
- `point_rules` 的进度按「天赋页 + 规则 ID」独立记录，因此不同页可以使用完全不同的点数来源；统一放置、破坏、使用、施法、击杀、经验事件可由多页规则同时匹配并各自发点。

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
# 多天赋页时必须带页 ID；只有一页时可省略末尾的页 ID
execute as @s run irontalents points add @s 1 example
```

KubeJS（1.20.1）玩家首次登录示例 —— 以服务端身份执行，避免玩家没有 OP 的问题：

```js
// kubejs/server_scripts/irontalents_rewards.js
const examplePageId = 'example'
PlayerEvents.loggedIn(event => {
  event.server.runCommandSilent(`irontalents points add ${event.player.username} 1 ${examplePageId}`)
})
```

（这段 KubeJS 只是集成思路；不同版本的 KubeJS API 可能有差异，请按你的整合包环境调整。你也可以用 `starting_points` 配置或任意任务系统发点。） 

---

## 3. 数据、同步与兼容性

- **服务端权威**：`talents.json` 由服务端读取并校验；客户端只负责显示与编辑请求。修改客户端文件不会获得天赋点或绕过前置。
- **同步**：玩家登录时、打开面板请求时、学习 / 重置后、保存后、`/irontalents reload` 后，以及点数规则奖励 / 触发前置解锁时会发送数据快照（天赋定义 + 该玩家等级 / 各页点数与已投入 / 触发前置已满足的节点 / 权限）。多人服务器可用。
- **本地化**：`assets/irontalents/lang/en_us.json` 与 `zh_cn.json` 覆盖全部内置界面与提示；每个客户端按自己的游戏语言解析服务端发来的消息，作者内容不会被机翻。
- **数据位置**：
  - 天赋内容：`<游戏目录>/config/irontalents/talents.json`（首次进入编辑并保存时创建；默认不存在 = 空数据）
  - 设置：`<游戏目录>/config/irontalents-common.toml`
  - 玩家进度：`<存档>/data/irontalents_players.dat`（Overworld 的 SavedData；包含等级、各页点数、点数规则进度与触发前置进度）
  - 自动备份：`<游戏目录>/config/irontalents/talents.json.bak`
- **图标与图形**：`icon` 是节点内部显示的物品图标，任意已注册物品 ID（原版 / 铁魔法 / 其他模组均可）；物品需要在客户端存在，找不到时显示占位圆点，不会崩溃。`shape` 是节点外框形状，共五种，由作者在编辑器里可视化选择。
- **渲染**：整个 UI 在 960×540 的虚拟画布中布局，自动按窗口缩放居中。背景为不透明纯黑；节点之间的前置连线为**直线**；节点外框和连线使用缓存的多边形/采样绘制，拖动时自动降低采样密度以保证流畅；节点内的物品图标按形状适配大小，减少过度像素化的观感。
- **KubeJS**：没有硬依赖；通过 `tag` 效果、命令、各页点数或玩家进度数据与 KubeJS 配合即可。
- **已知边界**：
  - 天赋效果只在玩家在线时应用；离线改数据后玩家上线会重新推导。
  - 删除 / 重命名节点 ID 后，旧存档中该 ID 的等级会变成无法显示的遗留数据（不参与效果）；需要清理可对玩家 `/irontalents reset`，或保持 ID 稳定。
  - 非成就触发不会回溯统计：新增一个此前从未累计过的 `(type, target)` 条件时，只从之后发生的事件开始计数；`advancement` 直接检查玩家当前完成状态。重置天赋不会清空点数规则和触发前置的累计进度。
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
# 产物：build/libs/irontalents-1.0.2.jar
```

- 源码：`src/main/java/com/irontalents/...`
- 关键类：
  - `data/TalentJson.java`、`data/TalentValidator.java`、`data/TalentTrigger.java`：JSON 模型 / 触发器 / 校验；
  - `player/TalentService.java`、`player/TalentEffects.java`、`player/TalentTriggers.java`、`player/TriggerEvents.java`、`player/PlayerTalentData.java`：按页点数、学习 / 重置、事件触发和效果；
  - `client/TalentScreen.java`：玩家面板与作者编辑器的完整 UI；
  - `network/ModNetwork.java`：Forge SimpleChannel 数据包。
- 第三方依赖：编译期仅引用 `libs/irons_spellbooks-1.20.1-3.16.5.jar`（不打包进 jar；运行时不带它时 Iron's Spells 本身就是必需依赖）。该 jar 受其自身许可约束，**不包含在本仓库中**，请从 Iron's Spells 'n Spellbooks 的官方发布渠道获取并放到 `libs/`（文件名需一致，或修改 `build.gradle` 的 `fileTree`）。

## 5. 许可

MIT。见 `LICENSE`。
