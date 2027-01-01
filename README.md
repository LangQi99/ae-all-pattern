# AE All Pattern | AE 全样板

[![Minecraft 1.20.1](https://img.shields.io/badge/Minecraft-1.20.1-62b47a?style=flat-square)](https://www.minecraft.net/)
[![Forge](https://img.shields.io/badge/Forge-47.1.25%2B-e96d4f?style=flat-square)](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html)
[![AE2](https://img.shields.io/badge/Applied%20Energistics%202-15.4.10-7b62a3?style=flat-square)](https://github.com/AppliedEnergistics/Applied-Energistics-2)
[![Release](https://img.shields.io/github/v/release/LangQi99/ae-all-pattern?style=flat-square)](https://github.com/LangQi99/ae-all-pattern/releases/latest)
[![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](LICENSE)

**Put an entire machine's recipe catalog into one AE pattern, then let AE choose the right recipe for each order.**

**把一台机器的整套配方装进一张 AE 样板，再让 AE 为每次订单选择合适的路线。**

**Two versions in every release:** this branch is for Minecraft 1.20.1 with Forge, the branch [`main`](https://github.com/LangQi99/ae-all-pattern/tree/main) for Minecraft 1.21.1 with NeoForge. Each [release](https://github.com/LangQi99/ae-all-pattern/releases) contains one file for each of them.

**每次发布都包含两个版本：** 本分支对应 Minecraft 1.20.1（Forge），[`main`](https://github.com/LangQi99/ae-all-pattern/tree/main) 分支对应 Minecraft 1.21.1（NeoForge）。每个[发布页面](https://github.com/LangQi99/ae-all-pattern/releases)都为两者各提供一个文件。

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/ae-all-pattern-ae) · [Releases](https://github.com/LangQi99/ae-all-pattern/releases) · [Changelog](CHANGELOG.md) · [Issues](https://github.com/LangQi99/ae-all-pattern/issues) · [中文说明](#中文说明)

## English

AE All Pattern removes the repetitive work of encoding and maintaining hundreds—or thousands—of AE2 patterns. It provides three complementary tools:

- **All Pattern Generator + Aggregate Pattern:** capture the recipes associated with a machine in JEI or EMI/TMRV and store them as one manageable pattern item.
- **All Pattern Linker + Binder:** bind machines directly to an AE network and publish their recipes as live virtual processing patterns.
- **Tianshu Pattern Router:** resolve recipe conflicts dynamically when one output has several possible crafting paths.

### Quick start: Aggregate Patterns

**In-game guide:** craft a book with a Certus Quartz Crystal to make the AE All Pattern Guide.
Right-click it for English/Chinese tutorials, or use GuideME's Open Guide key while hovering one of our items.
The guide explains the Generator, Aggregate Patterns, Linker/Binder, Tianshu Router and multiblock troubleshooting.

1. Hold an **All Pattern Generator** and sneak-right-click a machine.
2. The generated **Aggregate Pattern** contains every encodable recipe discovered for that machine. Very large catalogs are transferred and stored in bounded pages instead of one oversized packet or item tag. Existing catalogs are rescanned once per server startup by the first available JEI or EMI/TMRV client, and their server-library UUID is updated in place.
3. Insert it into an AE2 Pattern Provider or a supported provider add-on. AE sees the selected child recipes as normal crafting or processing patterns.
4. Hold the Aggregate Pattern and right-click to search its contents, enable or disable individual recipes, and change its encoding rules.

Crafting-table recipes remain crafting patterns and work with Molecular Assemblers. Machine recipes remain processing patterns. Ingredient tags and candidate inputs are preserved so recipes such as chests can use any valid plank instead of being locked to the first JEI example.

### Quick start: Live machine binding

1. Place an **All Pattern Linker** on the AE network.
2. Hold an **All Pattern Binder** and sneak-right-click the Linker to select it.
3. Keep sneak-right-clicking machines to bind them. A purple outline marks a successful connection.
4. The Linker publishes the machines' deterministic recipes as virtual processing patterns and safely buffers submitted inputs before transfer.

The Linker is a real AE node: it uses one channel and 2 AE/t. The Binder and Generator are reusable tools and are not consumed when used.

**Throughput.** Bind several machines with the same recipe (for example several Mekanism factories) to one Linker and they share every request: each craft goes to the least loaded machine that can take it. Mekanism factory inputs are spread over all process slots, and a crafting step is released as soon as its machine is done, so chains move on without fixed waits. Supported Mekanism machines include the combiner, the precision sawmill and the base, Mekanism Extras and More Machine factories.

Right-click the Linker for its settings: Blocking mode, Smart batching, Auto-return, **Max/tick** (1–64 crafts per recipe and machine) and **Interval** (dispatch every 1–40 ticks). There is no limit on how many machines a Linker feeds. If the server TPS stays below `patternLinker.throttleMinTps` (default 18) for `throttleWindowSeconds` (default 10), Linker work per tick is halved step by step and raised again once the TPS recovers; set the threshold to 0 to disable this.

### Aggregate Pattern controls

Each Aggregate Pattern keeps its own settings. The AE-style management screen searches outputs by default. Choose Inputs, Outputs, or All to control the search scope and publish only the recipes you want. Large catalogs use server-backed pages of 1,024 recipes by default; the search, **Reset manual** and **Search → Rule** always cover the whole catalog.

Your choices are stored on the physical item as recipe IDs. Clicking a tile pins that recipe on or off; unpinned recipes follow the pattern's rules, and recipes without a matching rule are published. After a catalog refresh, removed IDs are discarded and new recipes follow the rules. Patterns from older versions keep their selection: it is carried over into pins the first time the pattern is loaded. If you put 0.2.10 or an older version back, switched-off recipes usually stay off, but rules, options of single recipes and chosen ingredients do not work there; see [known limitations](docs/product/limitations.md) for the exceptions.

| Setting | Effect | Default |
| --- | --- | :---: |
| Skip chance-based main outputs | Does not encode a recipe whose main result is probabilistic | On |
| Skip chance-based byproducts | Keeps probabilistic secondary results out of the pattern outputs | On |
| Skip durability-consuming recipes | Excludes recipes that damage an input tool; returned containers and unchanged catalysts remain valid | On |
| Split identical items | Expands an amount of `n` into `n` independent input slots of one item each | Off |
| Ignore output NBT/components | Matches the base output item during AE planning | On |
| Ignore input NBT | Processing item inputs accept the same item regardless of NBT/components; the machine still has to accept it | Off |
| Remove processing catalysts | Removes inputs identified as reusable processing catalysts | Off |
| Item/fluid substitution | Uses AE2's native ingredient and contained-fluid substitution rules | On |
| Remove fluids or chemicals | Independently removes fluid/chemical inputs or outputs from processing patterns | Off |
| Swap first/last inputs | Reverses the first and last processing inputs for order-sensitive subnet setups | Off |

**Rules tab.** A rule combines a search query, a scope (Outputs, Inputs or All) and an action. *Exclude* keeps matching recipes out of the pattern; *Set options* gives matching recipes their own values for the switches above. Each pattern holds up to 32 rules, and every rule shows how many recipes it matches.

- Queries use the search syntax: `@mod`, `$tag` (with `*` as a wildcard, for example `$*/copper`), `=id`, `!` to negate. Several words must all match.
- **Search → Rule** on the **Patterns** tab turns the current search into a rule. Right-click a tile to choose ingredients and set options for that recipe alone.
- A manual pin beats an exclude rule. For options, the recipe's own value beats the last matching rule, which beats the pattern setting.
- **Reset manual** removes the pins, including those carried over from an older version.

**Choose an ingredient.** When a recipe accepts several items, for example any planks, right-click its tile and click the ingredient. The picker lists the allowed items; you choose one for this recipe or for the whole pattern. **Save** stores your choice in the pattern item. With item substitution on, AE takes the chosen item first and may use the others; with it off, the recipe uses only the chosen item, also in machines. **Automatic** removes the choice; a choice for the whole pattern or the server list then decides. Finish running jobs of a recipe before you change its ingredient.

**Preferred ingredients.** Without a choice, `aggregatePattern.ingredientPreference` in the server's common config decides which item leads, for all patterns. The default `["minecraft"]` prefers vanilla items, so any glass means plain glass. Entries are mod IDs or item IDs (`minecraft:birch_planks`); item IDs beat mod IDs, then the earlier entry wins. Without a match, or with an empty list, the pattern picks as before 0.2.11, usually the first ID in alphabetical order. Finish running crafting jobs before changing it.

Recipe set rules (all off by default, per pattern, also on the selection screen's settings page):

| Setting | Effect | Default |
| --- | --- | :---: |
| Reversible recipes | Off / Keep compressing / Drop both: handles exact inverse pairs such as 9 ingots to block and back, also when a recipe accepts several variants of the block. Keep compressing keeps the many-to-one direction; 1 to 1 pairs only go with Drop both, variant swaps never | Off |
| Merge duplicate recipes | Merges recipes with identical inputs/outputs but different IDs, keeping the smallest recipe ID | Off |
| Skip recipes with hidden items | Skips recipes whose output is hidden in JEI or whose whole input slot is hidden; only for patterns created from a JEI scan | Off |

Recipe set rules apply after your selection, the rules tab and the per-recipe switches, every time the pattern is expanded, so they survive recipe reloads. Longer cycles (3+ recipes) are only counted, not removed. A status line in the settings shows the removed counts; excluded tiles on the selection screen are dimmed with a tooltip naming the setting. Pattern Linker and packaged-machine bindings do not apply these rules yet.

### Dynamic routing

The **Tianshu Pattern Router is not a crafting CPU**. It adds an order-planning layer while the actual job still runs on the player's normal AE crafting CPU.

When a Router is online on the same ME network, the crafting confirmation screen exposes per-order preferences. Feasibility is always evaluated first, so an unavailable route cannot win merely because it scores well elsewhere. The remaining criteria can be dragged into any order and reversed or disabled:

- shorter or longer dependency path;
- more or less whole-chain material surplus;
- higher or lower output per operation;
- fewer waits / more immediately available machines.

The default Aggregate Pattern priority is `-1`, so a player's explicitly encoded patterns at priority `0` remain preferred. Router defaults are stored on the block, while a single order can temporarily override and recalculate them in the confirmation screen. Secondary outputs cannot trigger an expensive recipe by themselves unless **Independent byproduct orders** is explicitly enabled.

The default-on **Amplifying cycles** qualification recognizes direct gain loops such as `A + D -> 2 A`. It reserves a real `A` as the startup seed, plans against the net `+1 A` produced per operation, and repeats the recipe only until downstream demand is covered. It fails closed when the seed is absent or the loop has no positive gain, and can be disabled globally on the Router or temporarily for one order.

The routing engine is bundled inside this mod. Thunderbolt and AE2 Lightning Tech are not dependencies. If either is installed, its ordinary CPUs continue to use that installed mod's own behavior; AE All Pattern routing applies only while an online Tianshu Router is present.

**Short message for missing ingredients.** When an order cannot be crafted, AE2 lists everything that is missing. The list button to the left of the confirmation screen replaces this list with one sentence, such as *Not enough resources to craft 64× Iron Ingot*; a second click brings the list back. It works without a Router, is off by default, and every player sets it for themselves.

### Compatibility

| Component | Support |
| --- | --- |
| AE All Pattern | 0.2.12-beta.2 |
| Minecraft | 1.20.1 |
| Mod loader | Forge 47.1.25+ (build: 47.4.20) |
| Java | 17 |
| Applied Energistics 2 | 15.4.10 (required) |
| Recipe viewers | JEI 15.x, or EMI + TooManyRecipeViewers |
| Generic AE keys | Items and fluids; Mekanism chemicals through Applied Mekanistics |
| Machine ecosystems | Vanilla, Mekanism and tested factory add-ons, Create, Mystical Agriculture, Industrial Foregoing |
| Crafting ecosystems | Vanilla crafting/stonecutting/smithing, Extended Crafting, PackagedAuto/PackagedExCrafting |
| Pattern-provider add-ons | ExtendedAE, ExtendedAE Plus, AdvancedAE, MEGA Cells, Neo ECO AE Extension, AE2 Crystal Science, AE2 Lightning Tech, AE2LT Packaged Provider |
| Project Infinity 0.1 pack versions | AE2 15.4.11, ExtendedAE Plus 1.6.3, AdvancedAE 1.3.6, PackagedAuto 3.4.15.46, Applied Mekanistics 1.4.3, Mekanism 10.4.16, JEI 15.56.0.205 load together in the dedicated-server GameTest profile; ExtendedAE 1.4.21 was checked with the pack jar locally. In-game acceptance in the pack and Neo ECO AE Extension 20.4.2 are **pending** (see below) |

Neo ECO AE Extension 20.4.2 currently aborts the Forge 47.4.20 development launch with a Mixin `InvalidInjectionException` of its own (`submitJob` overload); whether it starts in the real pack is part of the [Project Infinity acceptance checklist](docs/testing/project-infinity-acceptance.md), which is still open. Until then, Neo ECO AE Extension 20.3.0 is the tested version.

Optional integrations are isolated: their absence does not prevent the game or a dedicated server from starting. The release JAR does not bundle AE2, JEI, EMI, Mekanism, or any other external mod.

For precise boundaries and tested versions, see the [support matrix](docs/product/support-matrix.md) and [known limitations](docs/product/limitations.md).

### Installation

1. Install Minecraft 1.20.1, Forge 47.1.25+, Java 17, and Applied Energistics 2 15.4.10.
2. Add JEI, or EMI together with TooManyRecipeViewers, if you want the universal Aggregate Pattern Generator workflow.
3. Put the AE All Pattern JAR in the `mods` folder on both client and server.
4. Add only the optional machine and AE add-ons used by your pack.

## 中文说明

AE 全样板用于减少 AE2 自动化中重复编码、整理和维护成百上千张样板的工作。它提供三套可以独立使用、也可以互相配合的功能：

- **全样板生成器 + 聚合样板：** 从 JEI 或 EMI/TMRV 读取一台机器对应的配方，并把它们收进一张可管理的样板。
- **全样板链接器 + 全样板绑定器：** 直接把机器绑定到 AE 网络，将机器配方实时发布为虚拟处理样板。
- **天枢样板路由器：** 当同一产物存在多种配方时，根据当前订单动态选择路线。

### 聚合样板：一张装下一整套配方

**游戏内指南：** 用一本书和一个赛特斯石英水晶合成 AE 全样板指南，手持右键打开。
也可在本模组物品上悬停，按 GuideME 的“打开指南”快捷键进入对应教程。
指南提供中英文内容，说明生成器、聚合样板、链接器/绑定器、天枢路由器以及多方块排查。

1. 手持**全样板生成器**，潜行右击一台机器。
2. 生成的**聚合样板**会包含这台机器可编码的全部配方。面对数百、数千条配方时，数据会分批传输并分页保存在服务端，不会全部塞进一次网络包或物品 NBT。每次服务端启动后，首个可用的 JEI 或 EMI/TMRV 客户端会扫描一次已有目录，并在不改变服务端 UUID 的前提下更新内容。
3. 把聚合样板直接放入 AE2 样板供应器或受支持的附属供应器；其中启用的子样板会像普通 AE 样板一样参与合成。
4. 手持聚合样板右击，可按输入或输出搜索完整配方库、单独启用或禁用配方，并调整编码规则。

工作台配方仍会生成合成样板，可交给分子装配室；机器配方仍是处理样板。矿物词典/物品标签与候选输入会被保留，例如箱子配方可以自动使用网络中实际充足的任意有效木板，而不是锁死 JEI 展示的第一种木板。

### 绑定机器：不生成实体样板

1. 在 AE 网络上放置**全样板链接器**。
2. 手持**全样板绑定器**，潜行右击链接器完成选择。
3. 继续潜行右击任意数量的机器；紫色框代表连接成功。
4. 链接器会把机器的确定性配方发布为虚拟处理样板，并在投料前完整、安全地接管输入。

链接器是真实 AE 节点，占用一个频道并消耗 2 AE/t。绑定器和生成器都是可重复使用的工具，使用时不会被消耗。

**吞吐量。** 把多台配方相同的机器（例如多台 Mekanism 工厂）绑定到同一连接器后，它们会分担每个请求：每批任务交给当前负载最低且能接收的机器。Mekanism 工厂的输入会分散到全部处理槽位，机器完成后立即释放该合成步骤，合成链无需固定等待。支持的 Mekanism 机器包括融合机、精密锯木机，以及基础、Mekanism Extras 和 More Machine 的工厂。

右键连接器可设置：阻挡模式、智能翻倍、产物自动回收、**每轮上限**（每台机器每个配方 1–64 批）与**间隔**（每 1–40 刻投料一次）。连接器可驱动的机器数量不设上限。若服务器 TPS 持续低于 `patternLinker.throttleMinTps`（默认 18）达 `throttleWindowSeconds`（默认 10 秒），连接器每刻工作量会逐级减半，TPS 恢复后再逐级提高；阈值设为 0 可关闭此功能。

### 聚合样板配置

每张聚合样板独立保存自己的设置。AE 风格的管理界面默认搜索产物，可切换“原料”“产物”或“全部”，并只发布玩家真正需要的配方。大型目录默认按每页 1024 个样板由服务端分页加载；搜索、**重置手动状态**和**搜索 → 规则**始终作用于完整目录。

勾选结果以配方 ID 的形式保存在实体物品中。点击卡片会把该配方固定为开启或关闭；未固定的配方遵循样板的规则，没有匹配规则的配方会被发布。目录刷新后，已删除的 ID 会被清理，新增配方遵循规则。旧版本的样板会保留原有勾选：首次加载时自动转换为固定状态。换回 0.2.10 或更早版本时，已关闭的配方通常保持关闭，但规则、单个配方的选项和所选原料在旧版本中不起作用；例外情况见[已知限制](docs/product/limitations.md)。

| 选项 | 作用 | 默认 |
| --- | --- | :---: |
| 不编码概率主产物 | 主产物为概率产出时跳过整条配方 | 开启 |
| 不编码概率副产物 | 概率副产物不再标记为样板产物 | 开启 |
| 不编码耐久消耗配方 | 输入工具每次执行都会损失耐久时跳过；返还容器和不消耗的催化剂不受影响 | 开启 |
| 分裂同种物品 | 数量为 `n` 的同类输入展开成 `n` 个数量为 1 的独立输入槽 | 关闭 |
| 忽略产物 NBT/组件 | AE 规划时只匹配产物的基础物品类型 | 开启 |
| 忽略输入 NBT | 处理样板的物品输入接受任意 NBT/组件的同种物品；机器本身仍须接受该物品 | 关闭 |
| 移除处理配方催化剂 | 从处理样板输入中移除识别为可重复使用的催化剂 | 关闭 |
| 物品/流体替换 | 使用 AE2 原生原料替换与容器流体替换 | 开启 |
| 删除流体或化学品 | 分别删除处理样板的流体/化学品输入或输出 | 关闭 |
| 输入材料首尾互换 | 交换处理样板的第一个和最后一个输入，适配重视输入顺序的子网机器 | 关闭 |

**规则页。** 一条规则由搜索条件、范围（产物、原料或全部）和动作组成。“排除”使匹配的配方不进入样板；“设置选项”为匹配的配方单独设定上表中的开关。每张样板最多 32 条规则，每条规则都会显示命中的配方数量。

- 条件使用搜索语法：`@模组`、`$标签`（可用 `*` 通配，例如 `$*/copper`）、`=ID`、`!` 取反；多个词必须同时匹配。
- **样板选择**标签页的**搜索 → 规则**按钮把当前搜索变成规则。右击卡片可单独选择该配方的原料并设置选项。
- 手动固定优先于排除规则。选项的优先级为：配方自身的值 > 最后一条匹配的规则 > 样板设置。
- **重置手动状态**会清除所有固定状态，包括从旧版本转换来的固定。

**选择原料。** 当配方的一个输入接受多种物品（例如任意木板）时，右击卡片并点击该原料，即可从允许的物品中为此配方或整张样板选择。点击**保存**后，选择会存入样板物品。开启物品替换时，AE 先使用所选物品，也可使用其他候选；关闭时，该配方只使用所选物品，机器配方也是如此。**自动**会清除选择，之后由整张样板的选择或服务端列表决定。更改原料前，请先让该配方正在进行的任务完成。

**优先原料。** 没有手动选择时，由服务端通用配置中的 `aggregatePattern.ingredientPreference` 为所有样板决定首选物品。默认值 `["minecraft"]` 优先原版物品，因此“任意玻璃”会使用普通玻璃。条目可以是模组 ID 或物品 ID（`minecraft:birch_planks`）；物品 ID 优先于模组 ID，其次靠前的条目优先。没有条目匹配或列表留空时，沿用 0.2.11 之前的选择，通常是按字母顺序最靠前的 ID。修改前请先让正在进行的合成任务完成。

配方集规则（默认全部关闭，按样板设置，选择界面的设置页同样可用）：

| 选项 | 作用 | 默认 |
| --- | --- | :---: |
| 可逆配方 | 关闭 / 保留压缩 / 两者都移除：处理精确互逆的配方对（如 9 锭 ⇄ 1 块），配方接受该方块的多种变体时也算在内。“保留压缩”会保留多对一的一方；1 对 1 的配方对只有“两者都移除”才会移除，仅互换变体的配方从不移除 | 关闭 |
| 合并重复配方 | 合并输入输出完全相同但 ID 不同的配方，保留配方 ID 最小的一个 | 关闭 |
| 跳过含隐藏物品的配方 | 跳过产物在 JEI 中被隐藏或整个输入槽被隐藏的配方；仅适用于 JEI 扫描生成的样板 | 关闭 |

配方集规则在玩家勾选、规则页和各配方开关之后生效，每次展开样板时重新应用，配方重载后依然有效。三个及以上配方构成的更长循环只统计、不移除。设置页状态行显示被移除的数量；选择界面中被排除的配方会变暗，提示文字形如“被设置排除：重复配方”。样板连接器与封装机器绑定路径暂未应用这些规则。

### 动态配方路由

**天枢样板路由器不是合成 CPU。** 它只负责优化下单计算与冲突配方选择，真正的任务仍由玩家搭建的普通 AE 合成 CPU 执行。

同一 ME 网络中有在线路由器时，合成确认界面会出现本次订单的路线偏好。可行性永远固定在第一位，保证最终采用的路线材料充足、能够完成。其余规则可以拖动排序、反向选择或关闭：

- 依赖路径更短或更长；
- 整条生产链的材料余量更多或更少；
- 单次产出更多或更少；
- 等待更少，优先选择有空闲设备的路线。

聚合样板默认优先级为 `-1`，因此玩家手动编码、优先级为 `0` 的普通样板始终优先。方块界面保存全局默认偏好，下单界面则允许临时覆盖并实时重新计算。默认情况下副产物只能随主产物生产，不能单独触发一整套昂贵配方；只有主动开启**副产物可独立下单**后，副产物才与主产物拥有相同的下单资格。

默认开启的**循环增殖**资格开关会识别 `A + D → 2A` 这类直接增殖回路：先保留一个真实的 `A` 作为启动种子，再按每次净增加 `1A` 计算执行次数，直到满足后续步骤。没有启动种子或回路没有正增殖时会安全地判定不可行；也可以在路由器中全局关闭，或在单次下单时临时关闭。

路由引擎已经完整内置，本模组不依赖 Thunderbolt 或 AE2 Lightning Tech。即使玩家安装了它们，普通闪电科技 CPU 仍由玩家安装的对应版本自行管理；只有网络中存在在线的天枢路由器时，AE 全样板才会应用自己的路由逻辑。

**缺料简短提示。** 订单无法合成时，AE2 会列出所有缺少的材料。确认界面左侧的列表按钮可以用一句话代替该列表，例如“材料不足，无法合成 64× 铁锭”；再次点击即可恢复列表。该按钮不需要路由器，默认关闭，由每位玩家自行设置。

### 兼容与依赖

| 组件 | 支持情况 |
| --- | --- |
| AE 全样板 | 0.2.12-beta.2 |
| Minecraft | 1.20.1 |
| 模组加载器 | Forge 47.1.25+（编译：47.4.20） |
| Java | 17 |
| Applied Energistics 2 | 15.4.10（必需） |
| 配方查看器 | JEI 15.x，或 EMI + TooManyRecipeViewers |
| AE 通用键 | 原生物品与流体；安装 Applied Mekanistics 后支持 Mekanism 化学品 |
| 机器生态 | 原版、Mekanism 及已测试的工厂附属、机械动力、神秘农业、工业先锋 |
| 合成生态 | 原版合成/切石/锻造、Extended Crafting、PackagedAuto/PackagedExCrafting |
| 样板供应器附属 | ExtendedAE、ExtendedAE Plus、AdvancedAE、MEGA Cells、Neo ECO AE Extension、AE2 Crystal Science、AE2 Lightning Tech、AE2LT Packaged Provider |

所有兼容模组均为可选依赖：不安装它们时，客户端和专用服务器也能正常启动。发布 JAR 不会把 AE2、JEI、EMI、Mekanism 或其他外部模组打包进去。

更精确的能力边界与测试版本见[支持矩阵](docs/product/support-matrix.md)和[已知限制](docs/product/limitations.md)。

### 安装

1. 安装 Minecraft 1.20.1、Forge 47.1.25+、Java 17 与 Applied Energistics 2 15.4.10。
2. 若要使用通用聚合样板扫描，请安装 JEI，或同时安装 EMI 与 TooManyRecipeViewers。
3. 把 AE 全样板 JAR 同时放入客户端与服务端的 `mods` 文件夹。
4. 再按整合包需求添加机器模组和 AE 附属；它们都不是本模组的强制依赖。

## Development / 开发

```bash
python tools/check_docs.py
./gradlew test
./gradlew runGameTestServer
./gradlew runClient
./gradlew runServer
./gradlew clean check build
```

The CI matrix covers unit tests, four dedicated amplifying-cycle gates, real client startup smoke tests, a two-process save/reopen persistence test, and no-GUI GameTests across minimal AE2, JEI, EMI/TMRV, machine-mod, provider-add-on, packaging, and Mekanism-add-on profiles. Test fixtures are downloaded at pinned versions during CI and are not bundled into the release JAR.

CI 会执行单元测试、四组独立的循环增殖门禁、真实客户端启动冒烟测试、跨两个独立游戏进程的存档重开测试，以及最小 AE2、JEI、EMI/TMRV、机器模组、供应器附属、打包合成和 Mekanism 附属等多组无界面 GameTest；测试依赖在流水线中按固定版本下载，不会进入发布 JAR。

Start with the [documentation index](docs/index.md). Architecture decisions, environment setup, testing strategy, release steps, troubleshooting, and the project roadmap are maintained under [`docs/`](docs/).

完整文档从[文档索引](docs/index.md)开始；架构决策、开发环境、测试策略、发布流程、排障说明和路线图均维护在 [`docs/`](docs/) 中。

## License / 许可证

Original AE All Pattern code is released under the [MIT License](LICENSE). The bundled routing-core portions derived from Thunderbolt Core and the single-block host code derived from AE2 Lightning Tech retain LGPL-3.0 notices. The Tianshu controller model and textures retain CC BY-NC-SA 3.0 terms. See [NOTICE.md](NOTICE.md) and the [licensing and assets policy](docs/development/licensing-and-assets.md) for full attribution.

AE 全样板自有代码使用 [MIT License](LICENSE)。内置路由核心中移植自 Thunderbolt Core 的部分，以及源自 AE2 Lightning Tech 的单方块宿主代码，保留 LGPL-3.0 声明；天枢控制器模型与贴图保留 CC BY-NC-SA 3.0 条款。完整来源与署名见 [NOTICE.md](NOTICE.md) 和[许可与素材政策](docs/development/licensing-and-assets.md)。
