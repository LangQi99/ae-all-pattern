# 性能、缓存与诊断

## 复杂度目标

- 每次 RecipeManager 代数：相关配方全量遍历最多一次/适配器。
- 每个绑定：从共享索引筛选，不重新解析全部 Recipe JSON。
- 每次 AE craftables 查询：返回已构建不可变列表，复杂度与公开样板数线性，不访问世界库存。
- 每 tick：不扫描配方，不反射遍历机器类层级。

## 缓存层

1. `RecipeManager -> SharedRecipeIndex`：世界生命周期弱引用或显式卸载清理。
2. `Adapter + machine type -> RecipeCatalog`：不可变、按代数替换。
3. `Binding -> immutable virtual pattern list`：由稳定指纹构建，在绑定或配方代数变化时替换。
4. `AggregatePatternExpander`：每台服务器缓存已展开的聚合样板（默认 1024 张，`aggregateExpansionCacheEntries` 可调）与单条配方（最多 200,000 条）。键包含配方代数、目录哈希、选项和规则，因此任何一项变化都会得到新的展开结果。替换目录会清空该缓存，并放弃仍在进行的旧目录展开。
5. `AggregatePatternLibrary.preferredRecipes`：每个目录缓存一份按优先原料排序的配方视图，不写入存档。目录被替换，或目录哈希、配方代数、`ingredientPreference` 变化时重建；列表变化还会提升配方代数，使第 4 层一并失效。样板自带原料选择时，在该视图之上再生成一份结果，每个目录保留最近 32 种选择；没有命中选择的配方直接复用视图中的对象。原料选择是第 4 层的键的一部分，但不进入虚拟样板 ID，因此只有原料改变的配方会得到新定义。

目录有 4096 硬上限、重建计数和明确失效条件。进程级缓存用 `RecipeManager` 弱键，值中不保存 Level、BlockEntity 或 Grid。

## 重载

- 玩家加入不清缓存。
- 数据包/KubeJS 真正重载时产生新代数。
- 先在服务端建立新不可变目录，再原子替换，避免 AE 读取半成品。
- 使用指纹 diff，仅在可见样板集合变化时通知 AE。
- 链接器目录按需同步重建。
- 重新扫描聚合样板目录时，`StableRecipeIds` 让已知配方沿用原来的样板 ID：依次比较完整内容、去除 NBT 的内容、每格首选原料，最后比较配方 ID 与产物。手动状态和单条配方选项按该 ID 保存，因此 KubeJS 重新编号或物品 NBT 变化不会使其丢失。内容可能在 ID 不变时改变，所以单条配方缓存以整条配方为键。
- 聚合样板在冷缓存时跨 tick 展开：每 tick 最多 256 条配方或 2 毫秒，避免大型目录卡住服务端。展开期间，AE2 样板供应器与通用回退先发布首个子样板；启用配方集规则时，完成前不发布任何子样板。`AggregatePatternMarkerDetails` 本身不得进入网络：它在展开完成后消失，用它规划的任务会失去供应器。

## 预算和保护

- 每个适配器目录最多公开 4096 张样板，单个 ingredient 最多展开 64 个变体。
- 适配器不做反射扫描。
- 空闲 tick 不访问 RecipeManager 或重建虚拟样板；只处理小型持久输入队列和节点可用性变化。

## 诊断

命令 `/aeallpattern perf` 输出：

```text
recipe generation, total/accepted/filtered
adapter scan milliseconds
catalog rebuild count and diff size
AE refresh count
pushPattern accepted/rejected
```

单元测试验证缓存淘汰和代数失效；spark 等采样工具只用于集成验证，不替代指标。
