# Repo Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Get the released 0.2.9-beta.1 code onto `mc/1.20.1`, prune stale branches, and add a tidy `.gitignore` plus contributor scaffolding.

**Architecture:** Two PRs against `mc/1.20.1` on `Papxx/ae-all-pattern`: PR 1 from the existing `release/1.20.1-0.2.9-beta.1` branch, PR 2 from `chore/repo-cleanup`. Branch deletion only after PR 1 is merged.

**Tech Stack:** git, GitHub CLI (`gh`), Markdown, GitHub issue forms (YAML).

**Spec:** `docs/superpowers/specs/2026-12-09-repo-cleanup-design.md`

## Global Constraints
- Do not move, rename or delete any file that exists on `upstream/mc/1.20.1`.
- No changes to code, `build.gradle`, `settings.gradle`, `gradle.properties`.
- All new files in English.
- PRs target `mc/1.20.1` on `Papxx/ae-all-pattern` (origin), never upstream.
- Commit messages: Conventional Commits, ending with the Claude co-author line.

## Review Focus
- A new ignore rule silently ignores a tracked file → `git ls-files -ci --exclude-standard` must print nothing (Task 2).
- `AGENTS.md`, `local.properties`, `secrets.properties` must stay ignored (Task 2, `git check-ignore`).
- Issue forms with invalid YAML are silently dropped by GitHub → parse each with Python `yaml`/`json`-free check (Task 3).
- Build/test commands in CONTRIBUTING must exist → verify task names against `build.gradle` / `docs/development/` (Task 3).
- Deleting a branch whose commits are not on `mc/1.20.1` loses work → `git merge-base --is-ancestor` before each delete (Task 5).

---

### Task 1: PR 1 – release branch into `mc/1.20.1`
- [ ] Re-check: `git merge-tree --write-tree origin/mc/1.20.1 origin/release/1.20.1-0.2.9-beta.1` exits 0.
- [ ] `gh pr create --repo Papxx/ae-all-pattern --base mc/1.20.1 --head release/1.20.1-0.2.9-beta.1` with title `Merge 0.2.9-beta.1 (addon support + Mekanism linker) into mc/1.20.1` and a body explaining the tag/branch mismatch.
- [ ] Bind the PR with the ccd_pr tools.

### Task 2: `.gitignore`
**Files:** Modify `.gitignore`
- [ ] Rewrite grouped with `#` headings: Gradle/build, Minecraft run dirs, IDEs, OS files, Python, Logs & crash reports, Local/secret/agent files. Keep every existing rule; add `*.class`, `__pycache__/`, `*.pyc`, `.claude/`, `Thumbs.db`, `desktop.ini`.
- [ ] Verify: `git ls-files -ci --exclude-standard` → empty output.
- [ ] Verify: `git check-ignore AGENTS.md local.properties secrets.properties run/x .claude/x` → all five paths printed.
- [ ] Commit `chore: group and extend .gitignore`.

### Task 3: Contributor scaffolding
**Files:** Create `CONTRIBUTING.md`, `.github/pull_request_template.md`, `.github/ISSUE_TEMPLATE/bug_report.yml`, `.github/ISSUE_TEMPLATE/feature_request.yml`, `.github/ISSUE_TEMPLATE/config.yml`
- [ ] `CONTRIBUTING.md`: branch-per-MC-version model (`main`, `mc/1.20.1`), build/test commands verified against `build.gradle` and `docs/development/`, Conventional Commits, links to `docs/index.md` and `docs/operations/support-template.md`.
- [ ] Bug form fields: MC version (dropdown: 1.20.1 / 1.21.x), mod version, AE2 version, other relevant mods, steps, expected, actual, logs (render: shell). Feature form: problem, proposal, alternatives. `config.yml`: `blank_issues_enabled: false`.
- [ ] PR template: summary, target MC version, test checklist (build, gametests, manual check).
- [ ] Verify: `python -c "import yaml,sys;[yaml.safe_load(open(f,encoding='utf-8')) for f in sys.argv[1:]]" .github/ISSUE_TEMPLATE/*.yml` exits 0 (skip with note if PyYAML missing).
- [ ] Commit `docs: add contributing guide and GitHub templates`.

### Task 4: PR 2
- [ ] Commit spec + plan (`docs: repo cleanup design and plan`).
- [ ] `git push -u origin chore/repo-cleanup`; `gh pr create --base mc/1.20.1` titled `chore: repo cleanup (.gitignore, contributing, templates)`.

### Task 5: Prune branches (after PR 1 merged, with user's OK)
- [ ] `git fetch origin`; for each of `claude/mc1201-addon-support`, `claude/mc1201-mekanism-linker`, `release/1.20.1-0.2.9-beta.1`: `git merge-base --is-ancestor origin/<b> origin/mc/1.20.1` must succeed.
- [ ] `git push origin --delete <b>` for the three; `git fetch --prune`.
