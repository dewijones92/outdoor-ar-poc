# ADR 0006: CodeRabbit Reviews Every Pull Request, and `AI review` Gates the Merge

- **Status:** Accepted
- **Date:** 2026-12-18

## Context

[ADR 0003](0003-pr-only-quality-gates.md) gates `main` on two automated checks, `pr-quality` and `android-ci`, with no approving review, because the repository has one owner. Those checks catch formatting, static analysis, unit test and build failures, but nothing reads a change for broken AR invariants, missing tests, or docs and ADRs that no longer match the code.

CodeRabbit is free for public repositories and is already used as a review gate on the owner's other repositories. Two details shape how it can gate a merge:

- CodeRabbit's own check run, `CodeRabbit`, concludes `skipped` when it does not review, and GitHub counts a skipped required check as passed, so requiring that check would gate nothing.
- Under 10 stars CodeRabbit does not review by itself. Its comment says auto reviews are off, and someone has to ask with `@coderabbitai review`.

## Decision

1. **CodeRabbit reviews every pull request**, configured by `.coderabbit.yaml`: the `chill` profile, no poem, drafts included, stacked PRs included (`base_branches: [".*"]`), a review that stops on an error not reported as failed (`fail_commit_status: false`: CodeRabbit's check ends neutral and its commit status successful, with the error in the description; this gate does not count either of those as a review), and path instructions that point it at the invariants in [AGENTS.md](../../AGENTS.md), [ADR 0004](0004-single-brain-and-type-invariants.md) and [ADR 0005](0005-compass-once-for-north-never-for-tracking.md). Linters CI already runs (detekt) are off in CodeRabbit; actionlint, zizmor, gitleaks, shellcheck, ruff and yamllint are on. `CLAUDE.md`, `AGENTS.md` and `CONTRIBUTING.md` are its code guidelines.
2. **A commit status named `AI review` says CodeRabbit has reviewed the PR's current head.** `.github/workflows/ai-review.yml` runs `tools/ci/ai_review_gate.py`, which posts the status on the head commit:
   - **success** when CodeRabbit's check run on the head (app `coderabbitai`) concluded `success` with "Review completed" in its summary, or when a review by `coderabbitai[bot]` on the head carries CodeRabbit's full-review markers (a chat reply stamped with the head does not count);
   - **pending** while a CodeRabbit check run on the head is still going, for at most 30 minutes from its start; an older unfinished run is taken as abandoned;
   - **failure** otherwise, with the description "CodeRabbit has not reviewed <sha>: comment @coderabbitai review on the PR". A review of an older commit does not count, so every push needs a new review;
   - **success** for a Dependabot PR, which CodeRabbit is told to skip, but only when `dependabot[bot]` opened it and wrote every commit on it, and the commits read end at the head;
   - **success** when every changed file matches a `!` entry of `reviews.path_filters` (Gradle wrapper, PNG images, gzipped traces), because CodeRabbit then says "No files to review" and posts nothing. The filters are read from `.coderabbit.yaml` at the PR's base commit, so a PR cannot widen its own exclusions, and a renamed file must be excluded under both its new and its previous path;
   - **no exemption** while another open PR has the same head commit: the status belongs to the commit, so an exemption judged on one PR's diff would also turn the other PR green. Such a PR needs a real CodeRabbit review. The open PRs on the head are listed again just before an exemption's success is posted, and the exemption is withdrawn if one has appeared;
   - **pending first:** every run posts pending ("Judging whether CodeRabbit has reviewed <sha>") on the head before judging. When the event names the head (`pull_request`, `pull_request_review`, or a CodeRabbit `check_run` that lists the PR) this happens before any read; for a dispatch, or a CodeRabbit check that names no PR, it happens just after the PR is read, so a failure of that first read leaves the previous status. After pending is up, a run that fails part-way, or hits an API error, leaves pending rather than an earlier success. If the posting of pending itself fails, the job fails and the previous status stays. If the PR has left the head the event named, its current head gets pending straight after the PR is read, before anything else, so a failed peer lookup cannot leave an earlier success there. The open PRs still on the event's head are then judged again, so a late event cannot strand them at pending. That judgement, made on another PR's run, never posts an exemption (only a review's success, pending or failure), because a peer that retargets after its final read could otherwise get a stale exemption over its own run's failure; its own runs, or a dispatch, post the exemption;
   - **judged again** when the PR's head or base moved while the gate was reading it: no verdict is posted for what was read, and the PR is judged again, up to three attempts in all. A base can move without any event this workflow hears, so this retry, not a later event, is what settles it. A PR still moving after three attempts keeps its pending until `gh workflow run ai-review.yml -f pr=<number>`.
3. **The status is posted by a job named "Set the AI review status", not "AI review".** A job named `AI review` would put its own green check on the head and satisfy the rule whatever the status said. The context is declared once, as the workflow's `env: COMMIT_STATUS_CONTEXT`.
4. **The gate re-judges itself.** It runs on `pull_request` (including `edited`, so retargeting a PR judges its files against the new base; a title or description edit re-posts the same answer), `pull_request_review`, CodeRabbit's own `check_run` (created and completed), and `workflow_dispatch` with a PR number, so the status turns green on its own when CodeRabbit finishes.
5. **The ruleset requires `AI review`** alongside `pr-quality` and `android-ci`, once the CodeRabbit app is installed on the repository. The owner changes the ruleset; no agent does.
6. **The gate is tested.** `tools/ci/ai_review_gate_test.py` runs in `pr-quality` against a fake `gh` and checks every rule above.

### How to use it

- After opening a PR, and after every push to it, comment `@coderabbitai review` (or tick "Trigger review" in CodeRabbit's comment). Answer or resolve its review threads like anyone's: the ruleset requires threads resolved.
- If `AI review` is stuck at pending or out of date, judge the PR again with `gh workflow run ai-review.yml -f pr=<number>`, giving the bare number. An abandoned CodeRabbit run sends no event, and the run that posted pending did not fail, so `gh run rerun --failed` finds nothing to re-run. If a gate run failed on an API error, `gh run rerun <run-id> --failed`.

## Consequences

### Positive
- Every change to `main` has had an independent review of its final commit, aimed at this repository's AR invariants, privacy rules and ADRs.
- The gate's rules are code with tests, and every decision is logged with its inputs (`dewidebug ai-review:` lines in the job log).

### Negative / Trade-offs
- On the free tier under 10 stars CodeRabbit is rate-limited (about one review an hour on a peer repository), so a finding, its fix and the re-review can take two hours or more. Batch fixes into one push before asking again.
- If CodeRabbit is down or out of quota, nothing merges until it returns or the owner temporarily removes `AI review` from the ruleset.
- A fork PR's token cannot post statuses, so a fork PR gets no `AI review` status and cannot pass without the owner relaxing the ruleset. Acceptable for a repository with no outside contributors.
- On `pull_request` the PR's own copy of the gate script runs, so the gate is a process guard for a one-owner repository, not a security boundary.
- A posted status has no expiry and names no base. A retarget re-runs the gate through `edited`, but a later change to the base branch's `path_filters` does not re-judge PRs already exempted under the old ones. Accepted for a one-owner repository: a change to the filters is itself a reviewed PR, and `gh workflow run ai-review.yml -f pr=<number>` re-judges any PR.
- Because the status belongs to a commit, a second PR opened on a head that already has an exemption's success shows that success until its own gate run, seconds later, posts pending and then failure for both PRs. A per-PR check run that could never inherit another PR's result was not adopted: for a single-maintainer repository, pending-at-start plus the shared-head rule is an accepted trade-off.
- Runs for different PRs on the same commit are not serialised. The peer re-check just before posting leaves only the moment between that read and the post. A peer's own run is not guaranteed to overwrite an exemption's success that lands after the final peer check, so that success can stay until another event; `gh workflow run ai-review.yml -f pr=<number>` for the peer restores the right status. Peer recovery fails closed but is not complete: a peer left pending on the event's head stays pending if it moves between its first and final reads, if a later read fails, or if a PR the same run already judged is made pending again by another PR's stale event, and a peer that only an exemption would pass shows failure until its own next run; `gh workflow run ai-review.yml -f pr=<number>` for that peer settles it. Also accepted: a PR retargeted and retargeted back within a single run's reads could be judged on the in-between diff, but each retarget queues a run for the same PR behind this one, and the last of those judges the final state. When a CodeRabbit check names no PR, its run is grouped by commit rather than PR number, so it can overlap a PR's own run; the PR's next event, or a dispatch, re-judges it.
- The required context `AI review` must stay in step with `COMMIT_STATUS_CONTEXT` in `ai-review.yml`.
