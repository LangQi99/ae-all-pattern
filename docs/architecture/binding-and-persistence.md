# 绑定协议、持久化与安全

## BinderState

绑定器使用 Data Component 保存临时选择，不保存 Java 对象：

```text
schemaVersion
owner UUID
anchor dimension + BlockPos
anchor block/entity fingerprint
selection timestamp
```

绑定完成后，长期记录由链接器或世界 `SavedData` 管理：

```text
binding UUID
owner UUID
anchor reference
target dimension + BlockPos + clicked side
target block/entity fingerprint
adapter id + adapter schema
recipe filter/config
created/last validated time
```

## 服务端验证顺序

1. 确认交互来自服务端玩家，客户端包只表示请求。
2. 检查绑定器组件可解码且 schema 可迁移。
3. 检查玩家与两个位置的距离、维度和区块加载状态。
4. 解析链接器自己的 `IManagedGridNode`，不能复用旧 Grid 引用。
5. 校验链接器所有者；Grid Node 使用放置者作为 AE2 owning player，并要求当前在线、供能且有频道。
6. 校验目标方块实体类型指纹与可用适配器。
7. 检查目标没有被另一个不兼容绑定占用。
8. 原子写入绑定记录，随后才同步客户端和刷新 AE 目录。

## 为什么不保存 Grid ID 或 Grid 对象

AE 网络会因线缆拆除、频道、区块加载和服务器重启而拆分、合并或重建。内部 Grid 身份不是稳定存档 API。持久化只保存自有链接器位置，使用时从链接器节点重新解析当前 Grid。

## 聚合样板的开关数据

聚合样板物品在复合标签 `aeallpattern` 中使用三个键：

- `aggregate_pattern_rules`：固定、规则、单个配方的选项和所选原料。0.2.11 及以后版本以它为准。
- `aggregate_pattern_selection`：开关状态的旧格式副本（配方 ID 列表），供 0.2.10 及更早版本读取。
- `aggregate_pattern_selection_hash`：整数，副本写入时的哈希，与 ID 顺序无关。

0.2.11 保存开关状态时同时写入副本和哈希；需要列出的配方 ID 超过 4,096 个时不写副本，避免物品数据对网络传输过大。读取时，副本与哈希不一致说明旧版本改过它，改动会被采用。以下情况例外，前两种是因为旧版本读不到目录时会清空列表：

- 规则中关闭的配方，在副本中仍关闭的不到一半时，视为列表已丢失：只采用副本中关闭的配方，不开启任何配方。
- 只列出开启配方的副本变为空，而按当前目录重新生成的副本仍与哈希一致时，以 `aggregate_pattern_rules` 为准。
- 只列出开启配方的副本中，没有一个配方仍在目录中，并且目录中的配方都没有保存过开关状态时，无论哈希是否一致都采用副本，即关闭全部配方。否则，重新扫描替换全部 ID 后，样板会发布整个目录。

## 迁移与恢复

- 每种记录都有独立 schema 版本。
- 解码失败时保留原数据副本并把记录标为“需要迁移”，不能让区块加载崩溃。
- 旧字段只在至少一个稳定版本周期后删除。
- 机器类型变化时不自动把材料投向新机器，要求重新确认绑定。
- 解绑或拆除链接器会把尚未转运的缓冲输入掉落到链接器位置；已进入目标机器的物品不重复补偿。
