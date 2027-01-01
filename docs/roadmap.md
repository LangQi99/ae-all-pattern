# 实施路线图

Phase 0–5 记录初始建设阶段，Phase 6 汇总之后已完成的主要工作，最后一节是下一步。逐版本的变化见[更新日志](../CHANGELOG.md)，当前能力见[支持矩阵](product/support-matrix.md)。

## Phase 0：工程骨架

- [x] NeoForge 1.21.1 可编译项目。
- [x] Forge 1.20.1 / Java 17 完整兼容分支与独立依赖矩阵。
- [x] AE2/JEI/Mekanism 依赖分层。
- [x] 绑定器与链接器注册。
- [x] 配方指纹纯单元测试。
- [x] 架构、开发、测试、发布文档。

## Phase 1：绑定与链接器

- [x] 链接器方块、BlockEntity、IManagedGridNode、频道与能耗。
- [x] Binder Data Component 和两阶段服务端状态机。
- [x] SavedData、schema 隔离、所有者权限与解绑。
- [x] 紫色包围框同步和渲染。
- [x] 纯状态机测试和资源测试。
- [x] 基础 GameTest。

## Phase 2：原版熔炉 MVP

- [x] MachineAdapterRegistry。
- [x] RecipeManager 共享索引、规范化、指纹和 diff。
- [x] VanillaFurnaceAdapter；燃料由机器或外部物流供应。
- [x] PatternDetailsHelper + ICraftingProvider。
- [x] IncomingBuffer、跨面强制输入、PendingCraft 与确定性输出自动回收。
- [x] `/reload` 代数失效、NBT 往返、堵塞保留和断频道发布保护。

## Phase 3：Mekanism

- [x] 条件加载 Mek compat。
- [x] 充能冶炼炉与冶炼工厂适配。
- [x] 明确 RecipeType 映射、绑定面优先与合法输入面自动回退。
- [x] 粉碎/富集等确定性 ItemStackToItemStack 配方。
- [x] 无 Mek 专服和完整环境双矩阵 GameTest。

## Phase 4：展示、过滤与性能

- [x] JEI 轻量使用说明；完整目录继续只在 AE 终端显示，避免大包同步和信息越权。
- [ ] 绑定过滤 UI 和优先级（尚未实现；每个适配器目录仍使用 4096 硬上限）。
- [x] 诊断命令、缓存统计和 10000 指纹规模门禁。
- [x] GameTest 空结构自动生成与测试场清单生成器。

## Phase 5：发布

- [x] 自有 16×16 图标、128×128 模组图标和完整模型。
- [ ] README 实机截图与演示视频（发布页面素材，不阻塞代码产物）。
- [x] GitHub Release 与 CurseForge 上传。
- [ ] Modrinth 上传（需要维护者平台凭据）。
- [x] 版本、元数据与 JAR 内容一致性门禁。

## Phase 6：聚合样板、路由与附属兼容

- [x] 从 JEI 或 EMI/TMRV 生成聚合样板，目录保存在服务端并可在重启后恢复。
- [x] 天枢样板路由器与循环增殖规划。
- [x] 样板供应器附属兼容，以及 Project Infinity 版本组合的 GameTest。
- [x] 链接器负载均衡、智能翻倍、投料间隔与 TPS 保护。
- [x] 配方集规则与跨 tick 后台展开。
- [x] 规则页与单配方选项。

## 下一步

理由、来源与未采纳的想法见[功能想法与优先级](product/feature-ideas.md)。

- [ ] M0：合并已有分支（规则页、空输入修复、CI 修复、Smart Doubling、Material Groups）。
- [x] M1（0.2.11-beta.4）：优先原料，修复 LangQi99/ae-all-pattern#53（[设计](superpowers/specs/2026-12-24-preferred-ingredients-design.md)、[计划](superpowers/plans/2026-12-24-preferred-ingredients.md)）。
- [x] 0.2.12-beta.1：可逆配方规则识别接受多种方块变体的配方；合成确认界面的缺料简短提示（[设计](superpowers/specs/2026-12-27-compress-and-short-missing-design.md)、[计划](superpowers/plans/2026-12-27-compress-and-short-missing.md)）。
- [x] 0.2.12-beta.2：服务器重启后继续进行中的合成任务，配方 ID 改变时也能识别；PackagedAuto 可为组合封包合成器生成封包。
- [x] 0.2.12-beta.3：刚放入聚合样板或刚加载世界时下单的任务不再一直等待；任务会换回自己的样板；切石任务保持原有产物。
- [ ] M2：选择界面的查找、说明与整理。
- [ ] M3：路由器优先使用现有库存，并说明选择原因。
- [ ] M4：在样板与玩家之间共享规则。
