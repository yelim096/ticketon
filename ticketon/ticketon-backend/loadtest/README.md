# ticketOn 인증 부하 테스트 (k6)

로그인·토큰 재발급·요청 제한의 정량 지표(p95 응답 시간, 에러율, 429 비율)를 로컬에서 측정한다.
이번 인증 수정(재사용 감지, 잠금 대기 3초 제한, 요청 제한)이 동시 요청에서도 의도대로 동작하는지 확인하는 것이 목적이다.

| 스크립트 | 내용 | 서버 프로필 | 걸리는 시간 |
|---|---|---|---|
| `login.js` | `POST /api/auth/login` 을 VU 10 → 25 → 50 으로 늘리며 단계마다 1분 | `windows,loadtest` (요청 제한 끔) | 약 3분 40초 |
| `refresh.js` | 같은 refresh 토큰으로 `POST /api/auth/refresh` 를 동시에 BURST 개 (새로고침 연타 재현) | `windows,loadtest` | `DURATION` (기본 1분) |
| `first-login.js` | 서로 다른 계정 20개로 `POST /api/auth/login` 을 동시에 한 번씩, 재시도 없음 (첫 로그인 데드락 재현) | `windows,loadtest` | 몇 초 |
| `ratelimit.js` | 같은 IP 에서 로그인 11회/분 → 11번째가 429 인지 | `windows` (요청 제한 켬, 기본값 10회/분) | 몇 초 |

모든 상태 변경 요청은 `GET /api/auth/csrf` 로 받은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보낸다 (`lib/common.js`).

### 폴더 구성

```
loadtest/
├─ README.md        이 문서
├─ login.js         로그인 단계별 부하
├─ refresh.js       재발급 연타
├─ first-login.js   동시 첫 로그인
├─ ratelimit.js     요청 제한 확인
├─ lib/
│  ├─ common.js     BASE_URL·계정 선택·CSRF·로그인 공통 함수
│  └─ bcrypt.jsh    테스트 계정 비밀번호 해시 생성 (jshell)
└─ results/         실행 결과(json·csv) 저장 위치 — git 에 올리지 않는다
```

## 1. 준비

### 사전 조건

| 항목 | 내용 |
|---|---|
| JDK 17 | 서버 실행과 `jshell`(비밀번호 해시 생성)에 쓴다 |
| MariaDB 10.11 | **로컬 DB** 를 쓴다. 팀 공용 DB 에 부하를 주거나 테스트 계정을 넣지 않는다 |
| `.env` | `ticketon-backend/.env` 의 `DB_HOST`·`DB_USERNAME`·`DB_PASSWORD` 가 로컬 DB 를 가리키는지 확인한다 (서버는 실행 폴더의 `.env` 를 읽는다) |
| k6 | v0.50 이상 (`refresh.js` 가 쿠키 삭제 `jar.delete` 를 쓴다) |
| Gradle 빌드 1회 | `.\gradlew.bat build -x test` 를 한 번 돌려 두면 해시 생성에 필요한 jar 가 Gradle 캐시에 받아진다 |

### k6 설치 (Windows)

```powershell
winget install k6 --source winget
```

```powershell
k6 version
```

### 테스트 계정 만들기

계정 아이디는 `{접두사}001` ~ `{접두사}NNN` 형식이고 비밀번호는 모두 같다 (기본 접두사 `loadtest`, 50개).
**비밀번호는 이 문서나 코드에 적지 않는다.** 실행할 때 환경변수로만 넘긴다.

1. 비밀번호를 환경변수에 넣는다 (화면에 표시되지 않게 입력 받는다). 같은 PowerShell 창에서 3단계 실행까지 이어서 쓴다.

```powershell
$env:LOADTEST_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "테스트 계정 비밀번호" -AsSecureString)).Password
```

2. `loadtest` 폴더에서 BCrypt 해시를 만든다. 서버의 `BCryptPasswordEncoder` 와 같은 형식(`$2a$10$...`)이 한 줄 출력된다.

