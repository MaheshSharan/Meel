# Notes for AI agents

Build commands, variants and module layout are in [CONTRIBUTING.md](CONTRIBUTING.md).

## CI

The workflows are split for speed. Before, one job ran everything and a pull request took about 30 minutes.

| Workflow | What it does |
|---|---|
| `.github/workflows/ci.yml` | `test`, `lint` and one `release` job per store (`Github`, `Play`, `Foss`) run in parallel. `version` checks the release notes, `secrets` runs gitleaks |
| `.github/workflows/release.yml` | on a `v*` tag, builds the GitHub APK and the Play bundle, then signs and publishes |
| `.github/workflows/pages.yml` | publishes `docs/` to GitHub Pages, only when `docs/` or the workflow changes |

Keep these as they are unless there is a reason to change them:

- `build` is the one result to require on `main`. A new job must be added to its `needs`.
- `changes` skips `test`, `lint` and `release` when only `docs/` or root `.md` files changed. Do not replace it with `paths-ignore`, which would leave a required check waiting.
- There is no `assembleDebug` in CI on purpose: tests and lint compile the debug code, and the release jobs cover packaging.
- All three release builds run on pull requests, because R8 can break one store's build only.
- Pages is deployed by `pages.yml`, so the repository's Pages source must be "GitHub Actions".
- Actions are pinned to commit hashes.
- Release builds use no Gradle cache.
