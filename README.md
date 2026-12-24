# ticketOn

공연을 찾아 좌석을 고르고, 결제한 뒤 QR 티켓을 받는 공연 예매 서비스입니다.
다섯 명이 만든 팀 프로젝트이며, 이 저장소는 프로젝트가 끝난 뒤 제가 맡았던 회원·인증 부분을 보완하고 있는 개인 저장소입니다.

- **기간:** 2026.10.19 ~ 2026.11.12 (팀 개발), 2026.12 (개인 보완)
- **역할:** 팀장, 회원·인증·관리자 회원 관리·공통 보안 (서버 API 29개와 관련 React 화면)
- **팀 저장소:** [yeonseo24coco/ticketon](https://github.com/yeonseo24coco/ticketon)
- **배포:** 팀이 함께 AWS EC2에 배포했고, 지금은 운영을 마쳤습니다.

## 기술

| 구분 | 사용한 기술 |
|---|---|
| 서버 | Java 17, Spring Boot 4.1, Spring Security, Spring Data JPA, JWT |
| 화면 | React 19, Vite, Zustand, Axios, Bootstrap |
| DB | MariaDB 10.11 |
| 테스트 | JUnit 5, Testcontainers, k6, GitHub Actions |
| 외부 연동 | 솔라피(문자), Gmail SMTP(메일), 포트원(결제), KOPIS(공연 정보) |

## 맡은 기능

- 회원가입, 로그인, 로그아웃, 비밀번호 재설정
- 휴대폰·이메일 인증번호 발송과 확인
- 로그인 토큰 발급과 재발급, CSRF 방어, IP별 요청 제한
- 마이페이지와 회원 탈퇴
- 관리자 회원 조회·수정·탈퇴 처리

공연, 좌석, 예매, 결제, 티켓, 고객지원 등 나머지 기능은 팀원들이 맡았습니다.

## 해결한 문제

### 1. 새로고침을 연달아 누르면 로그인이 풀리는 문제

- **원인:** 브라우저가 새 토큰을 받기 전에 이전 토큰을 다시 보냈습니다. 이미 바뀐 토큰이라 서버에 저장된 값과 맞지 않아, 서버가 401로 거절하고 로그인 쿠키를 지웠습니다.
- **1차 수정:** 유효 시간이 5분 넘게 남은 토큰은 바꾸지 않고, 바뀐 이전 토큰은 30초 동안 인정했습니다.
- **남아 있던 문제:** 이전 토큰을 하나만 기억해서, 같은 토큰으로 세 건 이상 동시에 요청하면 여전히 실패했습니다.
- **2차 수정:** 이전 토큰을 여러 개 기억하도록 바꿨습니다.
- **결과:** 같은 토큰 5건을 동시에 보냈을 때 401 비율 **60% → 0%** (가상 사용자 20명, 개인 PC에서 서버와 k6를 함께 실행)
- **남은 한계:** 이전 토큰을 도난당하면 30초 동안은 쓰일 수 있습니다.
- **코드:** [TokenService](ticketon/ticketon-backend/src/main/java/kr/co/ticketon/auth/token/TokenService.java), [TokenServiceTest](ticketon/ticketon-backend/src/test/java/kr/co/ticketon/auth/token/TokenServiceTest.java)

### 2. 처음 로그인하는 회원들이 동시에 들어오면 일부가 실패하는 문제

- **원인:** 아직 없는 로그인 기록을 지우고 새로 넣는 과정에서, 서로 다른 회원의 트랜잭션이 같은 빈 구간을 잠그고 상대를 기다렸습니다(데드락).
- **수정:** 로그인 트랜잭션의 격리 수준만 `READ COMMITTED`로 낮췄습니다. 서비스 전체 설정은 바꾸지 않았습니다.
- **결과:** 20명씩 동시에 로그인했을 때, 서버를 켠 직후에는 100건 중 실패 **75건 → 0건**, 이어서 반복했을 때는 200건 중 **13건 → 0건** (4코어 리눅스, MariaDB 10.11)
- **측정 기록:** [loadtest/README.md](ticketon/ticketon-backend/loadtest/README.md#동시-첫-로그인-재측정-first-loginjs)
- **코드:** [AuthService](ticketon/ticketon-backend/src/main/java/kr/co/ticketon/auth/service/AuthService.java), [LoginDeadlockTest](ticketon/ticketon-backend/src/test/java/kr/co/ticketon/auth/LoginDeadlockTest.java)

### 3. 로그인은 되는데 저장과 로그아웃만 403이 나는 문제

- **원인:** 화면을 조회하는 응답이 CSRF 쿠키를 지워서, 다음 저장 요청에 보낼 값이 없었습니다.
- **수정:** CSRF 검사는 그대로 두고, 요청마다 쿠키를 지우던 세션 처리만 `NullAuthenticatedSessionStrategy`로 바꿨습니다.
- **확인:** 수정 전 설정으로 되돌리면 실패하는 테스트를 추가했습니다.
- **코드:** [SecurityConfig](ticketon/ticketon-backend/src/main/java/kr/co/ticketon/global/security/SecurityConfig.java), [SecurityFlowIntegrationTest](ticketon/ticketon-backend/src/test/java/kr/co/ticketon/global/security/SecurityFlowIntegrationTest.java)

### 4. 인증 문자를 지나치게 많이 보낼 수 있는 문제

- 문자는 한 건마다 비용이 들고, 번호를 바꿔 가며 요청하면 번호별 제한만으로는 막을 수 없습니다.
- 번호별 1시간 재전송 5회, IP별 1시간 10건, 서비스 전체 하루 300건으로 제한했습니다.
- 인증번호 저장이 확정된 뒤에 문자를 보내고, 발송에 실패하면 최대 3회까지 시도합니다.
- **코드:** [VerificationService](ticketon/ticketon-backend/src/main/java/kr/co/ticketon/auth/service/VerificationService.java), [RateLimitFilter](ticketon/ticketon-backend/src/main/java/kr/co/ticketon/global/security/RateLimitFilter.java)

12월 보완(토큰 2차 수정, 데드락, 테스트)은 고칠 내용을 지시서로 정리해 Claude Code로 수정하고, 실행해 확인한 뒤 반영했습니다.

## 테스트

회원, 인증, 공통 기능을 중심으로 자동 테스트 50개가 있습니다. PR을 올리면 [GitHub Actions](.github/workflows/backend-ci.yml)가 전체 테스트를 실행합니다.
잠금처럼 DB에 따라 결과가 달라지는 부분은 Testcontainers로 실제 MariaDB를 띄워 확인합니다.

```bash
cd ticketon/ticketon-backend
./gradlew test
```

Docker가 없으면 MariaDB가 필요한 테스트는 건너뜁니다. 부하 테스트 방법과 측정 결과는 [loadtest/README.md](ticketon/ticketon-backend/loadtest/README.md)에 있습니다.

## 폴더 구조

```
.github/workflows/        테스트 자동 실행
ticketon/
├─ ticketon-backend/
│  ├─ src/main/java/kr/co/ticketon/
│  │  ├─ auth/            로그인, 토큰, 인증번호
│  │  ├─ member/          회원, 마이페이지, 포인트
│  │  ├─ global/          보안 설정, 예외 처리, 공통 기능
│  │  └─ ...              공연, 좌석, 예매, 결제, 티켓 등
│  ├─ loadtest/           k6 부하 테스트
│  └─ sql/                12월에 추가한 인덱스
└─ ticketon-frontend/     React 화면
```

## 실행 방법

JDK 17, Node.js, MariaDB 10.11이 필요합니다. 전체 테이블을 만드는 SQL은 이 저장소에 없어서, 전체 서비스를 실행하려면 `ticketon` 데이터베이스를 따로 준비해야 합니다.

1. `ticketon/ticketon-backend/.env` 파일을 만들고 값을 채웁니다.

   ```properties
   DB_HOST=localhost
   DB_USERNAME=
   DB_PASSWORD=
   JWT_SECRET=
   CORS_ALLOWED_ORIGINS=http://localhost
   ```

   `JWT_SECRET`에는 32바이트 이상의 임의 값을 Base64로 바꿔 넣습니다. (예: `openssl rand -base64 32`)

   문자, 메일, 결제, 공연 정보까지 쓰려면 [application.yml](ticketon/ticketon-backend/src/main/resources/application.yml)에 있는 `SOLAPI_*`, `MAIL_*`, `PORTONE_*`, `KOPIS_API_KEY`도 필요합니다.

2. 서버를 실행합니다. (8080 포트)

   ```bash
   cd ticketon/ticketon-backend
   ./gradlew bootRun
   ```

3. 화면을 실행합니다. (80 포트)

   ```bash
   cd ticketon/ticketon-frontend
   npm install
   npm run dev
   ```
