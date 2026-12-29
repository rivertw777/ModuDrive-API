<div align="center">

<img src=".docs/images/logo.png" width="320" alt="ModuDrive">

ModuDrive에서 언제 어디서나 간편하게,<br>
소중한 파일을 안전하게 관리하고 자유롭게 공유하세요.

🔗 <a href="https://app.modudrive.help"><b>app.modudrive.help</b></a>

</div>

<br>

## 1. 개요

<br>

모두드라이브는 파일을 안전하게 보관하고, 다른 사람과 공유할 수 있는 **클라우드 드라이브 서비스**입니다.

파일을 4MB 블록의 해시 목록으로 표현해 변경된 블록만 전송하고, 블록은 Presigned URL로 S3에 직접 올려 서버를 거치지 않는 **블록 기반 업로드**를 구현해 파일을 빠르고 효율적으로 올릴 수 있게 하였습니다.

또한 비동기 메시징과 서킷 브레이커 기반 장애 격리를 적용해, 일부 서비스나 외부 시스템에 장애가 발생해도 안정적으로 서비스할 수 있는 시스템을 구축하였습니다.

<br>

**업로드 속도 비교**

<p align="center">
  <img src=".docs/images/upload-compare.png" width="65%" alt="업로드 속도 비교">
</p>

<p align="center">
<sub>서버: AWS 서울 리전 ECS Fargate (서비스당 1 vCPU · 2GB) · 클라이언트: 같은 PC의 Chrome, 유선 업로드 473Mbps<br>
(측정 방법은 <a href="https://nicky777.tistory.com/28">파일 업로드 최적화하기</a> 참고)</sub>
</p>

<br>

<details>
<summary><b>서비스 화면</b></summary>

<br>

<table>
  <tr>
    <td width="50%" align="center">
      <img src=".docs/images/screens/home.jpg" vspace="7" alt="홈"><br>
      <b>홈</b>
    </td>
    <td width="50%" align="center">
      <img src=".docs/images/screens/upload.png" vspace="7" alt="업로드"><br>
      <b>업로드</b>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src=".docs/images/screens/share.png" vspace="7" alt="공유"><br>
      <b>공유</b>
    </td>
    <td width="50%" align="center">
      <img src=".docs/images/screens/storage.png" vspace="7" alt="저장용량"><br>
      <b>저장용량</b>
    </td>
  </tr>
</table>

</details>

<br>

---

## 2. 주요 개발 사항

<br>

**블록 기반 업로드**
- 파일을 4MB 블록 해시 목록으로 관리
- 서버에 없는 블록만 Presigned URL로 S3에 직접 업로드
- 업로드가 끊기면 남은 블록부터 재개 가능
- Redis·DB 호출 묶기와 commit 파이프라인으로 업로드 시간 단축

**메시징 정합성**
- Transactional Outbox로 이벤트 유실 방지
- 소비 측 중복 처리 방지 (멱등성)
- 처리 실패 메시지는 DLQ로 이동 후 알림

**장애 격리**
- 서비스 간 호출·S3 호출에 서킷 브레이커, 재시도, 시간 제한 적용
- SES·S3 장애 재현 및 대응

**관측성**
- 게이트웨이부터 메시지 소비까지 하나의 trace로 연결
- trace_id로 지표·trace·로그 간 바로 이동 가능
- 장애 알림을 Discord 채널별로 분리

**인프라 자동화**
- Terraform으로 AWS 인프라 구성
- GitHub Actions로 PR마다 테스트하고, 변경된 서비스만 빌드해 ECS 배포

<br>

---

## 3. 시스템 아키텍처

<br>

<p align="center">
  <img src=".docs/images/architecture.jpeg" width="90%" alt="시스템 아키텍처">
</p>

<br>

**서비스 구성**

<div align="center">
<table align="center">
  <tr><th>서비스</th><th>역할</th></tr>
  <tr><td><code>gateway-service</code></td><td>요청 라우팅 · 세션 인증 · CSRF 차단</td></tr>
  <tr><td><code>auth-service</code></td><td>로그인·로그아웃 · 세션 관리 · 새 기기 이메일 인증</td></tr>
  <tr><td><code>member-service</code></td><td>회원가입·이메일 인증 · 회원 조회 · 비밀번호 검증</td></tr>
  <tr><td><code>file-service</code></td><td>파일·폴더 관리 · 버전 · 공유 · 휴지통 · 사용 용량</td></tr>
  <tr><td><code>storage-service</code></td><td>블록 업로드 URL 발급 · 다운로드·미리보기 · zip 다운로드 · 블록 삭제</td></tr>
  <tr><td><code>mail-service</code></td><td>인증·공유 초대 메일 발송 (SES)</td></tr>
  <tr><td><code>notification-service</code></td><td>공유 알림 기록 · 알림 목록·읽음 처리</td></tr>