```powershell
$jar = (Get-ChildItem "$env:USERPROFILE\.gradle\caches" -Recurse -Filter "spring-security-crypto-*.jar" | Where-Object Name -notmatch "sources|javadoc" | Select-Object -First 1).FullName; jshell --class-path $jar lib\bcrypt.jsh
```

3. 로컬 DB 에 계정을 넣는다. `<BCrypt 해시>` 자리에 2단계 출력을 붙여 넣는다 (MariaDB 시퀀스 엔진 `seq_1_to_50` 사용, 이미 있는 아이디는 건너뜀).

```sql
INSERT INTO member (login_id, password, nickname, role, status, point_balance, created_at, updated_at)
SELECT CONCAT('loadtest', LPAD(seq, 3, '0')), '<BCrypt 해시>', CONCAT('부하테스트', seq),
       'USER', 'ACTIVE', 0, NOW(3), NOW(3)
FROM seq_1_to_50
WHERE NOT EXISTS (SELECT 1 FROM member m WHERE m.login_id = CONCAT('loadtest', LPAD(seq, 3, '0')));
```

계정 수를 바꾸려면 `seq_1_to_50` 의 50 과 `LOADTEST_ACCOUNT_COUNT` 를 함께 바꾼다. 접두사를 바꾸면 SQL 의 `'loadtest'` 와 `LOADTEST_ID_PREFIX` 를 함께 바꾼다.

## 2. 서버 띄우기

`ticketon-backend` 폴더에서 띄운다. 부하 테스트(`login.js`, `refresh.js`)는 요청 제한을 끈 `loadtest` 프로필로 띄운다 (`src/main/resources/application-loadtest.yml`).

```powershell
$env:SPRING_PROFILES_ACTIVE = "windows,loadtest"; .\gradlew.bat bootRun
```

요청 제한 확인(`ratelimit.js`)은 `loadtest` 프로필 없이(기본 `windows`) 다시 띄운다.

```powershell
Remove-Item Env:SPRING_PROFILES_ACTIVE; .\gradlew.bat bootRun
```

서버 로그에 `The following 2 profiles are active: "windows", "loadtest"` 가 보이는지 확인한다.
측정 중에는 `SHOW_SQL=false`(기본값)로 둔다. SQL 출력이 켜져 있으면 콘솔 출력이 응답 시간에 섞인다.

## 3. 실행

`loadtest` 폴더에서, 1단계에서 `LOADTEST_PASSWORD` 를 넣은 PowerShell 창으로 실행한다. 새 창이면 1단계의 첫 명령을 다시 실행한다.

