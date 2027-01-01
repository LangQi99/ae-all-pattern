# 构建与平台发布

## 发布前

1. 确认 `git status` 只包含本次计划内容，随后提交到 clean tree。
2. 检查 `gradle.properties`、mods.toml、README 版本表和更新 JSON 一致。
3. 运行 `./gradlew clean test check build`；`check` 会验证版本元数据、许可证、图标、贴图和 JAR 不夹带上游类。
4. 启动无 JEI 专服、完整客户端和发布测试存档。
5. 核对两个版本的发布 JAR 与 SHA-256：`aeallpattern-1.20.1-forge-<version>.jar` 和 `aeallpattern-1.21.1-neoforge-<version>.jar`。
6. 记录 commit SHA、Java、Forge、AE2、Mekanism 与 JEI 版本。

## GitHub Release

- 使用语义版本 tag，例如 `v0.1.0`。
- Release notes 写用户可见变化、兼容矩阵、升级注意和已知限制。
- 文件名包含 MC 与 loader。
- 如果同一 Release 放多个 MC 版本，分别标明依赖，不把一个 JAR 标为 universal。

## 自动发布

在 `mc/1.20.1` 上推送 tag `v<mod_version>` 后，工作流 [release.yml](../../.github/workflows/release.yml) 会构建两个版本，并发布到同一个 Release。每个 Release 都包含这三个文件：

| 文件 | 来源 |
| --- | --- |
| `aeallpattern-1.20.1-forge-<version>.jar` | tag 指向的提交，Java 17 |
| `aeallpattern-1.21.1-neoforge-<version>.jar` | `main` 的最新提交，Java 21 |
| `SHA256SUMS` | 两个 JAR 的校验和 |

1. 在 `mc/1.20.1` 和 `main` 两个分支的 `gradle.properties`、README 版本表和 `CHANGELOG.md` 中写入同一个新版本，合并后等待两边的 CI 全部通过。
2. 发布说明取自 `mc/1.20.1` 上的 `docs/release/<version>.md`；没有这个文件时，合并两个分支 `CHANGELOG.md` 中的 `## <version>` 一节。其中的链接使用完整 URL，相对链接在 Release 页面和平台上会失效。末尾会自动附上两个 JAR 的构建提交。
3. 只推送 tag，不要手动创建 Release（`upstream` 指 `LangQi99/ae-all-pattern`）：

   ```bash
   git fetch upstream
   git tag v<version> upstream/mc/1.20.1
   git push upstream v<version>
   ```

工作流依次执行：

1. 检查 tag 与两个分支的 `mod_version` 一致、提交位于 `mc/1.20.1`，并且有发布说明；同时确定要构建的 `main` 提交。
2. 两个版本各运行一次 `./gradlew clean check build`，再为两个 JAR 生成 `SHA256SUMS`。
3. 创建 GitHub Release 并附上这三个文件。同名 Release 已存在时中止，不替换文件。
4. 把两个 JAR 分别上传到 CurseForge 和 Modrinth，共四个任务。未设置 token 的平台会跳过，运行页面有提示。

发布类型由版本号决定：

| 版本号 | GitHub | CurseForge 与 Modrinth |
| --- | --- | --- |
| 带后缀，例如 `0.2.12-beta.1` | Pre-release，不标为 Latest | beta |
| 不带后缀，例如 `0.2.12` | 正式版，标为 Latest | release |

检查不通过、任一构建失败或缺少文件时，工作流会中止，三个平台上都不发布任何内容。

tag 有误或必须修改 `mc/1.20.1` 时，先用 `git push --delete upstream v<version>` 删除 tag，修正后重新推送。其他错误排除原因后不需要新的 tag：

- “Re-run failed jobs” 只重复失败的部分，已成功的不会再执行；`main` 仍使用检查时确定的提交。
- 修复已合并到 `main` 时，点 “Re-run all jobs”，工作流会改用 `main` 的最新提交。这只适用于 Release 尚未创建的情况。
- 之后才补上 token 的平台，可以单独重跑它的两个 `Upload` 任务。

### 试运行

修改 `release.yml` 的 Pull Request 会触发试运行：构建相同的三个文件，但不发布。`main` 的版本不同时，试运行只给出警告，正式 tag 则会中止。运行页面显示标题、发布类型、校验和与发布说明，文件保存在 artifact `release-<version>` 中。手动试运行（Actions → Release → Run workflow）需要默认分支 `main` 上也有这个文件。

### Secrets 与变量

在 `LangQi99/ae-all-pattern` 的 Settings → Secrets and variables → Actions 中设置。没有这些设置时，只发布 GitHub Release。

| 名称 | 类型 | 内容 |
| --- | --- | --- |
| `CURSEFORGE_TOKEN` | Secret | [CurseForge API token](https://authors.curseforge.com/#/settings/api-tokens)，由有项目上传权限的账号创建 |
| `CURSEFORGE_PROJECT_ID` | Variable | `1680054` |
| `MODRINTH_TOKEN` | Secret | [Modrinth personal access token](https://modrinth.com/settings/pats)，权限只选 “Create versions” |
| `MODRINTH_PROJECT_ID` | Variable | Modrinth 项目 ID |

token 只放在 Secrets 中，不写入仓库、日志或 issue。

## Modrinth / CurseForge

- AE2 和 GuideME 标 required。
- Mekanism、JEI 和 Applied Mekanistics 按实际功能标 optional；1.21.1 另有 AE2 JEI Integration，它只在 CurseForge 上有项目。
- 自动上传的依赖按 loader 写在 `release.yml` 中；修改 `mods.toml`（1.20.1）或 `neoforge.mods.toml`（`main`）的依赖时一并更新。
- 游戏版本、loader 和 Java 版本必须与 JAR 一致。
- 中文名放简介或本地化描述；项目主标题保持易搜索的英文名。
- 上传后从平台下载一次并核对 SHA-256，再用下载文件启动。

## 自动一致性

Mekanical Create 曾发生代码/JAR 已更新但 `docs/update.json` 仍旧的问题。本项目发布任务应加入版本一致性测试，避免 GitHub、更新 JSON、平台和 JAR 元数据漂移。
