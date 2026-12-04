# CI and Git Hooks

## GitHub Actions

Workflow: [`.github/workflows/android-ci.yml`](../../.github/workflows/android-ci.yml)

It runs on every push, every pull request, and manual dispatch. The job uses
JDK 17, Android SDK API 36 with build-tools 36.1.0, Gradle caching, and runs:

```text
:app:testDebugUnitTest
:app:lintDebug
:app:assembleDebug
```

The debug APK, unit-test reports, and lint report are uploaded as workflow
artifacts when available.

`gradle.properties` contains a Windows-local `org.gradle.java.home` entry for
the developer machine. CI overrides it with
`-Dorg.gradle.java.home="$JAVA_HOME"` so the runner uses its managed JDK 17.

## Local Git hooks

Hooks live in `.githooks/` and are enabled per clone with:

```bash
./scripts/install-git-hooks.sh
```

That sets `core.hooksPath=.githooks` for the repository.

| Hook | What it does |
|---|---|
| `pre-commit` | Checks staged whitespace, blocks `.env`/`local.properties`/keystore files, and runs `:app:testDebugUnitTest` when app source or build files are staged. Docs-only commits skip Gradle. |
| `commit-msg` | Enforces Conventional Commits (`feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore`) and a 72-character subject limit. Merge, revert, fixup, and squash commits are allowed. |
| `pre-push` | Runs `:app:testDebugUnitTest` and `:app:assembleDebug` before any push. |

Emergency bypass commands exist (`git commit --no-verify`,
`git push --no-verify`), but should not be the normal workflow. CI remains the
authoritative remote check.

GitHub Actions cannot install client-side hooks on a developer machine. The
workflow provides the remote enforcement and the hooks provide fast local
feedback.