```powershell
New-Item -ItemType Directory -Force results
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD --summary-export=results/login.json login.js
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD -e VUS=20 -e BURST=5 --summary-export=results/refresh.json refresh.js
```

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD ratelimit.js
```

권장 순서는 `login.js` → `refresh.js` → (서버를 기본 프로필로 다시 띄우고 1분 기다린 뒤) `ratelimit.js` 이다.
결과 파일 이름에 날짜를 붙여 남긴다 (예: `results/login-20261203.json`). 단계별로 나눠 보려면 `--out csv=results/login.csv` 를 붙인다.

끝나면 비밀번호 환경변수를 지운다.

```powershell
Remove-Item Env:LOADTEST_PASSWORD
```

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
| `LOGIN_LIMIT` | `10` | `ratelimit.js` 가 기대하는 분당 로그인 한도. 서버의 `RATE_LIMIT_LOGIN` 을 바꿨다면 같은 값으로 맞춘다 |

k6 에 넘기는 값(`-e`)이고 서버 설정이 아니다. 서버 쪽 요청 제한 값은 `application.yml` 의 `app.rate-limit.*` (`RATE_LIMIT_*` 환경변수)이다.

### 합격 기준 (스크립트 thresholds)

기준을 못 넘으면 k6 가 0 이 아닌 종료 코드로 끝나고 요약에 ✗ 로 표시된다.

| 스크립트 | 기준 |
|---|---|
| `login.js` | `http_req_duration{name:login}` p95 < 800ms, `login_ok` > 99%, `login_5xx` < 1% |
| `refresh.js` | `http_req_duration{name:refresh}` p95 < 800ms, `refresh_401` < 1%, `refresh_503` < 1% |
| `ratelimit.js` | 모든 check 통과 (1~10번째 429 아님, 11번째 429, `Retry-After` 헤더, `code = TOO_MANY_REQUESTS`) |

### 해석할 때 주의

- 일반 회원은 **동시 로그인 불가**다. VU 수가 계정 수보다 많으면 같은 계정끼리 서로 로그아웃시키므로 `LOADTEST_ACCOUNT_COUNT ≥ VU 수` 로 맞춘다.
- `refresh.js` 의 401 은 0 이어야 정상이다. 같은 토큰으로 30초 안에 들어온 연타는 유예로 모두 받아 준다.
  401 이 보이면 재사용 감지(로그인 기록 폐기)가 오판한 것이므로 서버 로그의 `[AUDIT] refresh 토큰 재사용 감지` 를 확인한다.
- `refresh.js` 의 503(`REQUEST_BUSY`)은 행 잠금을 3초 넘게 기다린 요청이다 (`FOR UPDATE WAIT 3`).
- 로그인은 BCrypt 비교가 대부분의 시간을 차지한다. 서버 CPU 사용률을 함께 기록한다 (작업 관리자 또는 `Get-Counter '\Processor(_Total)\% Processor Time' -Continuous`).
- 같은 PC 에서 k6 와 서버를 함께 돌리면 서로 CPU 를 나눠 쓰므로, 결과표에 실행 환경을 꼭 적는다.
- 서버를 띄운 직후 첫 몇 초는 JIT 준비 때문에 느리다. 비교할 때는 같은 조건(재시작 직후 또는 한 번 돌린 뒤)으로 맞춘다.

## 4. 문제 해결

| 증상 | 원인 | 해결 |
|---|---|---|
| `LOADTEST_PASSWORD 환경변수를 지정하세요` | `-e LOADTEST_PASSWORD=...` 가 빠졌거나 환경변수가 비었다 | 1단계 첫 명령을 다시 실행하고 같은 창에서 실행한다 |
| 로그인이 전부 401 | 계정이 없거나, DB 에 넣은 해시와 비밀번호가 다르다 | `SELECT login_id, status FROM member WHERE login_id LIKE 'loadtest%';` 로 확인하고 해시를 다시 만든다 |
| 로그인이 계속 실패하다가 보안문자를 요구함 | 같은 아이디로 5번 이상 실패하면 보안문자가 필요해진다 (`app.login.captcha-threshold`, 30분 뒤 초기화) | 비밀번호를 바로잡은 뒤 서버를 다시 띄운다 (실패 횟수는 서버 메모리에만 있다) |
| 403 | `XSRF-TOKEN` 쿠키를 못 받아 `X-XSRF-TOKEN` 헤더가 비었다 | `curl.exe -i http://localhost:8080/api/auth/csrf` 응답에 `Set-Cookie: XSRF-TOKEN=...` 이 오는지 확인한다 |
| `login.js` 에서 429 | `loadtest` 프로필이 적용되지 않았다 | 서버 로그의 활성 프로필을 확인하고 `SPRING_PROFILES_ACTIVE` 를 다시 지정한다 |
| `ratelimit.js` 의 1~10번째에 429 | 직전 1분 안에 같은 IP 에서 로그인한 기록이 남았다 | 1분 기다린 뒤 다시 실행한다 |
| `ratelimit.js` 의 11번째가 200 | 서버가 `loadtest` 프로필로 떠 있다 | 프로필 없이 다시 띄운다 |
| `connection refused` | 서버가 안 떠 있거나 포트가 다르다 | `BASE_URL` 과 `server.port`(8080)를 확인한다 |
| 서버가 `Socket fail to connect` 로 안 뜸 | `.env` 의 `DB_HOST` 가 접속할 수 없는 DB 를 가리킨다 | 로컬 MariaDB 주소로 바꾼다 |
| `jshell` 에서 `package org.springframework.security.crypto.bcrypt does not exist` | Gradle 캐시에 jar 가 없다 | `ticketon-backend` 에서 `.\gradlew.bat build -x test` 를 한 번 실행한다 |

