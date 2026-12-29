# 当前支持矩阵

本页描述仓库当前代码，而不是最终愿景。具体依赖版本以根目录 `gradle.properties` 为唯一构建事实来源。

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| Minecraft 1.20.1 + Forge | 已实现、已发布 | 当前 `mc/1.20.1` 分支；Java 17；最低 Forge 47.1.25，编译使用 47.4.20；发布版本见 [Releases](https://github.com/LangQi99/ae-all-pattern/releases) |
| Minecraft 1.21.1 + NeoForge | 已实现、已发布 | 由 `main` 分支维护，不与本分支产物混用 |
| AE2 Grid Node/provider | 已实现 | 一个频道、2 AE/t，断频道时停止发布 |
| 两阶段绑定与持久化 | 已实现 | 默认不限距离并允许跨维度，可用 `maxBindingDistance` 与 `allowCrossDimension` 限制；所有者校验；schema 化 SavedData |
| 紫色 AE 包围框 | 已实现 | 只同步给所有者，96 格客户端渲染上限 |
| 虚拟处理样板 | 已实现 | `ICraftingProvider` + 绑定级稳定身份，不生成实体样板库存 |
| 输入安全缓冲 | 已实现 | 先持久接管，再模拟/提交；解绑和拆除可恢复尚未投出的物品 |
| 原版熔炉/高炉/烟熏炉 | 已实现 | 机器或外部物流自行供燃料，单输入确定性主产物 |
| 链接器吞吐量 | 已实现 | 配方相同的机器分担请求；阻挡模式、智能翻倍、每轮上限（1–64）、投料间隔（1–40 刻）、产物自动回收；TPS 过低时自动降速 |
| Mekanism 冶炼/粉碎/富集 | 已实现 | 单机与对应工厂；依赖缺失时 compat 不加载 |
| Mekanism 融合机/精密锯木机 | 已实现 | 单机与对应工厂；融合机的两种输入作为一次事务投入 |
| Mekanism Extras / More Machine 工厂 | 已实现（可选） | 上述受支持工序的附属等级工厂，以及 More Machine 自有的物品处理工序 |
| JEI 或 EMI/TMRV 聚合样板扫描 | 已实现 | 右击机器时按页上传配方，物品/流体保存为 AE 通用键；每次服务端启动后自动重新扫描一次 |
| 配方集规则 | 已实现 | 可逆配方（包括接受多种方块变体的配方）、合并重复、跳过含隐藏物品；按样板设置，默认关闭 |
| 规则页与单配方选项 | 已实现 | 按搜索式排除配方或改写编码选项；手动固定优先于规则；每张样板最多 32 条规则 |
| 优先原料 | 已实现 | 服务端列表 `aggregatePattern.ingredientPreference` 决定多候选输入的首选物品，默认优先原版 |
| 原料选择菜单 | 已实现 | 右击配方即可为该配方或整张样板选择原料；保存在样板物品中，优先于服务端列表 |
| 天枢样板路由器 | 已实现 | 下单时按路径、库存余量、单次产出与等待时间选择路线；支持循环增殖；不是合成 CPU |
| 缺料简短提示 | 已实现 | 合成确认界面的按钮，用一句话代替缺料列表；不需要路由器；保存在玩家自己的客户端配置中，默认关闭 |
| Mekanism Chemical 聚合样板 | 已实现（可选） | 安装 Applied Mekanistics 后保留真实 Chemical 键和数量 |
| PackagedAuto 聚合样板 | 已实现（可选） | 聚合样板可在包装供应器工作流中展开并保持目标机器映射 |
| Advanced AE 高级样板编码器 | 已实现（可选） | 仅灌注工厂聚合样板可被高级样板编码器读取编辑；未选中的子样板不向编码器暴露 |
| 样板供应器附属 | 已实现（可选） | 已验证 ExtendedAE、ExtendedAE Plus、AdvancedAE、MEGA Cells、Neo ECO AE Extension、AE2 Crystal Science、AE2 Lightning Tech、AE2LT Packaged Provider |
| 万象合金炉聚合样板 | 已实现（可选） | 安装 Useless Mod 时启用高级合金炉兼容；缺失时对应混入不加载 |
| 诊断 | 已实现 | `/aeallpattern status` 与管理员 `/aeallpattern perf` |
| 绑定器自动投料的概率/流体/化学品 | 暂不支持 | 聚合样板发布与机器执行是两条独立边界；执行仍需对应 AE 兼容层 |
| Project Infinity 0.1 整合包版本（开发环境 GameTest） | 已验证（部分） | `-Pruntime_pack_infinity=true`：AE2 15.4.11、ExtendedAE Plus 1.6.3、AdvancedAE 1.3.6、PackagedAuto 3.4.15.46、Applied Mekanistics 1.4.3、Mekanism 10.4.16.80、JEI 15.56.0.205 同时加载，全部 GameTest 通过；ExtendedAE 1.4.21 仅用整合包 jar 在本机验证（CI 使用 Modrinth 上的 1.4.18） |
| Project Infinity 整合包内实机验收 | 待验收 | 清单见 `docs/testing/project-infinity-acceptance.md`；EAEP 1.6.3 超级装配矩阵、mae2/EAEP TAIL 注入、OmniSequence 批量查询、`/reload` 期间扫描等仅有单元测试或字节码核查 |
| Neo ECO AE Extension 20.4.2 | 开发环境启动失败 | Forge 47.4.20 开发环境中其 `CraftingServiceMixin` 抛出 `InvalidInjectionException`（`submitJob` 重载）；整合包内是否正常待实机验收 |

任何 Release 都必须同步更新本表，避免“文档愿景”被误认为已发布功能。

1.20.1 默认测试矩阵仍使用 ExtendedAE Plus 1.6.1-f1 + ExtendedAE 1.4.6，以及 Neo ECO AE Extension 20.3.0；整合包版本档位（见上表）为附加配置。其中 ExtendedAE Plus 1.6.3 已在该档位通过启动与 GameTest；Neo ECO AE Extension 20.4.2 尚未通过（见上表）。
