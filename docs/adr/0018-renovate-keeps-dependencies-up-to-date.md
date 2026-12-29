# ADR 0018: Renovate Keeps Dependencies Up to Date

- **Status:** Accepted
- **Date:** 2026-12-26 (recorded in `main` 2026-12-29)

## Context

Dependabot opened one pull request for each update and merged none. Fifteen were waiting. The owner's other public repositories
use Renovate with shared settings, where a small update merges by itself once every check is green.

## Decision

- `renovate.json` takes the shared settings from
  [semel-scriptum-ubique-valet](https://github.com/dewijones92/semel-scriptum-ubique-valet), and `.github/dependabot.yml` is gone
  (switched in PR #48).
- Patch and minor updates merge by themselves when every check is green. Major ones wait for a person.
- These always wait for a person, however small the update:
  - ARCore and CameraX, because no CI proves tracking or the camera on a real phone ([ADR 0014](0014-testing-pyramid.md)).
  - The 8th Wall engine, which is pinned for its licence and for privacy
    ([ADR 0015](0015-walk-around-on-iphone-with-8th-wall.md)).
  - Kotlin and the Android Gradle plugin, because they must fit each other and Gradle.
- GitHub's vulnerability alerts stay on. Renovate starts its security updates from them.

## Alternatives considered

- **Keep Dependabot:** nothing to set up, but every small update needs a person, and the rules here differ from the other repositories.
- **Merge nothing by itself:** safest, but updates pile up again.

## Consequences

- A merge to `main` publishes the website and the preview APK, so a small update can reach people without anybody looking. The
  testing pyramid is what protects them.
- The Renovate app must be allowed to see this repository, in the owner's GitHub settings. Without that, nothing is updated.
