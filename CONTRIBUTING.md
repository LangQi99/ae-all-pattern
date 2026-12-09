# Contributing

Thanks for helping out! This page covers the essentials; the detailed
developer documentation lives in [`docs/`](docs/index.md).

## Branches

| Branch       | Minecraft | Loader   |
|--------------|-----------|----------|
| `main`       | 1.21.1    | NeoForge |
| `mc/1.20.1`  | 1.20.1    | Forge    |

- Branch off the version branch you are targeting and open the PR against it.
- Changes are implemented on `main` first and then ported; see
  [dual-version development](docs/development/dual-version-development.md)
  and [git and multi-version](docs/development/git-and-multiversion.md).
- Keep one topic per branch (`fix/...`, `feat/...`, `docs/...`, `chore/...`).

## Building and testing

Requires the JDK listed in [environment setup](docs/development/environment-setup.md).

```bash
./gradlew test                 # unit tests, no game launch
./gradlew runGameTestServer    # GameTests
./gradlew runClient            # dev client
./gradlew clean check build    # full verification, same as CI
```

Optional runtime dependencies can be toggled, e.g.
`./gradlew -Pruntime_jei=true -Pruntime_mekanism=true runClient`.
More tasks: [project startup](docs/development/project-startup.md).

## Commits and pull requests

- Use [Conventional Commits](https://www.conventionalcommits.org/):
  `feat:`, `fix:`, `docs:`, `chore:`, `refactor:`, `test:` — add the version
  scope when relevant, e.g. `fix(1.20.1): ...`.
- Keep features, version bumps and release metadata in separate commits.
- Run `git diff --check` before committing; never commit run directories,
  worlds, logs, downloaded JARs or local config.
- Fill in the pull request template and make sure CI is green.

## Reporting bugs

Use the issue templates. Include the full mod list and `logs/latest.log`
(or the crash report) — see the [support template](docs/operations/support-template.md).
