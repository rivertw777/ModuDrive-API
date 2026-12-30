---
name: land
description: Take finished work through issue → branch → commit → review → PR → CI → merge into dev. Only when the user types /land.
disable-model-invocation: true
---

# Land (ModuDrive)

Work branches are `feature|fix|refactor|docs/<n>-<slug>` or `chore/<slug>` (`<n>` = issue). Start by where you are:

- **On `dev` with uncommitted work**: `git fetch`, then create the issue from its `.github/ISSUE_TEMPLATE` (in Korean, reuse an open one that covers this work) and `git switch -c <branch> origin/dev`, which carries the changes over. If git refuses because of a conflict → stop and ask. Work that serves more than one purpose → ask whether to split it before creating anything.
- **On `dev` with unpushed commits, or nothing to land, or on `demo`** → stop and tell the user.
- **On a work branch**: go on. No `<n>` in the branch name → take the issue from the commits or the conversation; still unknown → ask.

1. **Commit** this work's files by path (never `git add -A`), in the CONTRIBUTING.md format. Leave unrelated changes alone and name them to the user. Don't push yet.
2. **Review**: run `/code-review high` and `/security-review` on the diff against `origin/dev`. Skip this if only docs, `CLAUDE.md` or `.claude/` changed. Findings → report them and let the user decide for each: fix (commit the fix) or keep. Don't go on until they have answered.
3. **Update**: `git fetch`, then merge `origin/dev` if the branch is behind. Conflict you can't resolve with certainty → stop and ask.
4. **PR**: push, then open a PR to `dev`, or reuse the open one and update its body. Title = commit format. Body in Korean, following `.github/pull_request_template.md` (drop its HTML comments), with this section before `Closes #<n>`:

   ```
   ## 리뷰 결과
   (each finding and the decision: 수정 / 유지 + reason; "이상 없음"; or "코드 변경 없음, 생략")
   ```

5. **CI**: wait for the `check` job (`.github/workflows/ci.yml`) with `gh pr checks <pr> --watch --fail-fast`. "No checks reported" right after the push means it hasn't started: retry for up to 2 minutes, then stop and tell the user. Failed → read `gh run view <run> --log-failed`, report the cause and stop.
6. **Merge**: if another open PR is based on this branch, retarget it to `dev` first. Then `gh pr merge <pr> --merge --delete-branch` (merge commit, not squash) and `git switch dev && git pull --ff-only`.
7. **Clean up**: make sure the merged work branch is gone both locally and on origin, then `git fetch --prune`. Delete what `--delete-branch` left behind with `git branch -d <branch>` (never `-D`: a refusal means unmerged commits, so stop and tell the user) and `git push origin --delete <branch>`. Only this work's branch, never `dev`, `demo` or another branch.
8. **Report** the PR link, that the issue closed and that the branch was deleted. Merging to `dev` doesn't deploy; never touch `demo` from here.

Never merge without a passing `check`, or with an undecided finding.
