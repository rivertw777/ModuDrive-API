---
name: comments
description: Comment rules for ModuDrive. Use whenever adding, changing or reviewing a comment, Javadoc or @DisplayName in any file of the repo (Java, YAML, shell, Python, SQL, Lua, Terraform).
---

# Comment Rules (ModuDrive)

The default is no comment. Write one only when a reader who knows the stack would
otherwise break something or undo a design decision.

## Write only

- **A design decision the code can't show**: why this way, when the obvious way is wrong.
- **A constraint from outside the code**: Postgres, S3, Redis, Spring, a library, another file that must change together.
- **A contract the signature can't show**: what null or an empty result means, what must be called first.

Before writing, try a better name or a test. If deleting the comment loses nothing, delete it.

## Never

- What the code does, or a name in other words.
- Section labels and banners (`// 검증`, `// ===== 조회 =====`). `// given` / `// when` / `// then` in tests are the exception.
- Change history, measurements, spec or issue numbers, commented-out code.
- Tool or agent markers (`ponytail:`, `AI:`).
- Javadoc on every class or method, `@param` / `@return` that repeat the signature.

## Style

- Korean. Identifiers and technical terms stay as they are (`UNIQUE`, `REQUIRES_NEW`).
- One line, two at most. Longer reasoning belongs in `.docs/`.
- Plain statement ending in `~한다` / `~이다`, no period on a single sentence.
- State the reason directly. No `주의:` / `참고:` labels, em dashes, arrows, emoji, or emphasis words (`반드시`, `매우`).
- `@DisplayName` is Korean too, without em dashes or spec and issue numbers.

Two kinds of header may run longer, because they are the file's signature: a script's usage block
(some scripts print it with `sed -n 2,Np "$0"`, so keep the line range in step) and a Lua script's
`KEYS` / `ARGV` / return value.

## Files you must not edit for comments

`db/migration/*.sql` and `db/seed/*.sql`. Flyway checksums them, so changing a comment fails startup on
every database that already applied the file. The rules apply to new migrations only.

## Example

```java
// Bad: 코드를 그대로 읽는다
// 파일을 잠그고 조회한다
File file = findFilePort.lockById(command.getFileId())

// Good: 코드에 없는 이유를 말한다
// 버전을 추가하는 커밋이 먼저 끝나도록 잠근다
File file = findFilePort.lockById(command.getFileId())
```
