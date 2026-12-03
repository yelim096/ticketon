# ticketOn 인증 부하 테스트 (k6)

로그인·토큰 재발급·요청 제한의 정량 지표(p95 응답 시간, 에러율, 429 비율)를 로컬에서 측정한다.

| 스크립트 | 내용 | 서버 프로필 |
|---|---|---|
| `login.js` | `POST /api/auth/login` 을 VU 10 → 25 → 50 으로 늘리며 단계마다 1분 | `windows,loadtest` (요청 제한 끔) |
| `refresh.js` | 같은 refresh 토큰으로 `POST /api/auth/refresh` 를 동시에 BURST 개 (새로고침 연타 재현) | `windows,loadtest` |
| `ratelimit.js` | 같은 IP 에서 로그인 11회/분 → 11번째가 429 인지 | `windows` (요청 제한 켬, 기본값 10회/분) |

모든 상태 변경 요청은 `GET /api/auth/csrf` 로 받은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보낸다 (`lib/common.js`).

## 1. 준비

### k6 설치 (Windows)

```powershell
winget install k6 --source winget
```

`refresh.js` 는 쿠키 삭제(`jar.delete`)를 쓰므로 k6 v0.50 이상을 권장한다.

### 테스트 계정 만들기

계정 아이디는 `{접두사}001` ~ `{접두사}NNN` 형식이고 비밀번호는 모두 같다 (기본 접두사 `loadtest`, 50개).
**비밀번호는 이 문서나 코드에 적지 않는다.** 실행할 때 환경변수로만 넘긴다.

1. 쓸 비밀번호의 BCrypt 해시를 만든다 (서버와 같은 `BCryptPasswordEncoder`). 예: 아무 Spring 테스트·jshell 에서
   `new BCryptPasswordEncoder().encode("<비밀번호>")`
2. 로컬 DB 에 계정을 넣는다 (MariaDB 시퀀스 엔진 `seq_1_to_50` 사용, 이미 있으면 건너뜀):

```sql
INSERT INTO member (login_id, password, nickname, role, status, point_balance, created_at, updated_at)
SELECT CONCAT('loadtest', LPAD(seq, 3, '0')), '<BCrypt 해시>', CONCAT('부하테스트', seq),
       'USER', 'ACTIVE', 0, NOW(3), NOW(3)
FROM seq_1_to_50
WHERE NOT EXISTS (SELECT 1 FROM member m WHERE m.login_id = CONCAT('loadtest', LPAD(seq, 3, '0')));
```

> 로컬·테스트 DB 에만 넣는다. 끝나면 `DELETE FROM member WHERE login_id LIKE 'loadtest%';` 로 지운다
> (로그인 기록 `refresh_token` 행이 남아 있으면 먼저 `DELETE FROM refresh_token WHERE member_id IN (...)`).

## 2. 서버 띄우기

부하 테스트(`login.js`, `refresh.js`)는 요청 제한을 끈 `loadtest` 프로필로 띄운다 (`src/main/resources/application-loadtest.yml`).

```powershell
$env:SPRING_PROFILES_ACTIVE = "windows,loadtest"; .\gradlew.bat bootRun
```

요청 제한 확인(`ratelimit.js`)은 프로필 없이(기본 `windows`) 다시 띄운다.

```powershell
Remove-Item Env:SPRING_PROFILES_ACTIVE; .\gradlew.bat bootRun
```

## 3. 실행

`loadtest` 폴더에서 실행한다. 비밀번호는 매번 환경변수로 넘긴다.

```powershell
$env:LOADTEST_PASSWORD = Read-Host "테스트 계정 비밀번호"
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD login.js
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD -e VUS=20 -e BURST=5 refresh.js
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD ratelimit.js
```

결과를 파일로 남기려면 `--summary-export=results/login-YYYYMMDD.json` 을 붙인다.

### 환경변수

| 이름 | 기본값 | 설명 |
|---|---|---|
| `BASE_URL` | `http://localhost:8080` | 서버 주소 |
| `LOADTEST_PASSWORD` | (필수) | 테스트 계정 공통 비밀번호 |
| `LOADTEST_ID_PREFIX` | `loadtest` | 계정 아이디 접두사 |
| `LOADTEST_ACCOUNT_COUNT` | `50` | 계정 수 (VU 번호로 돌려 가며 사용) |
| `VUS` / `DURATION` | `20` / `1m` | `refresh.js` 동시 사용자 수·실행 시간 |
| `BURST` | `5` | `refresh.js` 한 번에 동시에 보내는 재발급 요청 수 |
| `FORCE_ROTATE` | `1` | `1` 이면 access 토큰 쿠키를 지우고 보내 매번 토큰 교체(행 잠금 경쟁)를 일으킨다 |
| `LOGIN_LIMIT` | `10` | `ratelimit.js` 가 기대하는 분당 로그인 한도 (`RATE_LIMIT_LOGIN`) |

### 해석할 때 주의

- 일반 회원은 **동시 로그인 불가**다. VU 수가 계정 수보다 많으면 같은 계정끼리 서로 로그아웃시키므로 `LOADTEST_ACCOUNT_COUNT ≥ VU 수` 로 맞춘다.
- `refresh.js` 의 401 은 0 이어야 정상이다. 같은 토큰으로 30초 안에 들어온 연타는 유예로 모두 받아 준다.
  401 이 보이면 재사용 감지(로그인 기록 폐기)가 오판한 것이므로 서버 로그의 `[AUDIT] refresh 토큰 재사용 감지` 를 확인한다.
- `refresh.js` 의 503(`REQUEST_BUSY`)은 행 잠금을 3초 넘게 기다린 요청이다 (`FOR UPDATE WAIT 3`).
- 로그인은 BCrypt 비교가 대부분의 시간을 차지한다. 서버 CPU 사용률을 함께 기록한다.
- 같은 PC 에서 k6 와 서버를 함께 돌리면 서로 CPU 를 나눠 쓰므로, 결과표에 실행 환경을 꼭 적는다.

## 4. 결과 요약표 (템플릿)

실행 환경: CPU / 메모리 / OS / MariaDB 버전 / k6 버전 / 서버·k6 같은 PC 여부 / 커밋 해시

### 로그인 (`login.js`)

| 단계 | VU | 요청 수 | 처리량 (req/s) | p95 (ms) | p99 (ms) | 에러율 (5xx) | 429 비율 |
|---|---|---|---|---|---|---|---|
| 1 | 10 | | | | | | |
| 2 | 25 | | | | | | |
| 3 | 50 | | | | | | |

### 재발급 연타 (`refresh.js`)

| VU | BURST | 요청 수 | p95 (ms) | 200 비율 | 401 비율 | 503 비율 | 재로그인 필요 비율 |
|---|---|---|---|---|---|---|---|
| 20 | 5 | | | | | | |

### 요청 제한 (`ratelimit.js`)

| 한도 (회/분) | 1~10번째 응답 | 11번째 응답 | Retry-After | 결과 |
|---|---|---|---|---|
| 10 | | | | 통과 / 실패 |

> 단계별 수치는 k6 요약의 `http_req_duration{name:login}` 과 사용자 지표(`login_ok`, `login_429`, `login_5xx`, `refresh_200`, `refresh_401`, `refresh_503`)에서 옮긴다.
> 단계별로 따로 보려면 `--out csv=results/login.csv` 로 내보내 시간대별로 나눈다.
