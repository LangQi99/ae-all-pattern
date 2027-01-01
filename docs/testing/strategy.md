# 测试策略

## 测试金字塔

### 纯单元测试

不启动 Minecraft，覆盖：

- `RecipeFingerprint` 确定性和 schema 失效。
- 配方规范化、排序、去重与 tag 展开上限。
- 目录 diff、缓存代数和 LRU 淘汰。
- 绑定状态机与权限决策。
- 输入所有权转入持久 IncomingBuffer 的全有或全无，以及转运失败不丢物。
- 解绑与拆除时 IncomingBuffer 可恢复尚未转运的物品。

复杂规则应拆到不依赖 BlockEntity 的小类中，避免每次验证都启动游戏。

### 静态资源测试

覆盖 mods.toml、语言键、模型、loot、挖掘 tag、Data Component 持久化和版本一致性。

### GameTest

- 建立 AE 网络和链接器，绑定熔炉。
- 目录出现预期样板。
- 请求合成后一次性投入材料。
- 拆锚点、断频道、替换机器、输出堵塞和重载。
- Mekanism 已安装时测试电炉与工厂。

### 启动与人工测试

- 无 JEI 专用服务器启动。
- 有 JEI 客户端启动。
- 无 Mekanism 启动，compat 类不被加载。
- 带 Mekanism 启动并完成真实自动合成。
- 重启世界、区块卸载、网络拆分/合并。

## CI 门禁

提交 PR 前在本地至少运行：

```bash
python tools/check_docs.py
./gradlew clean check build
./gradlew runGameTestServer
```

`.github/workflows/build.yml` 是 CI 矩阵的唯一事实来源，包含以下任务：

| 任务 | 内容 |
| --- | --- |
| `build` | 文档检查、单元测试（含 10000 指纹规模门禁）、版本与 JAR 内容校验 |
| `production-client` | 用发布 JAR 启动正式 Forge 客户端，覆盖最低 Forge、JEI 与下单界面 |
| `amplifying-cycles` | 循环增殖的四组独立测试 |
| `viewer-unit-tests` | JEI 与 EMI/TMRV 扫描器测试 |
| `client-smoke` | 开发环境客户端启动到标题界面：JEI、EMI/TMRV、仅 EMI、无配方查看器 |
| `gametest` | 各模组组合的无界面 GameTest，包括最小 AE2、供应器附属、PackagedAuto 与 Project Infinity 版本组合 |
| `restart-persistence` | 保存世界后在新进程中重新打开，聚合样板仍可下单，进行中的合成任务会完成，配方 ID 改变时也是如此；分别使用最小 AE2 与 Project Infinity 版本组合（智能翻倍、量子计算机） |

`.github/workflows/provider-compat.yml` 另外验证供应器附属的存档重开。

改动聚合样板、供应器混入或存储格式时，合并前还必须在本地通过 Project Infinity 组合与重开存档测试。

## 回归测试原则

每个玩家问题先增加最小复现测试，再修复。无法轻量模拟的世界行为写 GameTest 或固定测试存档步骤，不能只依赖“我进游戏感觉没问题”。
