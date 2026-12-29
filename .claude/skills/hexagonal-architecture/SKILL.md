---
name: hexagonal-architecture
description: Layer rules, naming, and dependency direction for ModuDrive's hexagonal (ports & adapters) services. Use whenever creating or modifying a domain model, command, use case, port, service, controller, or adapter under any services/*/src/main/java module.
---

# Hexagonal Architecture Conventions (ModuDrive)

Rules only; for an example, read a neighboring class in the same service.
`gateway-service` has no domain/application layer, so only the adapter and config rules apply there.

## Hard rules

Breaking any of these is a bug, not a style issue.

1. `adapter` → `application` → `domain`, never the other way. `application` doesn't use `config` or
   `common:api` DTOs either. Enforced by each service's `HexagonalArchitectureTest`.
2. `domain/` has no Spring, JPA, Jackson or logging. Lombok is fine.
3. Business decisions live in the service or domain model. Controllers bind and delegate; adapters translate.
4. Controllers never accept or return a domain model, and JPA entities never leave `adapter/out/persistence`.
5. Failures throw `BusinessException(<Domain>ExceptionCase.X)`. Never build `ApiResponse.error(...)` by hand;
   `GlobalExceptionHandler` does it.

## Layer map

```
config/<Concern>Config.java                          beans not owned by one adapter
domain/
  model/<Entity>.java                                public
  vo/<Vo>.java                                       public, only when no single model owns it
application/
  port/in/command/<Verb><Entity>Command.java         public
  port/in/usecase/<Verb><Entity>UseCase.java         public interface
  port/out/<Capability>Port.java                     public interface
  service/<Verb><Entity>Service.java                 @UseCase
exception/<Domain>ExceptionCase.java                 public enum, one per service
adapter/
  in/web/controller/<Verb><Entity>Controller.java    @WebAdapter
  in/web/dto/<Verb><Entity>Request|Response.java     records
  in/messaging/<Source>EventListener.java            @EventListener (ours), @SqsListener methods
  out/persistence/<Entity>PersistenceAdapter.java    @PersistenceAdapter
  out/persistence/<Entity>JpaEntity.java, <Entity>Mapper.java, SpringData<Entity>Repository.java
  out/messaging/Outbox<Domain>EventPublisher.java    @EventPublisher
  out/client/<service>/<Service>Client.java          @FeignClient interface
  out/client/<service>/<Service>ClientAdapter.java   @Component
  out/<tech>/<Tech><Thing>Store.java                 @Component, non-JPA stores (redis, s3)
```

Package-private unless marked `public` or another package must call it.

## Domain

- Private constructor, static factories: `create(...)` for new, `withId(...)` for loaded.
- Value objects are inner records of their model (`Member.MemberEmail`).

## Application

- One use case = one operation = one service class. No wide CRUD interfaces.
- A command takes raw values and wraps them in value objects. When a field needs Bean Validation, extend
  `SelfValidating<T>` and call `validateSelf()` last in the constructor.
- Services inject out ports, never adapters. Methods that write are `@Transactional`.
- An out port is one capability (`CheckEmailExistsPort`), not a repository.

## Web

- One controller per use case, injecting the `UseCase` interface. Returns `ApiResponse<T>`.
- External paths are `/api/v1/...`, service-to-service paths `/internal/...`. The caller's id comes from the
  `X_USER_ID` header.
- A best-effort side effect (`RecordFileAccessUseCase`) is a second call from the controller, not from the
  service: inside the service's transaction its failure would roll back the main work.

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