</table>
</div>

<br>

---

## 4. 개발 일지

<br>

<div align="center">
<table align="center">
  <tr><th>#</th><th>포스팅</th></tr>
  <tr><td align="center">1</td><td><a href="https://nicky777.tistory.com/27">파일 업로드 설계하기 (블록 기반)</a></td></tr>
  <tr><td align="center">2</td><td><a href="https://nicky777.tistory.com/28">파일 업로드 최적화하기</a></td></tr>
  <tr><td align="center">3</td><td><a href="https://nicky777.tistory.com/31">외부 스토리지 서비스 장애 대응하기</a></td></tr>
  <tr><td align="center">4</td><td><a href="https://nicky777.tistory.com/26">외부 메일 API 장애 대응하기 (멱등성 보장하기)</a></td></tr>
  <tr><td align="center">5</td><td><a href="https://nicky777.tistory.com/29">분산 트레이싱 도입하기</a></td></tr>
  <tr><td align="center">6</td><td><a href="https://nicky777.tistory.com/30">Java 25 런타임 기능 적용기</a></td></tr>
  <tr><td align="center">7</td><td><a href="https://nicky777.tistory.com/32">폴더 휴지통 이동 쿼리 튜닝하기</a></td></tr>
  <tr><td align="center">8</td><td><a href="https://nicky777.tistory.com/33">느린 쿼리 격리하기</a></td></tr>
</table>
</div>

<br>

---

## 5. 설계 문서

<br>

- [파일 업로드 스펙](./.docs/spec/001-file-upload-spec.md)
- [파일 다운로드 스펙](./.docs/spec/002-file-download-spec.md)
- [파일/폴더 공유 기능 스펙](./.docs/spec/003-file-sharing-spec.md)
- [인증 스펙](./.docs/spec/004-auth-spec.md)
- [비동기 메시징 스펙](./.docs/spec/005-messaging-spec.md)
- [장애 대응 (Resilience) 스펙](./.docs/spec/006-resilience-spec.md)
- [로깅 스펙](./.docs/spec/007-logging-spec.md)
- [모니터링 스펙](./.docs/spec/008-observability-spec.md)
- [디스코드 알림 스펙](./.docs/spec/009-discord-alert-spec.md)

<br>

---

## 6. 기술 스택

<br>

<div align="center">
<table align="center">
    <tr>
        <th align="center">카테고리</th>
        <th align="center">기술/도구</th>
    </tr>
    <tr>
        <td align="center"><strong>Backend</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Java%2025-007396?logo=openjdk&logoColor=white"/> <img src="https://img.shields.io/badge/Spring%20Boot%204.1-6DB33F?logo=springboot&logoColor=white"/> <img src="https://img.shields.io/badge/Spring%20Cloud%202025.1-6DB33F?logo=spring&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Database</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/PostgreSQL-316192?logo=postgresql&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Cache</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Redis-DD0031?logo=redis&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Messaging</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Amazon%20SQS-FF4F8B?logo=amazonsqs&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Storage</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Amazon%20S3-569A31?logo=amazons3&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Mail</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Amazon%20SES-DD344C?logo=amazonsimpleemailservice&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Container</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Amazon%20ECS-FF9900?logo=amazonecs&logoColor=white"/> <img src="https://img.shields.io/badge/Docker-0db7ed?logo=docker&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>IaC · CI/CD</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Terraform-7B42BC?logo=terraform&logoColor=white"/> <img src="https://img.shields.io/badge/GitHub%20Actions-2088FF?logo=githubactions&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Monitoring</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/OpenTelemetry-425CC7?logo=opentelemetry&logoColor=white"/> <img src="https://img.shields.io/badge/Grafana%20Cloud-F46800?logo=grafana&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Alert</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/Discord-5865F2?logo=discord&logoColor=white"/> </td>
    </tr>
    <tr>
        <td align="center"><strong>Test</strong></td>
        <td align="center"> <img src="https://img.shields.io/badge/JUnit5-25A162?logo=junit5&logoColor=white"/> <img src="https://img.shields.io/badge/Testcontainers-291A3F"/> </td>
    </tr>
</table>
</div>
