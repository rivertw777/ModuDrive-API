---
name: hexagonal-architecture
description: Layer rules, naming, and dependency direction for ModuDrive's hexagonal (ports & adapters) services. Use whenever creating or modifying a domain model, command, use case, port, service, controller, or adapter under any services/*/src/main/java module.
---

# Hexagonal Architecture Conventions (ModuDrive)

Rules only; for an example, read a neighboring class in the same service.
`gateway-service` has no domain/application layer, so only the adapter and config rules apply there.

## Hard rules

Breaking any of these is a bug, not a style issue. Each service's `HexagonalArchitectureTest` enforces 1, 2,
the JPA entity half of 4, that commands extend `SelfValidating`, that services don't inject use cases, that no out
port takes two raw UUIDs, and the Spring packages `application` may use.

1. `adapter` → `application` → `domain`, never the other way. `application` doesn't use `config` or
   `common:api` DTOs either, and `adapter/in` and `port/in` don't use `port/out`. A type both sides need goes in
   `domain/vo` (`MemberSummary`).
2. `domain/` has no Spring, JPA, Jackson or logging. Lombok is fine.
3. A decision the model's own state can answer lives in the model (`File.canMoveTo`). One that needs a port lives in
   the service. Controllers bind and delegate; adapters translate.
4. Controllers never accept or return a domain model, and JPA entities never leave `adapter/out/persistence`.
5. Failures throw `BusinessException(<Domain>ExceptionCase.X)`. Never build `ApiResponse.error(...)` by hand;
   `GlobalExceptionHandler` does it. Three other cases:
   - A value object throws `InvalidValueException` (see Value objects).
   - A command's Bean Validation throws `ConstraintViolationException` from `validateSelf()`.
   - A failure an in adapter must react to has its own class in `exception/` (`MailRejectedException`).

## Layer map

```
config/<Concern>Config.java                          beans not owned by one adapter
domain/
  model/<Entity>.java                                public
  vo/<Vo>.java                                       public, only when no single model owns it
application/
  port/in/command/<Verb><Entity>Command.java         public
  port/in/usecase/<Verb><Entity>UseCase.java         public interface
  port/in/usecase/<Result>.java                      public record, a result that isn't one domain model (`FileView`)
  port/out/<Capability>Port.java                     public interface
  service/<Verb><Entity>Service.java                 @UseCase
  service/<Role>.java                                @Component, logic shared by services (`FileAccessGuard`)
exception/<Domain>ExceptionCase.java                 public enum, one per service
exception/<Failure>Exception.java                    public, only when an in adapter reacts to it (`MailRejectedException`)
adapter/
  in/web/controller/<Verb><Entity>Controller.java    @WebAdapter
  in/web/dto/<Verb><Entity>Request|Response.java     records
  in/web/mapper/<Domain>ResponseMapper.java          @Component, only for `common:api` responses
  in/scheduler/<Job>Scheduler.java                   @Component, @Scheduled methods
  in/messaging/<Source>EventListener.java            @EventListener (ours), @SqsListener methods
  out/persistence/<Entity>PersistenceAdapter.java    @PersistenceAdapter
  out/persistence/<Entity>JpaEntity.java, <Entity>Mapper.java, SpringData<Entity>Repository.java
  out/messaging/Outbox<Domain>EventPublisher.java    @EventPublisher
  out/client/<service>/<Service>Client.java          @FeignClient interface
  out/client/<service>/<Service>ClientAdapter.java   @Component
  out/security/                                      @Component, passwords, tokens, sessions (Redis ones too)
  out/<tech>/<Tech><Thing>Store|Adapter.java         @Component, everything else (redis, s3, mail)
```

Package-private unless marked `public` or another package must call it.

## Domain

- Private constructor, static factories: `create(...)` for new, `withId(...)` for loaded.
- `create` takes value objects. `withId` takes only ids as value objects and the rest raw: the data was checked when it
  was written, and checking it again makes old rows unreadable once a rule gets stricter.

### Value objects

**Make one?**

- Only when the value is an identifier, has a rule or behavior (`FileName`, `SearchQuery`), or must not reach a log
  (`VerificationCode`, masked `toString()`). Flags, sizes, timestamps, enums, free text and optional strings stay raw.
- An id of another model reuses that model's type: `FileShare` takes `FileId`. A member id is named by role
  (`FileShareOwnerId`, `FileShareGranteeId`), so the two can't be swapped.

**Where?** An inner record of its model (`Member.MemberEmail`), which commands reuse. In `domain/vo` when no single
model owns it (`CallerId`, `PageLimit`). The accessor is `value()`.

**Bad input?**

- A value from a request or an event rejects null (and blank, for strings) in the compact constructor with
  `InvalidValueException` and a Korean message: 400 on the web, straight to the DLQ in a consumer. A plain
  `IllegalArgumentException` is a 500. `@NotNull` on the command field can't catch `new CallerId(null)`.
- No check on records filled only from the DB or by a service (`FileOwnerId`), or when one bad item must not fail
  the whole batch (`UploadName`).
