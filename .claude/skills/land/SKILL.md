---
name: land
description: Review finished work on its branch, then take it through PR → CI → merge into dev. Only when the user types /land.
disable-model-invocation: true
---

# Land (ModuDrive-API)

Run on a work branch (`feature|fix|refactor|docs/<n>-<slug>` or `chore/<slug>`, `<n>` = issue). On `dev`, `demo` or `prod` → stop and tell the user. No `<n>` in the branch name → take the issue from the commits or the conversation; still unknown → ask.

1. **Commit** this work's files by path (never `git add -A`), in the CONTRIBUTING.md format. Leave unrelated changes alone and name them to the user. Don't push yet.
2. **Review**: run `/code-review high` and `/security-review` on the diff against `origin/dev`. Skip this if only docs, `CLAUDE.md` or `.claude/` changed. Findings → report them and let the user decide for each: fix (commit the fix) or keep. Don't go on until they have answered.
3. **Update**: `git fetch`, then merge `origin/dev` if the branch is behind. Conflict you can't resolve with certainty → stop and ask.
4. **PR**: push, then open a PR to `dev`, or reuse the open one and update its body. Title = commit format. Body in Korean:

   ```
   ## 변경 사항
   - ...

   ## 배포 순서
   (only if services, WEB or Terraform must go out in a certain order)

   ## 리뷰 결과
   (each finding and the decision: 수정 / 유지 + reason; "이상 없음"; or "코드 변경 없음, 생략")

   Closes #<n>
   ```

5. **CI**: wait for the `check` job (`.github/workflows/ci.yml`) with `gh pr checks <pr> --watch --fail-fast`. "No checks reported" right after the push means it hasn't started: retry for up to 2 minutes, then stop and tell the user. Failed → read `gh run view <run> --log-failed`, report the cause and stop.
6. **Merge**: if another open PR is based on this branch, retarget it to `dev` first. Then `gh pr merge <pr> --merge --delete-branch` (merge commit, not squash) and `git switch dev && git pull --ff-only`.
7. **Report** the PR link and that the issue closed. Merging to `dev` doesn't deploy; never touch `demo` or `prod` from here.

Never merge without a passing `check`, or with an undecided finding.
