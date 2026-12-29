---
name: logging
description: Logging rules for ModuDrive services — when to log at all, which level (ERROR/WARN/INFO/DEBUG), what must never be logged (PII, secrets, 4xx business exceptions), and message format. Use whenever adding or changing a log call (`@Slf4j`, `log.*`) under any services/* or common/* module, or when writing a catch block, scheduled job, or SQS consumer.
---

# Logging Rules (ModuDrive)

Summary of `.docs/spec/007-logging-spec.md`, the source of truth. Change that first.

## Log only where an exception stops

Most code logs nothing: `GlobalExceptionHandler`, the SQS error handler and the Resilience4j event configs
already log each failure once. So:

- **Don't** log and rethrow.
- **Don't** log a `BusinessException`, including security rejections (wrong password, lockout). It's a normal 4xx.
- **Don't** log in `domain/`.
- **Do** log where you catch and *swallow*: scheduled jobs, best-effort side work, outbox loops.

## Levels

| Level | Meaning |
|-------|---------|
| ERROR | A person must look. Lost or stuck work, no automatic recovery |
| WARN | Something went wrong but it recovered, will retry, or a metric alert already fires |
| INFO | Rare state changes. Never per request or message |
| DEBUG | Per-request or per-message detail. Never on in demo |

A failure that repeats per request while a dependency is down is WARN or DEBUG, never ERROR.

## Never log

- **PII**: email, name, phone, IP. Log the id (`memberId`, `fileId`) instead.
- **Secrets**: passwords, session ids, verification codes, share-link keys, presigned URLs, tokens, query strings.
- Request/response bodies or whole event payloads.

`userId`, `traceId` and `spanId` are on every line already. Don't put them in the message.

## Format

```java
log.error("Failed to purge trash root fileId={} namespaceId={}", root.getId(), root.getNamespaceId(), e);
```

- English, one sentence, no trailing period, no `[Tag]` prefix.
- Context as `{}` placeholders, never string concatenation. Write `key={}` when the sentence alone doesn't say what the value is.
- The exception goes **last, as its own argument**, so the stack trace is kept. Only a WARN that repeats per request
  while a dependency is down uses `e.toString()`.
- `@Slf4j` on the class; no hand-written `LoggerFactory`, no logger in an interface.
