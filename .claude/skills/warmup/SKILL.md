---
name: warmup
description: JVM startup warmup rules for ModuDrive services: where a warmup runner lives, what it may call, which data it may touch, how it treats other services being down, and how to test it. Use whenever adding or changing a class under any adapter/in/warmup (gateway: warmup/), the common:infrastructure:warmup module, a modudrive.warmup.* setting, or a new endpoint on a hot user path that the warmup should cover.
---

# Warmup Rules (ModuDrive)

A new task's first requests pay for class loading and lazy setup in the web layer, Jackson, validation,
Hibernate, the HTTP clients and the connection pools. Each service's warmup runner sends those requests to
itself before readiness turns ready; Spring Boot keeps readiness down until every `ApplicationRunner`
returns, and the ECS health check reads readiness, so no user request reaches a task that is still warming.

## Shape

```java
@Warmup
class NotificationWarmupRunner extends WarmupRunner {

    @Autowired
    NotificationWarmupRunner(Environment environment, @Value("${modudrive.warmup.member-id:#{null}}") UUID memberId) {
        this(restClientBuilder(), environment, memberId, NO_RETRY);
    }

    // For tests: a MockRestServiceServer-bound builder and RetryPolicy.withMaxRetries(0).
    NotificationWarmupRunner(RestClient.Builder builder, Environment environment, UUID memberId, RetryPolicy retry) {
        super(retry);
        ...
    }

    @Override
    protected void warmUp() {
        RestClient self = self(restClientBuilder, environment);
        for (int i = 0; i < ROUNDS; i++) {
            self.get().uri("/api/v1/notifications").header("X_USER_ID", memberId.toString())
                    .retrieve().toBodilessEntity();
        }
    }
}
```

- One runner per service, in `adapter/in/warmup/<Service>WarmupRunner` (gateway: `warmup/`). It is an inbound
  adapter: it drives the service through its own HTTP endpoints, like any other caller.
- `@Warmup` registers it and lets `modudrive.warmup.enabled=false` turn it off, which is how a cold start is
  measured on the same image. Don't add `@Component` or `@ConditionalOnProperty` yourself.
- `WarmupRunner` (`common:infrastructure:warmup`) owns the timing, the retry, the log lines and the rule that a
  failed warmup never fails startup. `warmUp()` is one pass: throw to stop it, and the whole pass runs again.
- mail-service has no runner: it only consumes SQS, so nobody waits on its first message.

## What to call

- **Its own endpoints over HTTP** (`self(...)`), not service methods. A direct call skips the controller,
  Jackson, `@Valid` and the filters, which is where much of the first-request cost is.
- **The path real users take, including success.** A rejection (unknown email, missing id) warms only the
  failure branch. If the endpoint matters, also make it succeed on the warmup account.
- **Hot user paths only**: login, listing, upload, open, download and the like. Each new call adds startup
  time; check the gain with the toggle before keeping it.
- `ROUNDS` (10) is for class loading and lazy setup, not JIT. Don't raise it to chase C2 compilation.

## What data it may touch

- **Never a real user's data.** Use the warmup account (`modudrive.warmup.member-id`, and from SSM
  `modudrive.warmup.email` / `password` / `device-id`), or ids and addresses that can't exist
  (`UUID.randomUUID()`, `@modudrive.invalid`).
- **Writes go only to the warmup account, and are undone in the same pass** (`finally`). Anything a failed pass
  can leave behind needs a way out: an expiry that already exists (uncommitted blocks, the trash), or removal
  at the next start, matched on the exact names the runner gives (`(renamed-)?warmup-<uuid>.txt`) and only once
  older than a pass, since other tasks of the same service may be warming at the same time.
- **No side effects in other services or for other people**: no share invites, mail or notifications. Pick a
  call that goes through the same code and is refused (sharing with the account itself), or skip it.
- Secrets stay in SSM: `aws_ssm_parameter.warmup` in `.infra/secrets.tf`, passed per service in `.infra/ecs.tf`.
  Terraform creates them as `set-by-hand`; `isSet(...)` treats that as unset, and the runner skips that part.
- Counters keyed by an address (login attempts) need a fresh unknown address per call, or restarts lock it out.

## When other services are down

Calls that reach another service (auth to member, file to storage, the gateway to everything) are fine when
they only read, or write to the warmup account. The warmup must not depend on that service being up:

- `send(...)` accepts a 4xx and throws on a 5xx, so a missing service stops the pass at its first call and the
  circuit breaker counts one failure, not a burst. Use `send` for every call that may be refused.
- A call that **must** succeed (the account's own login) uses `retrieve().toBodilessEntity()` without the 4xx
  pass, so a wrong secret shows up as `JVM warmup failed` instead of quietly warming the wrong path.
- A runner that calls other services passes `RETRY`, which runs a failed pass again (3 times, 3 s apart) and
  covers another service swapping tasks during a deploy. One that calls only itself passes `NO_RETRY`: its
  failure (a wrong secret, a broken endpoint) would repeat and only hold readiness back. When everything starts
  at once some passes still fail; startup goes on and that is accepted.
- No cycles. If service A's warmup calls B and B calls back into A, A's task isn't ready yet and the call
  fails. Call A's own endpoint that B would have called instead (file calls its `/internal/files/...` itself).

## Tests

- One test class per runner, next to the other adapter tests. `MockRestServiceServer.bindTo(builder)
  .ignoreExpectOrder(true)`, `MockEnvironment` with `local.server.port`, `RetryPolicy.withMaxRetries(0)`.
- Cover: every call happens `ROUNDS` times (or `UPLOADS`), a 5xx stops the pass without throwing, parts that
  need the account or a secret are skipped when it is unset or the placeholder, and anything written is undone.
- Retry, never failing startup, the `@Warmup` toggle, `send` and `isSet` are tested once in `WarmupRunnerTest`.
  Don't test them again per runner.

## Checking it on a running task

- Logs: `JVM warmup finished in {}ms` (INFO) or `JVM warmup failed` (WARN, with the cause).
- `/actuator/health` answers 503 while warming and 200 after.
- Warmup requests show up in the HTTP metrics of the first minutes after a deploy, `_max` included.
