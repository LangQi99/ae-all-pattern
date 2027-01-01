# 文档索引

这套文档把 Mekanical Create 开发中积累的工程经验转换成 AE All Pattern 的可执行约定。正文使用中文，路径使用英文，便于代码引用与跨平台链接。

## 产品

- [愿景、范围与术语](product/vision-and-scope.md)
- [玩家操作流程](product/user-flow.md)
- [当前支持矩阵](product/support-matrix.md)
- [限制、风险与非目标](product/limitations.md)
- [配方查看器催化剂输入](product/viewer-catalysts.md)（英文）
- [功能想法与优先级](product/feature-ideas.md)（英文）

## 架构

- [总体架构](architecture/overview.md)
- [绑定协议、持久化与安全](architecture/binding-and-persistence.md)
- [配方发现：RecipeManager 与 JEI 边界](architecture/recipe-discovery.md)
- [AE2 虚拟样板服务](architecture/virtual-pattern-provider.md)
- [机器适配器系统](architecture/machine-adapters.md)
- [客户端、服务端与紫色包围框](architecture/client-server-and-rendering.md)
- [性能、缓存与诊断](architecture/performance-and-cache.md)

## 开发

- [开发环境](development/environment-setup.md)
- [依赖、源码与资源下载](development/dependency-and-source-download.md)
- [启动、调试与常用任务](development/project-startup.md)
- [代码复用、继承、组合与反射](development/code-reuse-and-inheritance.md)
- [资源、数据生成与静态校验](development/resources-and-datagen.md)
- [Git、工作树与多版本移植](development/git-and-multiversion.md)
- [Minecraft 1.21.1 与 1.20.1 并行开发规范](development/dual-version-development.md)
- [许可、署名与素材政策](development/licensing-and-assets.md)
- [沉浸工程催化剂槽回归](development/immersive-catalyst-testing.md)
- [Masterful Machinery 与 GuideME 双版本回归](development/masterful-and-guideme-testing.md)
- [正式 Forge 客户端回归](development/production-client-testing.md)（英文）

## 测试

- [测试策略](testing/strategy.md)
- [测试存档生成](testing/test-world-generation.md)
- [人工验收清单](testing/manual-checklist.md)
- [样板供应器兼容与重进存档回归（2026-09-17）](testing/provider-compatibility-2026-09-17.md)
- [Project Infinity 验收清单](testing/project-infinity-acceptance.md)（英文）
- [Project Infinity 附属清单](testing/project-infinity-inventory.md)（英文）

## 发布与运维

- [构建与平台发布](release/build-and-publish.md)
- [版本移植](release/version-porting.md)
- [热修复与回滚](release/hotfix-and-rollback.md)
- [故障排查](operations/troubleshooting.md)
- [玩家反馈模板](operations/support-template.md)
- [1.20.1 问题分类（2026-12-09）](operations/issue-triage-2026-12-mc1201.md)（英文）
- 发布说明：[0.2.6](release/0.2.6.md)、[0.2.7](release/0.2.7.md)、[0.2.8](release/0.2.8.md)、[0.2.12-beta.1](release/0.2.12-beta.1.md)、[0.2.12-beta.2](release/0.2.12-beta.2.md)、[0.2.12-beta.3](release/0.2.12-beta.3.md)；其他版本见[更新日志](../CHANGELOG.md)
- [介绍视频录制脚本](video-recording-script.zh-CN.md)

## 决策与计划

- [实施路线图](roadmap.md)
- [ADR-0001：服务端 RecipeManager 是配方真源](decisions/0001-recipe-manager-is-authority.md)
- [ADR-0002：使用自有 AE 网络锚点](decisions/0002-owned-ae-grid-anchor.md)
- [ADR-0003：机器能力通过适配器扩展](decisions/0003-machine-adapter-registry.md)
- [ADR-0004：发布虚拟样板而非生成实体样板](decisions/0004-virtual-not-physical-patterns.md)
- [参考资料](sources.md)

## 设计与实施计划（英文）

按日期保存的工作记录，描述当时的决定；当前行为以支持矩阵和代码为准。

| 主题 | 设计 | 计划 |
| --- | --- | --- |
| 仓库整理 | [设计](superpowers/specs/2026-12-09-repo-cleanup-design.md) | [计划](superpowers/plans/2026-12-09-repo-cleanup.md) |
| 配方集规则 | [设计](superpowers/specs/2026-12-10-recipe-set-filters-design.md) | [计划](superpowers/plans/2026-12-10-recipe-set-filters.md) |
| 冷缓存展开与热点路径 | [设计](superpowers/specs/2026-12-11-cold-expansion-and-hot-paths-design.md) | [计划](superpowers/plans/2026-12-11-cold-expansion-and-hot-paths.md) |
| 聚合样板规则页 | [设计](superpowers/specs/2026-12-15-aggregate-rules-tab-design.md) | [计划](superpowers/plans/2026-12-15-aggregate-rules-tab.md) |
| 优先原料 | [设计](superpowers/specs/2026-12-24-preferred-ingredients-design.md) | [计划](superpowers/plans/2026-12-24-preferred-ingredients.md) |
| 原料选择菜单 | [设计](superpowers/specs/2026-12-24-ingredient-menu-design.md) | [计划](superpowers/plans/2026-12-24-ingredient-menu.md) |
| 变体压缩与缺料简讯 | [设计](superpowers/specs/2026-12-27-compress-and-short-missing-design.md) | [计划](superpowers/plans/2026-12-27-compress-and-short-missing.md) |

另有一份任务说明：[空输入候选导致的崩溃](tasks/npe-fix-brief.md)（德文）。