## 5. 정리

로컬·테스트 DB 에만 넣은 계정이므로 측정이 끝나면 지운다. 로그인 기록이 외래 키로 걸려 있으므로 `refresh_token` 부터 지운다.

```sql
DELETE FROM refresh_token WHERE member_id IN (SELECT member_id FROM member WHERE login_id LIKE 'loadtest%');
DELETE FROM member_preference WHERE member_id IN (SELECT member_id FROM member WHERE login_id LIKE 'loadtest%');
DELETE FROM member WHERE login_id LIKE 'loadtest%';
```

`results/` 의 파일은 결과표에 옮긴 뒤 필요하면 지운다.

## 6. 결과 요약표 (2026-12-10 측정)

실행 환경: Intel i7-8550U (4코어 8스레드) / 16GB / Windows 11 / MariaDB 10.11.18 / k6 v2.4.0 / **서버·k6 같은 PC** / SQL 출력 끔
커밋: 수정 전 `f2c5b50`, 수정 후 `36c25a2` (재발급 유예 토큰 다중 보관 + 로그인 트랜잭션 READ COMMITTED)

### 로그인 (`login.js`)

수정 후 (`36c25a2`)

| 단계 | VU | 요청 수 | 처리량 (req/s) | p95 (ms) | p99 (ms) | 에러율 (5xx) | 429 비율 | PC CPU |
|---|---|---|---|---|---|---|---|---|
| 1 | 10 | 574 | 8.2 | 173 | 198 | 0% | 0% | 26% |
| 2 | 25 | 1,342 | 19.2 | 376 | 565 | 0% | 0% | 59% |
| 3 | 50 | 2,023 | 28.9 | 1,170 | 1,562 | 0% | 0% | 99% |
| 전체 | - | 4,117 | - | 1,035 | 1,447 | 0% | 0% | - |

수정 전 (`f2c5b50`)

| 단계 | VU | 요청 수 | 처리량 (req/s) | p95 (ms) | p99 (ms) | 에러율 (5xx) | 429 비율 | PC CPU |
|---|---|---|---|---|---|---|---|---|
| 1 | 10 | 561 | 8.0 | 253 | 544 | 0% | 0% | 51% |
| 2 | 25 | 1,280 | 18.3 | 569 | 750 | 0% | 0% | 85% |
| 3 | 50 | 1,040 | 14.9 | 4,801 | 6,905 | 0% | 0% | 100% |
| 전체 | - | 3,019 | - | 3,682 | 5,479 | 0% | 0% | - |

- `login_ok`: 수정 전 99.97% (3,018/3,019, 실패 1건은 데드락 409) → 수정 후 100% (4,117/4,117)
- 합격 기준 `p95 < 800ms` 는 **수정 후에도 미달**. 25 VU 까지는 통과, 50 VU 에서 PC CPU 99% (BCrypt 비교와 k6 가 같은 CPU 사용)
- 수정 전후 p95 차이를 코드 수정 효과로만 볼 수 없다. 같은 10 VU 구간의 CPU 도 51% → 26% 로 달라 측정 당시 PC 상태 차이가 섞여 있다
- 단계 수치는 CSV 를 0–70초 / 70–140초 / 140–210초로 나눠 계산 (램프업 10초 포함). PC CPU 는 `typeperf` 5초 간격 평균

### 재발급 연타 (`refresh.js`)

