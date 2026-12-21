# Contributing to outdoor-ar-poc

This repository uses a strict Pull Request workflow designed to keep changes small, verifiable, and easy to review.

## Branching

Never commit directly to `main`. Create a short-lived topic branch from `main` using a descriptive prefix:

- `feat/<short-name>` -- New user-facing or AR engine capabilities
- `fix/<short-name>` -- Bug fixes and tracking stability corrections
- `chore/<short-name>` -- Tooling, repository configuration, dependency updates
- `docs/<short-name>` -- Documentation and ADRs
- `refactor/<short-name>` -- Internal restructuring without behavior change
- `test/<short-name>` -- Test coverage additions or test harness improvements

For stacked changes (for example, opening a feature PR while a foundation PR is still under review), branch off the base PR branch and target that base branch in GitHub. Note the stack relationship in the PR summary so reviewers know the merge order.

## Commit Messages and PR Titles

Both commit messages and Pull Request titles must follow [Conventional Commits](https://www.conventionalcommits.org/):

```text
<type>(<optional-scope>): <concise imperative summary>
```

Allowed types: `feat`, `fix`, `chore`, `docs`, `refactor`, `test`, `ci`, `build`, `perf`, `style`, `revert`.

Rules:
- Use lowercase type and imperative mood (`feat(sphere): add yaw nudge gesture`, not `Added yaw nudge`).
- Do not use emojis in commit messages, PR titles, PR descriptions, documentation, or source code.
- Explain *why* a change is needed in the commit body or PR description rather than restating the diff.

## Local Quality Verification

Before pushing or marking a PR ready for review, run the full local check suite matching `.github/workflows/android-ci.yml`:

```bash
./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug
```

`testDebugUnitTest` runs the app's JUnit tests. `:shared:allTests` runs the shared brain's `kotlin.test` tests on the JVM and on Node.js; Gradle downloads Node.js the first time. To run one side only, use `:shared:jvmTest` or `:shared:jsTest`.

For changes to `web/` or `shared/src/jsMain`, also run the web checks matching `.github/workflows/web-ci.yml` (the commands are in [AGENTS.md](AGENTS.md#build-lint-and-test-commands)): build the shared JavaScript library with `./gradlew :shared:jsBrowserProductionLibraryDistribution`, then in `web/` run `npm ci`, `npm run typecheck`, `npm run test:unit`, `npm run build` and `npm run test:e2e`.

Fix all formatting, static analysis, lint, and unit test failures locally before requesting review.

## Pull Request Quality Bar

Every PR must pass automated CI checks (`pr-quality` and `android-ci`, plus `web-ci`, which is not yet a required check), have a CodeRabbit review of its head commit (the `AI review` commit status), and meet the following self-review bar:

- **Focused scope:** One logical change per PR; avoid bundling unrelated refactors with feature work.
- **Complete PR description:** Fill out every applicable section of [.github/PULL_REQUEST_TEMPLATE.md](.github/PULL_REQUEST_TEMPLATE.md) with real verification output.
- **Genuine unit tests:** Pure math, coordinate transforms, triangulation, and tracking state transitions must have deterministic tests covering edge cases, not tautological assertions. Tests for code in the `shared` module use `kotlin.test` in `shared/src/commonTest` and must pass on both the JVM and JS; tests for Android-side code use JUnit in `app/src/test`.
- **Lifecycle and sensor hygiene:** Every camera, ARCore session, OpenGL surface, and `SensorManager` listener must pause and release cleanly with the Android lifecycle.
- **Single-brain state, type-level invariants, and DRY:** Make illegal states unrepresentable with exhaustive sealed state machines and a pure reducer, enforce physical units and coordinate frames via zero-cost value/refined types, and keep shared configuration/landmark data in a single canonical source of truth (see [docs/adr/0004-single-brain-and-type-invariants.md](docs/adr/0004-single-brain-and-type-invariants.md)).
- **No secrets or oversized assets:** Never commit signing keystores, `local.properties`, credentials, or binary files exceeding 5 MB.

## AI Review Gate

CodeRabbit reviews pull requests, configured by [.coderabbit.yaml](.coderabbit.yaml), and the `AI review` commit status, posted by `.github/workflows/ai-review.yml`, is green only once it has reviewed the PR's current head (see [docs/adr/0006-coderabbit-reviews-every-pull-request.md](docs/adr/0006-coderabbit-reviews-every-pull-request.md)).

1. After opening a PR, and after every push to it, comment `@coderabbitai review` on the PR. Below 10 stars CodeRabbit does not review on its own.
2. The status turns green by itself when CodeRabbit's check finishes. Answer or resolve its review threads like anyone else's.
3. If the status is stuck at pending or out of date, judge the PR again: `gh workflow run ai-review.yml -f pr=<number>` (the bare number). If a gate run failed on an API error, `gh run rerun <run-id> --failed`.
4. Dependabot PRs, and PRs that only change files CodeRabbit is told to skip (Gradle wrapper, PNG images, gzipped traces), pass without a review.

The gate's tests run in `pr-quality`; run them locally with `python3 tools/ci/ai_review_gate_test.py`.

## Code Comment Discipline

Write clear, self-explanatory Kotlin with descriptive names and small cohesive functions.

- **Avoid** trivial comments that narrate what the next line of code already says.
- **Put the "why"** in commit messages, PR descriptions, and Architecture Decision Records (ADRs).
- **Reserve inline comments** for genuinely non-obvious constraints: coordinate-system basis conversions, OpenGL ES / EGL surface ordering invariants, ARCore frame/pose quirks, or Pixel 7 hardware limits.

## Architecture Decision Records (ADRs)

Any significant design decision affecting tracking strategy, rendering architecture, dependencies, or repository governance should be recorded as an ADR under `docs/adr/`:

1. Copy the structure of an existing ADR (for example [docs/adr/0001-hybrid-6dof-and-3dof-sky-dome.md](docs/adr/0001-hybrid-6dof-and-3dof-sky-dome.md)).
2. Number sequentially (`NNNN-short-kebab-title.md`).
3. Include **Status**, **Context**, **Decision**, and **Consequences** (both positive and negative trade-offs).
4. Include the ADR in the same PR as the change it governs, or in a dedicated `docs/` PR beforehand.
