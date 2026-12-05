---
name: comments
description: Comment rules for ModuDrive. Use whenever adding, changing or reviewing a comment, Javadoc or @DisplayName in any file of the repo (Java, YAML, shell, Python, SQL, Lua, Terraform).
---

# Comment Rules (ModuDrive)

The code says what it does. A comment says only what the code can't: why it is this way,
or what breaks if it changes. Most code needs none.

## Language

Comments and Javadoc are English in every file type. Korean belongs only in user-facing text
(API error messages, mail templates, alert `summary`/`title`, `echo` output for people) and in
`@DisplayName` (see the `test-writing` skill). Log messages: see the `logging` skill.

## Write a comment only when

- **The reason isn't visible**: a lock order that prevents a deadlock, a value tied to another
  setting (`Below the callers' Feign read timeout (10s)`), a constraint from outside the code
  (Postgres, S3, Redis, Spring behaviour).
- **The obvious change would be a bug**: `// Not @Transactional, so no DB connection is held across member-service calls.`
- **A value is tied to another file**: name the other file so both change together
  (`# Same list as .infra/monitoring/otel-collector.yaml, so add a new metric to both.`).

Don't comment:

- What the next line does, or what a well-named method, field or class already says.
- A port method, DTO field, enum constant or getter whose name is the whole story.
- `// given` / `// when` / `// then` outside tests. In tests, use them only to separate the three phases.

## Length

- Inline comment: 1 line, 2 at most.
- Javadoc on a class or method: 1–3 lines. If it needs a paragraph, the design belongs in `.docs/spec`, not the code.
- File header in config/scripts: 1–2 lines on what the file is for, or none. A script's usage block
  (`#   scenario.sh up : ...`) is exempt: it is the script's documentation.
- Lua script headers list `KEYS`/`ARGV` and the return value: keep them, they are the script's signature.

## Never in a comment

| Don't | Instead |
|-------|---------|
| Spec or issue numbers: `(spec 006 2-5-1)`, `(#303)`, `Issue #310:` | Nothing. The PR and spec link to code, not the other way round. |
| History: `before V2`, `no longer`, `used to`, `since the move to KST` | The current behaviour only. History lives in git. |
| Measurements: `took ~17s on S3`, `130s for 10k files`, `HEAD 0.24s vs list` | The rule the number led to (`Longer than the default 10s under concurrent commits`). Numbers go in `.docs/perf-test`. |
| Other products as justification: `Google Drive style`, `like Envoy's x-envoy-overloaded` | The actual reason. |
| Em dashes (`—`) | A comma, a period, or two sentences. Applies to `@DisplayName` too. |
| A label and a colon: `Upsert: two commits...`, `No-op: ...`, `Best-effort: ...` | One ordinary sentence: `Upsert, because two commits...`. The clipped label style reads as generated. |
| Tool or agent markers: `ponytail:`, `TODO(claude)`, `AI:` | Nothing. |
| Restating the name: `/** Finds the file by id. */` on `findById` | Delete it. |
| `{@link}` lists of every caller or related class | Name one class only if the reader must open it. |
| Environment tours: `locally X, on demo Y, on prod Z` | Only the part that changes how the code must be written. |

## Style

- Plain sentences, present tense, ending with a period (log messages are the exception: no period).
- Lead with the point. `// Upsert, because two commits of the same new block can both find it missing.`
- Write whole sentences, not notation: no `Blank = real S3.`, no arrows (`→`), no `A vs B` shorthand.
- Prefer naming the constraint over describing the mechanism.
- No decorative banners (`// ===== Helpers =====`), no ASCII art, no commented-out code.

## Files you must not edit for comments

- `db/migration/*.sql` and `db/seed/*.sql`: Flyway checksums them. Changing a comment fails
  startup on every database that already applied the file (`Migration checksum mismatch`).
  Fix it in a new migration, or leave it.

## Examples

```java
// Bad
/** The commit of spec 001 2-3: the client sends a file's blocklist and where it goes, gets back the
 * blocks the server doesn't have yet — ... (2-4-3) */

// Good
/**
 * The client sends blocklists, gets back the blocks the server lacks, uploads them and commits again.
 * A {@code needBlocks} answer changes nothing, so re-asking is also how an interrupted upload resumes.
 */
```

```yaml
# Bad
# Spec 006 2-4-3: one circuit per S3 path. A call is slow past 3s — far past a HEAD's tens of ms (perf-test 001).

# Good
# One circuit per S3 path. A 404 or 412 doesn't count as a failure.
```

```java
// Bad
// No-op: the record rolls back with the caller's failed transaction.

// Good
// Does nothing, because the record rolls back with the caller's failed transaction.
```

```java
// Bad
@DisplayName("같은 이벤트는 한 쪽만 선점한다 — 읽고 나서 쓰는 게 아니라 SETNX 한 번이다")

// Good
@DisplayName("같은 이벤트는 한 쪽만 선점한다: 읽고 나서 쓰는 게 아니라 SETNX 한 번이다")
```
