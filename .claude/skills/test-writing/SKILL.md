---
name: test-writing
description: Testing conventions for ModuDrive services. Use whenever writing or modifying test code under any src/test/java module, or right after changing a domain model, service, controller, or adapter that needs tests.
---

# Test Writing Conventions (ModuDrive)

Every domain/service/controller/adapter change ships with its test in the same change. Aim for 70% line
coverage on those classes; the build doesn't check it.

## Test type per layer

| Layer | Test type | Collaborators |
|---|---|---|
| `domain/*` | Plain JUnit | None |
| `application/service/*Service` | Mockito (no Spring) | Mock every out port |
| `adapter/in/web/controller/*Controller` | `@WebMvcTest` + `@Import(GlobalExceptionHandler.class)` | Use case as `@MockitoBean` |
| `adapter/out/persistence/*PersistenceAdapter` | `@DataJpaTest` on real Postgres | None |
| `adapter/out/client/*ClientAdapter` | Mockito | Mock the Feign client |
| Redis stores | Real Redis via Testcontainers (`RedisSessionStoreTest`) | None. The rules run in Lua, so a mock proves nothing |
| DTOs, `config/*`, Feign interfaces | none | |

Service tests carry the business rules: write them first, with one case per `BusinessException` branch.

## Structure

- `@Nested` per Given, named `When<Condition>`, with a Korean `@DisplayName` in business terms.
  Test methods are `<expectedResult>()` in English.
- Mocks via **BDDMockito**: `given(...).willReturn(...)` and `then(mock).should()...`, not `Mockito.when` / `verify`.
- Assertions via **AssertJ** `assertThat`, exceptions via `catchThrowable(() -> ...)`.
- The same domain object built in several tests → `fixture/<Entity>TestFixture`.

```java
@Nested
@DisplayName("이메일이 이미 존재할 때")
class WhenEmailIsDuplicate {

    @Test
    void throwsBusinessException() {
        given(checkEmailExistsPort.existsByEmail(command.getMemberEmail())).willReturn(true);

        Throwable thrown = catchThrowable(() -> signUpMemberService.signUpMember(command));

        assertThat(thrown)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getExceptionCase())
                .isEqualTo(MemberExceptionCase.DUPLICATE_EMAIL);
        then(signUpMemberPort).shouldHaveNoInteractions();
    }
}
```

## Persistence tests

`src/test/resources/config/application.yml` points `@DataJpaTest` at a Testcontainers Postgres with the Flyway
schema and `ddl-auto: validate`, so an entity that drifts from the migrations fails. There is no H2. `db/seed` is not loaded.

## Gotchas

- **Spring Boot 4 slice packages moved.** `@WebMvcTest` is
  `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` (`spring-boot-starter-webmvc-test`);
  `@DataJpaTest` is `org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest`
  (`spring-boot-starter-data-jpa-test`). `@MockBean` is now `@MockitoBean`.
- **`@DataJpaTest` doesn't pick up our adapters or mappers.** Add
  `@Import({MemberPersistenceAdapter.class, MemberMapper.class})`.
- **ArchUnit "failed to check any classes"** means its version can't read Java 25 class files (needs 1.4+), not
  that the rule is wrong.

## New service

Copy `HexagonalArchitectureTest` from another service. A JPA service also needs the `config/application.yml` above.

## Before finishing

Run `./gradlew :services:<service>:test` (Docker running).
