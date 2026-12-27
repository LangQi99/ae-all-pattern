# Repo cleanup (mc/1.20.1) – design

## Intent
The repository feels cluttered; it should look tidy and professional
without diverging from upstream (LangQi99/ae-all-pattern).

## Goals
- Every released state lives on `mc/1.20.1`; no stale feature/release branches.
- A grouped, commented `.gitignore` that covers all local artefacts.
- Standard contributor scaffolding: `CONTRIBUTING.md`, issue and PR templates.

## Non-goals / anti-goals
- No moving, renaming or deleting of files that also exist upstream
  (`third_party/`, `libs/complieOnly/`, `更新记录-*.md`, `tools/video/`, docs).
  Doing so would cause conflicts on every upstream merge.
- No code or build changes.

## Approaches
- **A – branches + scaffolding (chosen):** merge, prune branches, improve
  `.gitignore`, add templates. Zero upstream divergence.
- B – A plus root tidy-up and `complieOnly` rename: cleaner root, but
  recurring merge conflicts with upstream.
- C – full restructure: risky for the build, effectively a hard fork.

## Design
1. **PR 1 – release branch into `mc/1.20.1`.** `release/1.20.1-0.2.9-beta.1`
   contains both `claude/mc1201-*` branches (36 commits, tag `v0.2.9-beta.1`)
   that are missing on `mc/1.20.1`. It merges without conflicts. Opened from
   the existing branch; no new commits.
2. **PR 2 – `chore/repo-cleanup`:**
   - `.gitignore`: same rules regrouped under headings (Gradle/build,
     run dirs, IDEs, OS, Python, logs, local secrets/agent files) plus
     `__pycache__/`, `*.pyc`, `.claude/`, `Thumbs.db`, `desktop.ini`, `*.class`.
     Ensure nothing currently tracked becomes ignored.
   - `CONTRIBUTING.md`: branches per MC version, build/test commands, commit
     style (Conventional Commits, as used in history), links into `docs/`.
   - `.github/ISSUE_TEMPLATE/` (bug report, feature request, config) and
     `.github/pull_request_template.md`, in English like the rest of the repo.
3. **After PR 1 is merged:** delete the three remote branches
   `claude/mc1201-addon-support`, `claude/mc1201-mekanism-linker`,
   `release/1.20.1-0.2.9-beta.1` (tag `v0.2.9-beta.1` keeps the release).

## Left to the builder
Exact template wording; build commands are taken from `build.gradle` / docs.