| 커밋 | VU | BURST | 요청 수 | p95 (ms) | 200 비율 | 401 비율 | 503 비율 | 재로그인 필요 비율 |
|---|---|---|---|---|---|---|---|---|
| 수정 전 `f2c5b50` | 20 | 5 | 3,755 | 380 | 40% | 60% | 0% | 100% |
| 수정 후 `36c25a2` | 20 | 5 | 5,765 | 7.1 | 100% | 0% | 0% | 0% |

- 수정 전 401: 같은 토큰으로 동시 3건 이상이면 재사용 감지 오판 (동시 2건 0%, 3건 33%, 5건 60%). 회귀 테스트 `TokenServiceTest.sameTokenBurst_allAccepted`
- 수정 후 p95 가 크게 낮은 주된 이유는 401 → 재로그인(BCrypt) 반복이 사라진 것이다. 재발급 자체가 50배 빨라진 것은 아니다
- 수정 전에는 시작 시 VU 20개 동시 첫 로그인 39건 중 19건이 데드락 409, 수정 후 20/20 성공. `refresh.js` 는 로그인에 실패하면 다시 시도하므로 39건은 20명이 모두 성공할 때까지의 시도 횟수다. 회귀 테스트 `LoginDeadlockTest`

### 동시 첫 로그인 재측정 (`first-login.js`)

2026-12-24 에 위 표와 다른 장비에서 따로 쟀다. 위 표의 수치와 직접 비교하지 않는다.

- 실행 환경: 클라우드 리눅스 컨테이너, Intel Xeon 2.30GHz 4코어 / 15GB / MariaDB 10.11.20 / JDK 17 / k6 v2.4.0 / 서버·DB·k6 같은 장비. Claude Code 로 실행했다
- 비교한 코드: `f0b7452` 와, 같은 코드에서 로그인 트랜잭션의 `READ_COMMITTED` 만 뺀 것
- 방법: 회차마다 `refresh_token` 을 비우고, 서로 다른 계정 20개로 동시에 한 번씩 로그인한다 (재시도 없음)

| 조건 | 로그인 | 수정 전 실패 (409) | 수정 후 실패 |
|---|---|---|---|
| 서버를 다시 켠 직후, 5회 | 100건 | 75건 (16, 10, 16, 17, 16) | 0건 |
| 켜 둔 채 이어서, 10회 | 200건 | 13건 (4, 1, 3, 2, 1, 1, 0, 0, 1, 0) | 0건 |

- 이어서 반복하기 전 준비 실행 1회(수정 전 17건, 수정 후 0건 실패)는 합계에서 뺐다
- 켠 직후에 실패가 더 많은 이유는 수정 전 코드에 MariaDB 일반 로그를 켜고 따로 확인했다. 기존 기록 DELETE 부터 새 기록 INSERT 까지의 중앙값이 켠 직후 14.8~26.4ms, 이후 1.0~3.5ms 였고, 동시에 겹친 트랜잭션은 최대 10개와 3~5개였다. 잠금을 오래 쥘수록 더 많이 겹쳐 서로 막는다

```powershell
k6 run -e LOADTEST_PASSWORD=$env:LOADTEST_PASSWORD first-login.js
```

### 요청 제한 (`ratelimit.js`)

| 한도 (회/분) | 1~10번째 응답 | 11번째 응답 | Retry-After | 결과 |
|---|---|---|---|---|
| 10 | 200 ×10 | 429 `TOO_MANY_REQUESTS` | 있음 | 통과 |

> 수치는 k6 요약의 `http_req_duration{name:login}`·`{name:refresh}` 와 사용자 지표(`login_ok`, `login_429`, `login_5xx`, `refresh_200`, `refresh_401`, `refresh_503`, `relogin_needed`)에서 옮긴다.
> `login.js` 의 요약은 전체 구간 합계이므로, 단계별 수치는 `--out csv=results/login.csv` 로 내보내 시간대(단계 경계: 1분 10초, 2분 20초, 3분 30초)로 나눠 계산한다.