- Out-of-range input is rejected (`RecentFileLimit`), or clamped when a smaller page is still a correct answer
  (`PageLimit`).
- Never wrap null. An absent value is a null field or argument: `x != null ? new FileSize(x) : null` (`FileMapper`).

## Application

- One use case = one operation = one service class. No wide CRUD interfaces.
- Every command has the same shape; follow `MoveFileCommand`. A class with `@Getter` and
  `@EqualsAndHashCode(callSuper = false)`, extending `SelfValidating<T>`, with `validateSelf()` last in the
  constructor. Every non-primitive field has `@NotNull`, or a comment saying what null means.
- A command field is a value object when one exists for that value, otherwise the raw type or a domain enum.
  The in adapter wraps. Rules on a raw field or a collection are Bean Validation on the command
  (`@NotEmpty`, `@Size`), with a Korean `message`.
- One meaning = one value object, shared by every command in the service. The logged-in member's id is always
  `CallerId callerId`, from the controller through the service. Shared components take it as `CallerId` too
  (`FileAccessGuard`): unwrap it only where a port, a model or a comparison needs the raw id. Domain models name it by
  role (`ownerId`).
  A member the command acts on, not the one asking, is `MemberId memberId` (`FindMemberCommand`, sign-up events).
- Services inject out ports, never adapters.
- Out ports for stored data are split per model into reads and writes (`FindFilePort`, `SaveFilePort`). A new query on
  the same model is a method there, not a new port. An operation with its own meaning gets its own port
  (`LockCommittedBlocksPort`), and so does each call to another service, S3 or a queue (`FindMemberByEmailPort`).
- An out port that takes ids of two things takes them as value objects, `isFavorite(MemberId, FileId)`: two UUIDs
  compile in either order. The out adapter unwraps. A single raw id is fine.
- Spring in `application` is limited to `@Component`, `@Value`, transactions, `HtmlUtils` and the
  `org.springframework.dao` exceptions. Catch one of those only to recover (a lost lock race, a duplicate insert) or,
  in a batch, to report that one item as failed while the rest go on (`CommitFileUploadService`). Never turn it into
  the error of a whole request.
- A value that differs per viewer goes in the result record (`FileView`), not in the domain model. `File.favorite`
  predates this rule; don't add another like it.
- Logic two services need goes in a package-private `@Component` next to them; a service never calls another use
  case. Look for an existing one first: every permission check on a file goes through `FileAccessGuard`.

### Transactions

- Methods that write to the DB are `@Transactional`.
- Load a file with `lockById` when the write depends on state another request can change, such as its status, name or
  path (`MoveFileService`). `findById` is enough when the write only sets columns whatever the other columns
  hold: `@DynamicUpdate` saves only the changed ones.
- When one item's failure must not roll back the others, leave `@Transactional` off the loop, with a comment, and put
  `REQUIRES_NEW` on a separate `@Component` (`EmptyTrashService` → `FilePurger`). Calling a method of the same class
  skips the proxy, so the annotation does nothing.
- Never call another service or S3 inside a transaction: it holds a DB connection while waiting.
  - Write: make the remote call first and wrap only the DB work in `TransactionTemplate` (`ShareFileService`).
  - Read: leave out `@Transactional(readOnly = true)` too, with a comment saying why (`GetFileService`).
  - Exception: an SQS consumer, whose listener's transaction also covers the idempotency record
    (`MemberEventListener`).

## Web

- One controller per use case, injecting the `UseCase` interface. Returns `ApiResponse<T>`. The same path
  with another HTTP method is another controller. The logged-in and public-link paths of one use case share a
  controller (`PrepareArchiveController`). A second use case is fine only for a best-effort side effect of the
  same request (below), and none only when the gateway already did the work (`GetSessionController`).
- External paths are `/api/v1/...`, service-to-service paths `/internal/...`. On external paths the
  caller's id comes from the `X_USER_ID` header; on internal ones the calling service passes it as a parameter or in
  the body (`GetLatestFileVersionsController`).
- A best-effort side effect (`RecordFileAccessUseCase`) is a second call from the controller, not from the
  service: inside the service's transaction its failure would roll back the main work.
- A response DTO owned by the service converts itself: `FileResponse.from(file)`. A `common:api` DTO can't know a
  service's domain, so `in/web/mapper/<Domain>ResponseMapper` converts it.

## Out adapters

- One persistence adapter per aggregate implements all of that aggregate's ports.
- Feign: the `Client` interface holds the HTTP contract with `@CircuitBreaker`, `@Retry` and a fallback to
  `FeignFallbackUtils.handleFallback(cause)`. Only the `ClientAdapter` touches its DTOs. Timeouts and retry rules:
  `.docs/spec/006-resilience-spec.md`.
- Queues, outbox and idempotent consumers: `.docs/spec/005-messaging-spec.md`.

## Checklist

1. domain → exception case → command → use case → out ports → service → out adapters → controller + DTOs.
2. Tests per the `test-writing` skill, in the same change.
3. `./gradlew :services:<service>:build`.
