# ADR 0006: An Agent Reviews Every Pull Request, by Shared Rules

- **Status:** Accepted; rewritten on 2026-12-23, when the shared rules replaced CodeRabbit and this repository's own gate
- **Date:** 2026-12-18

## Context

Nobody but the owner could review a pull request here, and an author cannot approve their own. CodeRabbit became the reviewer,
with a gate of our own that waited for it. Its free tier allows about one review an hour, and the gate had been copied into
three repositories, each with its own fixes.

## Decision

- The review, the gate and the `pr-quality` checks come from
  [semel-scriptum-ubique-valet](https://github.com/dewijones92/semel-scriptum-ubique-valet). Its README is the one description
  of them. This repository holds only what calls it: the two workflow files, the evidence step in `android-ci` and `web-ci`,
  and the switch `.github/evidence.json`.
- `review-pr <number>` starts a separate agent that reads the change and posts a typed review. The required `AI review` status
  passes when the latest commit has one and nothing that blocks is open.
- CodeRabbit may still review. Nothing waits for it.
- `.github/evidence.json` switches on the evidence check: a pull request claims what is true now, `android-ci` and `web-ci`
  keep the test results and pictures that show it, and the reviewer judges each claim. A claim that is not proven blocks. A
  small change says `No evidence needed: <reason>`.
- Emojis are welcome everywhere, as in the owner's other repositories.

## Consequences

- A change to the rules is made once, there, and applies here on the next pull request.
- The gate that lived in `tools/ci/`, its tests and its accepted races are in this file's history.
