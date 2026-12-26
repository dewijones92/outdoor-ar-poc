# ADR 0003: PR-Only Workflow and Automated Quality Gates

- **Status:** Accepted; extended by [ADR 0006](0006-coderabbit-reviews-every-pull-request.md), which adds the `AI review` commit status as a third required check and takes the `pr-quality` checks from the shared rules, and by [ADR 0014](0014-testing-pyramid.md), which splits `android-ci` and `web-ci` into parts
- **Date:** 2026-12-15

## Context

Even for a solo-owned proof-of-concept repository with AI-assisted development, direct commits to `main` erode change traceability, allow accidental commits of signing secrets or large media files, and make regressions harder to bisect. At the same time, overly rigid enterprise branch rules (such as requiring third-party human approvals on a solo repository) create artificial merge friction.

## Decision

Enforce a **PR-only workflow** on `main` using GitHub Repository Rulesets and two GitHub Actions workflows:

1. **Repository Ruleset on `main`:**
   - Require Pull Requests before merging (`required_approving_review_count: 0` so the solo maintainer can merge once checks are green).
   - Leave review threads to the `AI review` gate, which blocks while one that a person started is open.
   - Block force pushes and branch deletion on `main`.
   - Require passing status checks: `pr-quality / pr-quality`, `android-ci` and `web-ci`.
   - Enable `delete_branch_on_merge` and squash merging with PR title/body as commit message.
2. **PR Quality Workflow (`.github/workflows/pr-quality.yml`):**
   - Validates Conventional Commit PR title and non-empty PR description.
   - Rejects tracked files larger than 5 MB and common keystore/secret/local config patterns.
   - Validates YAML syntax and relative Markdown links.
3. **Android CI Workflow (`.github/workflows/android-ci.yml`):**
   - Runs on every Pull Request (including stacked PRs targeting non-`main` branches) and pushes to `main`.
   - Uses JDK 21 (`temurin`) and Gradle caching to execute `ktlintCheck`, `detekt`, `testDebugUnitTest`, `lintDebug`, and `assembleDebug`, uploading the debug APK and reports as workflow artifacts.

## Consequences

### Positive
- Every change to `main` has an auditable PR description, verification evidence, and green CI status.
- Solo owner can merge smoothly without bypassing rulesets.
- Stacked PRs (such as feature PRs built atop a foundation PR) receive full automated feedback before retargeting `main`.

### Negative / Trade-offs
- Minor overhead to create a branch and PR even for small documentation or configuration updates.
- Required check names (`pr-quality / pr-quality`, `android-ci`, `web-ci`) must remain synchronized with workflow job names.
