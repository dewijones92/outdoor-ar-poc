# CLAUDE.md

Read [AGENTS.md](AGENTS.md) and [CONTRIBUTING.md](CONTRIBUTING.md) in full before making changes in this repository.

Key non-negotiable rules:
- Never commit or push directly to `main`; all changes go through Pull Requests.
- Use Conventional Commits for all commits and PR titles.
- No emojis in commits, PR titles/descriptions, docs, or source code.
- No trivial or narrating code comments; put the "why" in commits, PR descriptions, and ADRs.
- Run `./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug` before pushing any Android or shared code change.
- Keep the pure brain in the Kotlin Multiplatform `shared` module free of Android and `java.*` APIs (see AGENTS.md, invariant 10).
- Preserve all AR domain invariants documented in [AGENTS.md](AGENTS.md) (EGL alpha translucency over CameraX `COMPATIBLE`, `TYPE_GAME_ROTATION_VECTOR` lifecycle safety, no `InstantPlacement` snaps, on-device privacy).
