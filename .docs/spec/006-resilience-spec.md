# 장애 대응 (Resilience) 스펙

이 문서는 다른 서비스·S3 장애와 느린 DB 쿼리에 대비한 **서킷 브레이커·재시도·시간 제한·벌크헤드** 규칙을 정한 문서입니다.

⚠️ 이 문서가 기준입니다. 코드가 이 문서와 다르면 코드를 고치고, 동작을 바꾸려면 이 문서를 먼저 고칩니다.

---

## 목차

- [1. Resilience4j](#1-resilience4j)
  - [1-1. 서킷 브레이커](#1-1-서킷-브레이커)
  - [1-2. 재시도](#1-2-재시도)
  - [1-3. 시간 제한](#1-3-시간-제한)
  - [1-4. 벌크헤드](#1-4-벌크헤드)
- [2. 적용 위치](#2-적용-위치)
  - [2-1. 게이트웨이 라우트](#2-1-게이트웨이-라우트)
  - [2-2. 게이트웨이 세션 확인](#2-2-게이트웨이-세션-확인)
  - [2-3. 서비스 간 호출 (Feign)](#2-3-서비스-간-호출-feign)
  - [2-4. S3 호출 (storage-service)](#2-4-s3-호출-storage-service)
  - [2-5. DB 쿼리](#2-5-db-쿼리)
- [3. 로그](#3-로그)
- [4. 알림](#4-알림)

---

## 1. Resilience4j

[Resilience4j](https://resilience4j.readme.io/)는 다른 서비스를 부를 때 장애에 버티게 해 주는 라이브러리다.
기능마다 모듈이 따로 있고(서킷 브레이커, 재시도, 시간 제한 등), 필요한 것만 골라 한 호출에 겹쳐 건다.

### 1-1. 서킷 브레이커

다른 서비스가 죽었는데 계속 부르면, 호출하는 쪽은 응답을 기다리느라 요청이 쌓이고 결국 같이 느려지거나 죽는다.
서킷 브레이커는 실패가 이어지는 서비스를 **잠시 부르지 않고 바로 실패**시켜, 한 서비스의 장애가 다른 서비스로 번지지 않게 막는다.

#### 1-1-1. 상태 전환

평소엔 닫혀(`CLOSED`) 호출을 보내다가, 실패가 많아지면 열려(`OPEN`) 호출을 보내지 않고 바로 실패시킨다.
잠시 뒤 반쯤 열어(`HALF_OPEN`) 몇 번만 보내 보고, 살아났으면 다시 닫는다.
열려 있는 동안 상대는 쉬며 회복할 시간을 얻고, 호출하는 쪽은 응답을 기다리지 않는다.

```mermaid
sequenceDiagram
    participant C as 호출하는 쪽
    participant CB as 서킷 브레이커
    participant S as 호출 대상

    rect rgba(34, 197, 94, 0.15)
    Note over C,S: CLOSED
    C->>CB: 호출
    CB->>S: 호출
    S-->>CB: 응답 / 실패
    CB-->>C: 응답 / 실패
    Note over CB: 최근 10초 호출 중 실패 50% 이상 → OPEN
    end

    rect rgba(239, 68, 68, 0.15)
    Note over C,S: OPEN
    C->>CB: 호출
    CB-->>C: 바로 실패 (CallNotPermittedException)
    Note over CB: 10초 지남 → HALF_OPEN
    end

    rect rgba(249, 115, 22, 0.15)
    Note over C,S: HALF_OPEN
    C->>CB: 호출 1~3번째
    CB->>S: 시험 호출
    S-->>CB: 응답 / 실패
    CB-->>C: 응답 / 실패
    C->>CB: 호출 4번째부터
    CB-->>C: 바로 실패 (CallNotPermittedException)
    Note over CB: 시험 3번 실패율 50% 미만 → CLOSED<br/>50% 이상 → OPEN
    end
```

#### 1-1-2. 설정값

모든 서킷이 `default` 설정을 쓴다 (`application-resilience4j.yml`, gateway는 자기 `application.yml`에 같은 값).

| 항목 | 값 | 뜻 |
|---|---|---|
| `slidingWindowType` / `slidingWindowSize` | `TIME_BASED` / 10 | 실패율을 **최근 10초** 동안의 호출로 계산한다. 횟수 기준(최근 10번)이면 트래픽이 많을 때 10번이 몇 ms 사이에 차서, 그만큼 짧은 흔들림에도 열린다 |
| `minimumNumberOfCalls` | 10 | 최근 10초에 호출이 10번 안 되면 실패율을 계산하지 않는다 — 몇 번의 실패로 바로 열리지 않게 |
| `failureRateThreshold` | 50% | 최근 10초의 호출 중 절반 이상 실패하면 `OPEN` |
| `slowCallDurationThreshold` / `slowCallRateThreshold` | 10초 / 100% | 10초 넘긴 호출은 "느린 호출"로 센다. 최근 10초의 호출이 **전부** 느리면 실패가 없어도 `OPEN` |
| `waitDurationInOpenState` | 10초 | `OPEN`으로 10초 쉰 뒤 `HALF_OPEN`으로 바뀐다 |
| `permittedNumberOfCallsInHalfOpenState` | 3 | `HALF_OPEN`에서 시험 삼아 보내는 호출 수. 이 3번의 실패율로 `CLOSED`/`OPEN`을 정한다 |
| `registerHealthIndicator` | `true` | 서킷 상태가 `/actuator/health`에 나온다 |

### 1-2. 재시도

실패한 호출을 정해진 간격으로 정해진 횟수만큼 다시 보낸다. 네트워크 순단처럼 **일시적인 실패**만 재시도하고,
요청 자체가 잘못된 실패(4xx 등 — 다시 보내도 결과가 똑같다)는 재시도하지 않는다.

#### 1-2-1. 설정값

| 항목 | 기본값 | 뜻 |
|---|---|---|
| `maxAttempts` | 3 | 처음 호출을 **포함한** 최대 시도 횟수 (처음 1 + 재시도 2) |
| `waitDuration` | 500ms | 재시도 사이 대기 시간 |
| `enableExponentialBackoff` | `false` | `true`면 대기 시간을 재시도마다 늘린다 (500ms → 1초 → 2초…) |
| `enableRandomizedWait` | `false` | `true`면 대기 시간에 무작위 값을 섞는다 — 여러 인스턴스가 같은 박자로 몰려 재시도하는 것을 막는다 |
| `retryExceptions` | 비어 있음 (**모든 예외** 재시도) | 이 예외일 때만 재시도한다 |
| `retryExceptionPredicate` | 없음 | 예외를 받아 재시도할지 정하는 클래스 — 예외 종류만으로 못 가를 때 쓴다 |
| `ignoreExceptions` | 비어 있음 | 이 예외는 재시도하지 않는다 |

#### 1-2-2. 서킷 브레이커와 조합

재시도와 서킷 브레이커는 서로를 모르는 별개 기능이라, **어느 쪽이 바깥인지**로 동작이 정해진다. 이 프로젝트는
Resilience4j 기본 순서대로 재시도가 바깥, 서킷 브레이커가 안쪽이다.

```
재시도 ( 서킷 브레이커 ( 실제 호출 ) )
```

- 서킷 브레이커는 **시도 하나하나**를 기록한다 — 상대가 실제로 받은 호출 수와 서킷이 보는 수가 같다.
- 서킷이 열려 있으면 바로 실패하고, 그 실패(`CallNotPermittedException`)는 재시도 대상이 아니라 다시 보내지 않는다.

### 1-3. 시간 제한

응답이 오지 않는 호출을 끝없이 기다리지 않게, 정해진 시간이 지나면 `TimeoutException`으로 끊는다.
서킷 브레이커는 호출을 끊지 않고 결과를 기록만 하므로, 상대가 멈춰 응답이 아예 안 오면 시간 제한이 있어야 실패로 셀 수 있다.

#### 1-3-1. 설정값

| 항목 | 기본값 | 뜻 |
|---|---|---|
| `timeoutDuration` | 1초 | 이 시간 안에 응답이 없으면 `TimeoutException`으로 실패시킨다 |
| `cancelRunningFuture` | `true` | 시간을 넘긴 호출을 실제로 취소한다 |

### 1-4. 벌크헤드

한 종류의 호출이 동시에 쓸 수 있는 자리 수를 정한다. 자리가 다 차면 기다리지 않고 바로 `BulkheadFullException`으로 거절한다.
요청은 가상 스레드에서 돌아 스레드는 모자라지 않는다. 대신 느린 의존 대상 하나가 커넥션 같은 공유 자원을 전부 붙잡아, 그 자원을 같이 쓰는 무관한 호출까지 멈추는 일을 막는다.

| 항목 | 뜻 |
|---|---|
| `maxConcurrentCalls` | 동시에 들어갈 수 있는 호출 수 |
| `maxWaitDuration` | 자리가 날 때까지 기다리는 시간. 0이면 바로 거절 |

---

## 2. 적용 위치

| 호출 | 방식 | 서킷 브레이커 | 설명 |
|---|---|---|---|
| 게이트웨이 라우트 | 게이트웨이 `circuitBreaker` 필터 | 서비스마다 하나 | [2-1](#2-1-게이트웨이-라우트) |
| 게이트웨이 세션 확인 | `WebClient` + Resilience4j Reactor 연산자 | auth 라우트와 같은 것을 같이 씀 | [2-2](#2-2-게이트웨이-세션-확인) |
| 서비스 간 호출 | OpenFeign + `@CircuitBreaker` · `@Retry` | 호출 대상마다 하나 | [2-3](#2-3-서비스-간-호출-feign) |
| storage-service → S3 | SDK 시간 제한 + Resilience4j 서킷 브레이커·벌크헤드 (코드로 감쌈) | 경로(블록 확인·다운로드·삭제)마다 하나 | [2-4](#2-4-s3-호출-storage-service) |
| 서비스 → Postgres | Postgres 시간 제한 + 무거운 조회에 Resilience4j 벌크헤드 | 없음 | [2-5](#2-5-db-쿼리) |

서비스 간 비동기 메시지(SQS — 파일 영구 삭제 시 블록 삭제 요청 등)는 서킷 브레이커 대신 재시도·DLQ로 버틴다 ([005-messaging-spec.md 4-2](005-messaging-spec.md#4-2-처리-실패)).

### 2-1. 게이트웨이 라우트

```mermaid
flowchart LR
    C(["클라이언트"])
    G["gateway-service"]
    M["member-service"]
    A["auth-service"]
    F["file-service"]
    S["storage-service"]
    N["notification-service"]

    C --> G
    G -- "memberServiceCircuitBreaker" --> M
    G -- "authServiceCircuitBreaker" --> A
    G -- "fileServiceCircuitBreaker" --> F
    G -- "storageServiceCircuitBreaker<br/>storageServiceUploadUrlsCircuitBreaker" --> S
    G -- "notificationServiceCircuitBreaker" --> N
```

| 라우트 | 경로 | 서킷 브레이커 |
|---|---|---|
| member-service | `/api/v1/member/**` | `memberServiceCircuitBreaker` |
| auth-service | `/api/v1/auth/**` | `authServiceCircuitBreaker` |
| file-service | `/api/v1/files/**`, `/api/v1/directories/**` | `fileServiceCircuitBreaker` |
| storage-service-upload-urls | `/api/v1/storage/blocks/**` (업로드 URL 발급) | `storageServiceUploadUrlsCircuitBreaker` |
| storage-service | 그 밖의 `/api/v1/storage/**` (다운로드·미리보기·zip) | `storageServiceCircuitBreaker` |
| notification-service | `/api/v1/notifications/**` | `notificationServiceCircuitBreaker` |

- `RouteConfig`가 라우트마다 `circuitBreaker` 필터를 건다.
- 필터는 시간 제한(TimeLimiter)과 서킷 브레이커를 함께 적용한다.
- Spring Cloud CircuitBreaker는 라우트 서킷마다 같은 이름의 세마포어 벌크헤드도 건다. 크기를 정하지 않으면 Resilience4j 기본값(동시 25개, 기다림 0)이라 26번째 요청(오래 걸리는 다운로드 등)이 503을 받는다. 그래서 `resilience4j.bulkhead.configs.default`에 동시 1024개, 기다림 0을 둔다. Envoy가 업스트림마다 기본으로 두는 동시 요청 상한과 같은 값으로, 정상 트래픽은 닿지 않고 서비스가 멈췄을 때 요청이 끝없이 쌓이는 것만 막는다. 얼마나 받을지는 각 서비스가 자기 자원 기준으로 정한다([2-4-4](#2-4-4-벌크헤드)).
- 게이트웨이는 재시도하지 않는다(demo는 Service Connect 프록시가 503을 다시 보낸다, [2-3-2](#2-3-2-재시도)). 게이트웨이는 업로드·삭제 같은 모든 요청을 넘기므로, 시간 초과 뒤 다시 보내면 이미 처리된 요청이
  두 번 처리될 수 있다. 일시적인 실패는 클라이언트가 다시 요청한다.

#### 2-1-1. 시간 제한

| 제한 | 값 | 위치 |
|---|---|---|
| 라우트 호출 | 15초 | TimeLimiter `default` (`gateway-service/application.yml`) |

#### 2-1-2. 서킷에 실패로 기록되는 경우

| 결과 | 기록하나 |
|---|---|
| 15초 안에 응답 없음 (`TimeoutException`) | 기록 |
| 연결 거부 (`AnnotatedConnectException`) | 기록 |
| 호스트에 도달 못 함 — 대상 IP가 사라짐 (`NoRouteToHostException`) | 기록 |
| 호스트를 못 찾음 (`UnknownHostException`) | 기록 |
| 서비스가 돌려준 HTTP 응답 502 · 504 (`CircuitBreakerStatusCodeException`) | 기록 |
| 서비스가 돌려준 HTTP 응답 503 (`ServiceUnavailableResponseException`) | 기록 |
| 서비스가 돌려준 503 중 `X-Dependency-Unavailable`이 붙은 것 | 기록 안 함 |
| 서비스가 돌려준 그 밖의 HTTP 응답 (4xx · 500) | 기록 안 함 |

- `X-Dependency-Unavailable`은 서비스가 자기가 아니라 의존 대상(S3) 때문에 503으로 답할 때 붙인다([2-4-5](#2-4-5-응답)). 서비스는 멀쩡하고 이미 빠르게 거절하고 있으므로 라우트 서킷이 세지 않고, 서비스의 응답을 그대로 클라이언트에 돌려준다. 이 헤더가 없는 503(서비스의 DB·Redis가 끊김, Service Connect 프록시가 건강한 대상을 못 찾음)은 센다.
- Spring Cloud Gateway의 `statusCodes`는 상태 코드만 보므로 503은 넣지 않고, 서킷 필터 안쪽의 `UnmarkedServiceUnavailableFilter`가 헤더 없는 503을 예외로 바꿔 서킷에 기록되게 한다.

storage-service는 라우트가 둘이다. 미리보기가 몰려 `s3Read` 벌크헤드가 차면 storage-service가 503으로 거절하는데([2-4-5](#2-4-5-응답)), 라우트가 하나면 이 503으로 열린 서킷이 S3를 쓰지 않는 업로드 URL 발급까지 막는다. 라우트를 나눠 그 서킷과 벌크헤드는 블록 읽기만 막는다. storage-service가 죽으면 두 라우트 모두 실패를 세어 각자 열린다.

#### 2-1-3. 응답

실패하면 `FallbackController`가 답한다(`forward:/fallback/default`).

| 원인 | HTTP | 메시지 |
|---|---|---|
| 서킷이 열려 있음 (`CallNotPermittedException`) | 503 `SERVICE_IS_OPEN` | 서비스가 일시적으로 차단되었습니다. 잠시 후 다시 시도해 주세요. |
| 15초 안에 응답 없음 (`TimeoutException`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 연결 거부 (`AnnotatedConnectException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |
| 호스트에 도달 못 함 (`NoRouteToHostException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |
| 호스트를 못 찾음 (`UnknownHostException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 504 (`CircuitBreakerStatusCodeException`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 502 (`CircuitBreakerStatusCodeException`) · 503 (`ServiceUnavailableResponseException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |

### 2-2. 게이트웨이 세션 확인

게이트웨이는 요청마다 auth-service에 세션을 확인한다([004-auth-spec.md 3](004-auth-spec.md#3-요청-검증)).
라우트를 거치지 않는 호출이라 `AuthClient`가 시간 제한과 서킷 브레이커를 직접 건다.

```mermaid
flowchart LR
    C(["클라이언트"])
    G["gateway-service"]
    A["auth-service"]

    C --> G
    G -- "authServiceCircuitBreaker" --> A
```

- 서킷 브레이커는 auth-service 라우트와 **같은 인스턴스**(`authServiceCircuitBreaker`)를 쓴다 — 호출 대상이 같으므로.
  어느 쪽이든 auth-service가 죽은 걸 보면 둘 다 바로 실패한다.
- 재시도는 없다.

#### 2-2-1. 시간 제한

| 제한 | 값 | 위치 |
|---|---|---|
| 세션 확인 호출 | 3초 | TimeLimiter `authSessionTimeLimiter` (`gateway-service/application.yml`) |

#### 2-2-2. 서킷에 실패로 기록되는 경우

| 결과 | 기록하나 |
|---|---|
| 3초 안에 응답 없음 (`TimeoutException`) | 기록 |
| 연결 거부 (`WebClientRequestException`) | 기록 |
| 서비스가 돌려준 HTTP 응답 502 · 503 · 504 (`WebClientResponseException.BadGateway` · `ServiceUnavailable` · `GatewayTimeout`) | 기록 |
| 서비스가 돌려준 그 밖의 HTTP 응답 (4xx · 500) | 기록 안 함 |

#### 2-2-3. 응답

실패하면 `CustomAuthenticationEntryPoint`가 답한다.

| 원인 | HTTP | 메시지 |
|---|---|---|
| 서킷이 열려 있음 (`CallNotPermittedException`) | 503 `SERVICE_IS_OPEN` | 서비스가 일시적으로 차단되었습니다. 잠시 후 다시 시도해 주세요. |
| 3초 안에 응답 없음 (`TimeoutException`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 연결 거부 (`WebClientRequestException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 504 (`WebClientResponseException.GatewayTimeout`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 502 · 503 (`WebClientResponseException.BadGateway` · `ServiceUnavailable`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |

### 2-3. 서비스 간 호출 (Feign)

```mermaid
flowchart LR
    A["auth-service"]
    F["file-service"]
    M["member-service"]
    S["storage-service"]

    A -- "memberServiceCircuitBreaker + Retry" --> M
    F -- "memberServiceCircuitBreaker + Retry" --> M
    S -- "fileServiceCircuitBreaker + Retry" --> F
    F -- "storageServiceCircuitBreaker + Retry" --> S
```

Feign 클라이언트 메서드에 `@CircuitBreaker`와 `@Retry`를 같이 단다.

```java
@PostMapping("/internal/v1/member/authenticate")
@CircuitBreaker(name = "memberServiceCircuitBreaker")
@Retry(name = "memberServiceRetry", fallbackMethod = "authenticateMemberFallback")
ApiResponse<AuthenticateMemberResponse> authenticateMember(AuthenticateMemberRequest request);
```

감싸는 순서는 Resilience4j 기본값인 **재시도(바깥) → 서킷 브레이커(안쪽)**다.
시도마다 서킷 브레이커에 기록되고, 열려 있으면 재시도 없이 바로 fallback으로 간다.

#### 2-3-1. 시간 제한

| 제한 | 값 | 위치 |
|---|---|---|
| 연결 | 3초 | `spring.cloud.openfeign.client.config.default.connect-timeout` (`application-resilience4j.yml`) |
| 읽기 | 10초 | `spring.cloud.openfeign.client.config.default.read-timeout` (`application-resilience4j.yml`) |
| 읽기 — file-service → storage-service 블록 조회 | 30초 | `spring.cloud.openfeign.client.config.storage-service.read-timeout` (file-service `application.yml`). 블록 확인이 S3를 부르고 인스턴스의 확인 자리를 나눠 쓰므로, commit이 많이 겹치면 10초를 넘을 수 있다(HEAD로 확인하던 때 5GB commit 10개가 S3에서 약 17초, [perf-test 001](../perf-test/001-upload.md)). `storageServiceCircuitBreaker`의 느린 호출 기준도 30초로 맞춘다 |

#### 2-3-2. 재시도

| 항목 | 값 |
|---|---|
| 최대 시도 | 3번 (처음 1 + 재시도 2) |
| 첫 재시도 전 대기 | 250~750ms 중 무작위 |
| 두 번째 재시도 전 대기 | 500~1,500ms 중 무작위 |
| 재시도하는 경우 | 연결 실패(연결 거부·연결 시간 초과·호스트를 못 찾음) — `RetryOnConnectFailure` |

- 요청이 상대에 닿지 않은 실패만 재시도한다. 요청이 나가지 않았으니 다시 보내도 안전하다.
- 간격을 점점 늘리고 무작위로 흔드는 건, 회복 중인 서비스에 여러 인스턴스가 같은 박자로 한꺼번에 다시 몰리지 않게 하려는 것이다.
- 읽기 시간 초과는 재시도하지 않는다. 상대가 요청을 받아 처리하는 중이라, 다시 보내면 느린 서버에 일만 더 쌓인다.
  Feign은 연결 실패와 읽기 시간 초과를 둘 다 `RetryableException`으로 감싸므로, 원인 예외(cause)를 보고 가른다.
- 그 밖의 응답(4xx, 500 등)은 다시 보내도 같은 답일 것이므로 재시도하지 않는다.
- 503도 재시도하지 않는다. Feign 밑의 Apache HTTP 클라이언트는 기본으로 503·429를 `Retry-After`만큼 기다렸다 혼자 다시 보내는데, 이것도 끈다(`FeignNoStatusRetryConfig`). 연결이 끊긴 것 같은 IO 오류 재시도는 Apache 기본대로 둔다. demo에서는 서비스 간 호출이 Service Connect 프록시(Envoy)를 거치는데, 프록시가 503을 이미 다시 보낸 뒤라 앱이 또 보내면 죽은 서비스에 가는 호출이 곱으로 늘어난다. demo에서는 앱이 늘 같은 태스크의 프록시에 붙어 연결 실패도 나지 않으므로, 앱의 재시도는 사실상 로컬에서만 일어난다.

#### 2-3-3. 서킷에 실패로 기록되는 경우

| 결과 | 기록하나 |
|---|---|
| 연결 거부·호스트를 못 찾음·시간 초과 (`RetryableException`) | 기록 |
| 서비스가 돌려준 HTTP 응답 502 · 503 · 504 (`FeignException.BadGateway` · `ServiceUnavailable` · `GatewayTimeout`) | 기록 |
| 서비스가 돌려준 그 밖의 HTTP 응답 (4xx · 500) | 기록 안 함 |

- 우리 서비스의 503에는 `Retry-After`가 붙어, Feign 기본 오류 변환기는 이를 `ServiceUnavailable`이 아니라 `RetryableException`(status 503)으로 던진다. `ServiceUnavailable`로 오는 것은 `Retry-After` 없는 503(Service Connect 프록시가 건강한 대상을 못 찾음 등)이다.
- 서비스가 의존 대상(S3) 때문에 답한 503에는 `X-Dependency-Unavailable`이 붙는다([2-4-5](#2-4-5-응답)). 모든 Feign 클라이언트의 오류 변환기(`DependencyUnavailableErrorDecoder`)가 이 503을 `DependencyUnavailableException`(`ServiceUnavailable`의 하위 타입)으로 바꾼다.
- file-service → storage-service(`storageServiceCircuitBreaker`)는 `DependencyUnavailableException`을 기록하지 않는다(`ignore-exceptions`). 이 503은 S3가 실패했거나 S3 서킷·벌크헤드가 이미 빠르게 거절한 것이라, 이것까지 세면 file-service 서킷이 열려 S3가 필요 없는 commit까지 막힌다. 표시 없는 storage-service의 503(Redis 끊김 등)은 센다.

#### 2-3-4. 응답

재시도까지 실패하면 `FeignFallbackUtils.handleFallback`이 답한다.

| 원인 | HTTP | 메시지 |
|---|---|---|
| 서킷이 열려 있음 (`CallNotPermittedException`) | 503 `SERVICE_IS_OPEN` | 서비스가 일시적으로 차단되었습니다. 잠시 후 다시 시도해 주세요. |
| 3초 안에 연결 안 됨·10초 안에 응답 없음 (`RetryableException`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 연결 거부·호스트를 못 찾음 (`RetryableException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 504 (`FeignException.GatewayTimeout`) | 504 `CONNECTION_TIMEOUT` | 서비스 요청 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요. |
| 서비스가 돌려준 HTTP 응답 502 · 503 (`FeignException.BadGateway` · `ServiceUnavailable`(`DependencyUnavailableException` 포함) · status 503인 `RetryableException`) | 503 `SERVICE_UNAVAILABLE` | 서비스가 연결 불가능합니다. 잠시 후 다시 시도해 주세요. |

### 2-4. S3 호출 (storage-service)

S3가 느려지거나 멈춰도 **S3를 쓰지 않는 요청은 그대로 돌아가야 하고, S3를 쓰는 요청은 오래 기다리지 않고 실패해야 한다.** 특히 file-service의 commit이 부르는 `/internal/storage/blocks/uploaded`(S3 목록·HEAD)가 S3 때문에 늘어지면, file-service까지 장애가 번진다.

```mermaid
flowchart LR
    I["commit의 블록 확인<br/>/internal/storage/blocks/uploaded"] --> L["s3Lookup 벌크헤드 (40)"]
    D["다운로드 · zip · 미리보기"] --> R["s3Read 벌크헤드 (40)"]
    P["블록 삭제 (SQS · 정리 작업)"] --> X["s3Delete 벌크헤드 (5)"]
    L --> CL["s3Lookup 서킷"]
    R --> CR["s3Read 서킷"]
    X --> CX["s3Delete 서킷"]
    CL --> S3[("S3")]
    CR --> S3
    CX --> S3
    U["블록 URL 발급<br/>POST /storage/blocks/upload-urls"] --> Redis[("Redis")]
```

- S3 호출 하나하나(`GetObject`, `HeadObject`, `ListObjectsV2`, `DeleteObject`)를 **벌크헤드 → 서킷 브레이커** 순으로 감싼다 (`S3StorageAdapter`). 다운로드 하나가 블록을 여러 개 읽어도 자리는 블록을 읽는 동안만 잡는다. 느린 클라이언트가 응답을 받는 동안에는 자리를 잡지 않는다.
- 블록 바이트는 WEB이 S3에 직접 PUT한다 ([001 2-4](001-file-upload-spec.md#2-4-블록-전송)). storage-service는 `PutObject`를 부르지 않는다. URL 발급은 로컬 서명이라 S3를 부르지 않으므로 어느 벌크헤드도 거치지 않는다.
- 블록 확인·다운로드·삭제의 자리를 나눠, 한쪽이 몰리거나 느려져도 다른 쪽 자리는 남는다. 요청은 가상 스레드에서 돌아 Tomcat 스레드 상한이 없으므로, 벌크헤드가 지키는 것은 스레드가 아니라 S3 커넥션이다([2-4-4](#2-4-4-벌크헤드)). 자리가 차면 정해진 시간만 기다리고 거절해, S3가 멈춰도 매달린 요청이 끝없이 쌓이지 않는다.
- 서킷도 경로마다 하나다. 다운로드가 커넥션을 붙잡고 시간 초과로 실패해도 다운로드 서킷만 열리고, 블록 확인은 자기 서킷으로 S3를 부른다. S3 전체가 멈추면 경로마다 따로 실패가 쌓여 각자 열린다.
- `/internal/storage/blocks/uploaded`는 24시간 안에 URL을 받은 해시를 S3에서 확인하고(512개 이상이면 `ListObjectsV2`, 그보다 적으면 해시마다 `HeadObject`, commit 하나에 동시 8개), 그 자리는 `s3Lookup`에서 잡는다. 서킷이 열리면 바로, 자리가 차면 최대 1초 기다린 뒤 조회 전체가 503으로 끝나고 남은 호출은 보내지 않는다. URL을 받은 적 없는 해시는 S3에 묻지 않아서, 새 파일의 첫 commit은 S3가 아파도 영향이 없다.
- file-service는 S3를 직접 부르지 않는다. commit은 storage-service 조회를 **DB 트랜잭션 밖에서** 한다 ([001 2-3](001-file-upload-spec.md#2-3-commit)). 그래서 S3 장애가 file-service DB 잠금으로 번지지 않는다.
- storage-service 자체가 죽어 그 조회가 실패해도 commit 요청 전체가 실패하지 않는다. 이미 commit된 블록만으로 된 파일은 버전을 만들고, 나머지 파일만 그 503으로 답한다.

#### 2-4-1. 시간 제한

| 제한 | 값 | 위치 |
|---|---|---|
| 시도 한 번 | 5초 | `storage.s3.api-call-attempt-timeout` (`S3Config`의 `apiCallAttemptTimeout`) |
| 재시도 포함 전체 | 15초 | `storage.s3.api-call-timeout` (`apiCallTimeout`) |

SDK 기본값에는 시간 제한이 없어서, 멈춘 S3에 요청이 무한정 묶일 수 있다.

#### 2-4-2. 재시도

SDK 표준 재시도에 맡기고, 최대 시도는 **2번**(처음 1 + 재시도 1)으로 줄인다. 연결 실패·5xx·스로틀링만 재시도하고, 시간 제한 15초 안에서만 한다.
그 위에 Resilience4j 재시도는 걸지 않는다. 업로드는 WEB이, 삭제는 SQS가 다시 보낸다.

#### 2-4-3. 서킷에 실패로 기록되는 경우

| 결과 | 기록하나 |
|---|---|
| 시간 초과·연결 실패 (`SdkClientException`) | 기록 |
| S3가 돌려준 5xx (`S3Exception`, 500 · 503 SlowDown) | 기록 |
| S3가 돌려준 그 밖의 응답 (404 없는 객체, 412 조건 불일치 등) | 기록 안 함 |

세 서킷(`s3Lookup`·`s3Read`·`s3Delete`, 벌크헤드와 같은 이름)은 `default`([1-1-2](#1-1-2-설정값))에서 느린 호출 기준만 바꾼다. 3초 넘긴 호출을 느린 호출로 세고, 최근 10초의 호출 중 절반이 느리면 `OPEN`이다. 3초는 평소 HEAD(수십 ms)보다 훨씬 길고 시간 제한(5초)보다는 짧아서, S3가 느려지면 호출이 시간 제한에 걸려 실패하기 전에 열린다. 판정은 `S3Unavailable`(`record-failure-predicate`)이 한다.

#### 2-4-4. 벌크헤드

| 벌크헤드 | 자리 | 기다림 | 감싸는 호출 |
|---|---|---|---|
| `s3Lookup` | 40 | 1초 | commit의 블록 확인 `ListObjectsV2` · `HeadObject` |
| `s3Read` | 40 | 0 | 다운로드·zip·미리보기 `GetObject` |
| `s3Delete` | 5 | 1초 | 블록 삭제 `HeadObject` + `DeleteObject` |

삭제는 사용자가 기다리는 요청이 아니라 SQS 소비·정리 작업이라, 자리가 날 때까지 조금 기다린다. 블록 확인은 호출 하나가 짧게(수십 ms) 끝나므로, commit 여러 개가 겹쳐도 바로 거절하지 않고 1초까지 기다린다.

S3 클라이언트의 HTTP 커넥션은 세 벌크헤드 자리의 합(85)만큼 둔다(`S3Config`). SDK 기본값(50)이면 자리를 받은 호출이 S3가 아니라 커넥션을 기다린다.

#### 2-4-5. 응답

| 원인 | HTTP | 메시지 |
|---|---|---|
| 서킷이 열려 있음 (`CallNotPermittedException`) | 503 `STORAGE_UNAVAILABLE` | 저장소에 일시적으로 연결할 수 없습니다. 잠시 후 다시 시도해 주세요. |
| 벌크헤드가 가득 참 (`BulkheadFullException`) | 503 `STORAGE_UNAVAILABLE` | (같음) |
| 블록 읽기(다운로드·zip·미리보기)의 시간 초과·연결 실패·5xx | 503 `STORAGE_UNAVAILABLE` | (같음) |
| 블록 확인·삭제의 실패, 블록 읽기의 4xx | 500 `STORAGE_ERROR` | 스토리지 오류가 발생했습니다. |

- 위 503(`STORAGE_UNAVAILABLE`)에는 `X-Dependency-Unavailable: true`가 붙는다. storage-service가 아니라 S3 때문이라, 부르는 쪽 서킷(gateway 라우트, file-service)이 세지 않는다([2-1-2](#2-1-2-서킷에-실패로-기록되는-경우), [2-3-3](#2-3-3-서킷에-실패로-기록되는-경우)).
- 모든 서비스의 503에는 `Retry-After: 10`이 붙는다 (`GlobalExceptionHandler`, 서킷이 열려 있는 시간 `waitDurationInOpenState`). gateway 자신이 만드는 503(라우트 서킷 폴백 `FallbackController`, 세션 확인 실패 `CustomAuthenticationEntryPoint`)에도 같은 값이 붙고, gateway CORS가 이 헤더를 노출한다.
- 503은 WEB 업로드가 자동으로 다시 보내는 응답이다 (1·2·4초, `Retry-After`가 더 길면 그만큼에 0~50% 지터 — S3가 돌아오는 순간 모든 클라이언트가 같은 박자로 몰리지 않게). 그래도 실패하면 30초 간격으로 최대 10분 **일시 중지 후 자동 재개**하고, 그때도 안 되면 그 파일만 실패한다. 나중에 다시 올리면 commit이 이어 올리기로 받은 블록을 건너뛴다 ([001 2-4-3](001-file-upload-spec.md#2-4-3-재시도와-취소)).
- 미확정 블록 정리 작업은 실패하면 꺼낸 블록을 다시 정리 대상에 넣고 그 회차를 멈춘다. 다음 회차(1시간 뒤)에 다시 한다.

#### 2-4-6. Redis 분리

로컬(compose)과 `demo`는 Redis 하나를 모든 서비스가 같이 쓴다. `demo`는 `.infra/redis.tf`가 `.infra/envs/demo.tfvars`의 `redis_clusters`대로 만든다.

| 환경 | Redis | 쓰는 서비스 |
|---|---|---|
| 로컬 | compose `redis` 하나 | 전부 |
| `demo` | ElastiCache `auth` 클러스터, 노드 1개 | auth·member·mail·storage |

| 쓰는 서비스 | 키 |
|---|---|
| auth | 세션, 로그인 시도 제한, 새 기기 인증 코드 |
| member | 회원가입 이메일 인증 코드 |
| mail | SQS 소비 멱등성(`processed:*`) |
| storage | 업로드 정리 대상·URL 발급 수·다운로드 한도·zip 토큰 |

- `maxmemory-policy noeviction`이다(로컬은 Redis 기본값, `demo`는 파라미터 그룹). 메모리가 차면 쓰기가 실패한다. 기본값(`volatile-lru`)이면 TTL이 있는 키 — 세션, 인증 코드, 다운로드 한도, zip 토큰 — 가 소리 없이 밀려난다.
- `demo`의 비밀번호(AUTH 토큰)는 SSM `/<project>/REDIS_PASSWORD`이고, 서비스에는 `REDIS_PASSWORD`로 들어간다.

### 2-5. DB 쿼리

JPA 서비스(member·auth·file·notification)의 쿼리가 느려져도 커넥션 풀(서비스마다 10개)을 다 차지하지 못하게 한다. 풀이 다 차면 그 서비스의 무관한 요청까지 커넥션을 기다리다 실패한다.

- 쿼리 하나가 오래 걸리는 경우: Postgres가 시간 제한으로 끊는다([2-5-1](#2-5-1-시간-제한)).
- 조금 느린 쿼리가 한꺼번에 몰리는 경우: 시간 제한에 걸리지 않으므로 벌크헤드로 동시에 도는 수를 막는다([2-5-3](#2-5-3-벌크헤드)).

#### 2-5-1. 시간 제한

| 제한 | 값 | 위치 |
|---|---|---|
| 쿼리 하나 (`statement_timeout`) | 5초 | 서비스 DB 계정 기본값 — `postgres_init.sh`의 `ALTER ROLE <service>_service SET` |
| 잠금 대기 (`lock_timeout`) | 3초 | (같음) |
| 트랜잭션을 연 채 쉬는 세션 (`idle_in_transaction_session_timeout`) | 60초 | (같음) |
| 커넥션 대기 (Hikari `connection-timeout`) | 3초 | `application-jpa.yml` |
| 소켓 읽기 (pgjdbc `socketTimeout`) | 75초 | `application-jpa.yml` Hikari `data-source-properties` |

- 쿼리·잠금 대기·트랜잭션 유휴 제한은 서비스 계정의 모든 세션에 기본으로 걸린다. 관리자 계정(psql, 수동 VACUUM)에는 걸리지 않는다. 넘으면 Postgres가 쿼리를 취소하고 커넥션은 풀로 돌아간다.
- 쿼리 5초는 부르는 쪽 시간 제한(Feign 10초 [2-3-1](#2-3-1-시간-제한), gateway 15초 [2-1-1](#2-1-1-시간-제한))보다 짧다. 부르는 쪽이 포기한 뒤에도 DB가 일을 계속하지 않게 한다.
- 폴더 연쇄 작업(이동·이름 변경·휴지통·복원·영구 삭제, `DirectoryCascader`)은 그 트랜잭션에서만 쿼리 제한을 60초로 늘린다(`set local statement_timeout`). 문장 수는 고정이지만 문장 하나가 다루는 행이 하위 파일 수만큼 늘어, 하위 10만 개 폴더의 영구 삭제는 같은 드라이브에 commit이 함께 들어오면 블록 참조 해제 문장 하나가 5초를 넘는다.
- 버전 정리 스케줄러의 후보 조회도 같은 이유로 60초로 늘린다. 후보가 적으면 `file_version` 전체를 집계한다.
- 소켓 읽기 75초는 서버가 쿼리를 취소할 수 없을 때(DB 장애 전환, 네트워크 단절)를 위한 것이다. 연쇄 작업의 60초보다 길다.
- Flyway는 풀이 아니라 자기 커넥션(`spring.flyway.url`)을 쓰고, 그 세션에서만 쿼리·잠금 대기 제한을 푼다(`spring.flyway.init-sqls`). `create index concurrently` 같은 마이그레이션은 큰 테이블에서 오래 걸린다.

#### 2-5-2. 응답

| 원인 | HTTP | 메시지 |
|---|---|---|
| 쿼리가 5초를 넘음 (`QueryTimeoutException`) | 503 | 요청이 몰려 처리하지 못했습니다. 잠시 후 다시 시도해 주세요. |
| 잠금 대기가 3초를 넘음, 교착 상태 (`PessimisticLockingFailureException`) | 503 | (같음) |
| 3초 안에 커넥션을 못 받음 (`CannotCreateTransactionException`) | 503 | 일시적으로 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해 주세요. |

- `GlobalExceptionHandler`가 답하고 `Retry-After: 10`을 붙인다. `X-Dependency-Unavailable`은 붙이지 않는다 — 서비스 자신의 DB 문제라 부르는 쪽 서킷이 센다.
- 끊긴 쿼리는 WARN `Query cancelled: statement or lock wait timed out`으로 스택 트레이스와 함께 남는다. 메시지에 SQL이 들어 있다(값은 빠진 자리표시자).
- 업로드 commit은 잠금 실패를 그 파일만의 실패(`SERVICE_UNAVAILABLE`)로 답하고 나머지 파일은 계속 처리한다([001](001-file-upload-spec.md)).

#### 2-5-3. 벌크헤드

| 벌크헤드 | 자리 | 기다림 | 감싸는 호출 |
|---|---|---|---|
| `fileSearch` | 3 | 0 | file-service 파일 검색 `GET /api/v1/files/search` |

- 검색은 드라이브 전체를 읽는다(`name LIKE '%검색어%'`). 몇 개가 동시에 돌면 풀을 다 차지한다.
- 자리는 트랜잭션을 열기 전에 잡는다. 거절된 검색은 커넥션을 쓰지 않는다.
- 자리가 없으면 503 `SEARCH_UNAVAILABLE`(검색 요청이 많아 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.)로 답한다. 일부러 덜어낸 것이고 서비스는 멀쩡하므로 `X-Dependency-Unavailable`을 붙여 gateway 서킷이 세지 않는다.

#### 2-5-4. 느린 쿼리 찾기

| 어디 | 무엇 |
|---|---|
| 로컬 Postgres | `pg_stat_statements`가 문장별 횟수·시간을 모으고, 500ms 넘는 문장은 실행 계획과 함께 로그에 남는다(`auto_explain`). 잠금을 1초 넘게 기다리면 잠금을 쥔 프로세스(PID)와 함께 남는다(`log_lock_waits`). `docker-compose.infra.yml`, 확장은 `postgres_init.sh`가 DB마다 만든다 |
| trace | 요청 trace의 DB span(커넥션 대기·쿼리). 1초 넘는 요청은 전부 보관된다([008](008-observability-spec.md)) |
| demo RDS | 500ms 넘는 문장을 파라미터 값 없이 실행 계획과 함께 Postgres 로그(CloudWatch Logs `/aws/rds/instance/<인스턴스>/postgresql`, 14일)에 남긴다(`auto_explain`, 파라미터 그룹의 `shared_preload_libraries`라 적용에 재부팅 필요). 잠금 대기도 로컬과 같이 남긴다. `pg_stat_statements`는 RDS가 기본으로 로드하고, 확장은 로컬과 같이 `postgres_init.sh`가 만든다. `.infra/rds.tf` |
| 로그 | 끊긴 쿼리의 WARN ([2-5-2](#2-5-2-응답)) |
| 지표 · 알림 | 끊긴 쿼리 수 `modudrive_db_query_cancelled_total` (`reason`: `statement` · `lock`) → DB 쿼리 끊김 알림([009 4-12](009-discord-alert-spec.md#4-12-db-쿼리-끊김)) |

---

## 3. 로그

공통 모듈의 `CircuitBreakerEventConfig`·`RetryEventConfig`가 인스턴스마다 로그를 건다.

사람이 봐야 할 일(서킷이 열림, 재시도를 다 씀)만 WARN으로 남기고, 호출마다 생기는 일은 DEBUG로 내린다.

| 이벤트 | 레벨 | 예 |
|---|---|---|
| `OPEN`으로 전환 | WARN | `CircuitBreaker 'memberServiceCircuitBreaker' state changed from CLOSED to OPEN` |
| 그 밖의 상태 전환 (`HALF_OPEN`, `CLOSED`) | INFO | `CircuitBreaker '...' state changed from HALF_OPEN to CLOSED` |
| 재시도를 다 쓰고 실패 | WARN | `Retry 'memberServiceRetry' gave up after 3 attempts: feign.RetryableException: ...` |
| 재시도 한 번 | DEBUG | `Retry for 'memberServiceRetry' attempt number: 1` |
| 실패 기록 | DEBUG | `CircuitBreaker '...' recorded an error: feign.RetryableException: ...` |
| fallback 실행 | DEBUG | `Fallback triggered for CallNotPermittedException` |

---

## 4. 알림

서비스는 떠 있는데 그 서비스로 가는 호출이 계속 실패해 서킷이 호출을 막고 있을 경우, 다음과 같은 알림을 보낸다.

| 지표 | 알림 조건 | 무슨 뜻인가 |
|---|---|---|
| `resilience4j_circuitbreaker_not_permitted_calls_total` — 서킷이 막은 호출 수 (서비스·서킷별, S3 서킷 제외) | 최근 2분에 1건 이상인 상태가 2분 지속 | 대상 서비스 호출이 계속 실패해 사용자 요청이 막히고 있다 (502·503·504 · 타임아웃 · 연결 실패) |
| S3 서킷(`s3Lookup`·`s3Read`·`s3Delete`)이 실패로 센 호출 + 막은 호출 (`resilience4j_circuitbreaker_calls_seconds_count{kind="failed"}` + `not_permitted_calls_total`) | 최근 2분에 5건 이상인 상태가 1분 지속 | S3가 계속 제대로 답하지 않는다 (5xx · 시간 초과 · 연결 실패) |

(상세 내용은 [009-discord-alert-spec.md 4](009-discord-alert-spec.md#4-사용-알림) 참고)

