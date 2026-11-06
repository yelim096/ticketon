import axios from "axios";
import { useAuth } from "./store";

/*
백엔드 공통 응답 형식
성공: { success: true,  code: "SUCCESS",      message: null,   data: {...} }
실패: { success: false, code: "LOGIN_FAILED", message: "이메일 또는 ...", data: null 또는 추가 정보 }
→ 성공 데이터는 res.data.data, 실패 메시지는 e.response.data.message
*/
export const api = axios.create({
    baseURL: "/api",
    timeout: 10000,
    withCredentials: true, // HttpOnly 쿠키(access_token, refresh_token) 전송
    // axios 는 기본으로 XSRF-TOKEN 쿠키를 직접 읽어 X-XSRF-TOKEN 헤더를 '덮어쓴다'.
    // 쿠키가 여러 개 남아 있으면 엉뚱한 값이 들어가 CSRF_TOKEN_INVALID 가 되므로 끄고,
    // 아래 요청 인터셉터가 서버(/auth/csrf)에서 받은 토큰만 넣는다. (지우지 말 것)
    withXSRFToken: false,
    xsrfCookieName: null,
});

// 응답 형식이 다를 때 보여줄 안내 (8080 에 다른 서버가 떠 있거나 vite 프록시가 적용되지 않은 경우)
const WRONG_SERVER =
    "TicketOn 백엔드의 응답이 아닙니다. 8080 포트에서 TicketOn 백엔드가 실행 중인지, vite.config.js 의 /api 프록시가 적용됐는지 확인해주세요.";

// 원인 확인용: 실제로 받은 응답 앞부분
const preview = (data) =>
    (typeof data === "string" ? data : JSON.stringify(data) ?? "(빈 응답)").replace(/\s+/g, " ").slice(0, 120);

let token = null; // 서버(/auth/csrf)가 알려 준 CSRF 토큰. 변경 요청의 X-XSRF-TOKEN 헤더에 넣는다
let csrfPromise = null;
// 브라우저의 XSRF-TOKEN 쿠키 값 (서버가 비교하는 값 그 자체). 없으면 null
function readCsrfCookie() {
    const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
    return match ? decodeURIComponent(match[1]) : null;
}
let refreshPromise = null;

// 다른 탭이나 서버 응답에서 CSRF 쿠키가 갱신될 수 있으므로 메모리 캐시보다
// 현재 브라우저에 저장된 쿠키 값을 우선 사용한다.
function readCsrfCookie() {
    const entry = document.cookie.split(";").map((part) => part.trim())
        .find((part) => part.startsWith("XSRF-TOKEN="));
    if (!entry) return null;
    try {
        return decodeURIComponent(entry.slice("XSRF-TOKEN=".length));
    } catch {
        return entry.slice("XSRF-TOKEN=".length);
    }
}

// 로그인 확인(refresh·내 정보) 응답을 기다리는 최대 시간. 넘으면 하얀 화면에서 멈추지 않고 서버 연결 오류 화면을 보여 준다
const RESTORE_TIMEOUT_MS = 10000;

// CSRF 토큰 받기 (동시에 여러 요청이 와도 서버 요청은 한 번)
// `??=` : 변수 값이 null 또는 undefined 일 때만 새 값을 저장
function loadCsrfToken() {
    csrfPromise ??= api.get("/auth/csrf").then(({ data }) => {
        // TicketOn 백엔드 공통 응답 { success, code, data: { token } } 이 아니면 다른 서버가 응답한 것
        if (!data?.data?.token) throw new Error(`${WRONG_SERVER} [받은 응답: ${preview(data)}]`);
        token = data.data.token;
    }).finally(() => { csrfPromise = null; });
    return csrfPromise;
}

/*
CSRF 토큰 처리 (변경 요청 POST·PUT·PATCH·DELETE)
- 헤더에는 서버(/auth/csrf)가 알려 준 토큰만 넣는다. 브라우저 쿠키(document.cookie)는 읽지 않는다.
  /auth/csrf 는 서버가 그 요청에서 실제로 받은 XSRF-TOKEN 쿠키 기준의 값을 돌려주므로,
  옛 쿠키가 여러 개 남아 있거나 다른 탭이 쿠키를 바꿔도 서버가 비교하는 값과 같다.
- 처음 한 번만 받아 두고 계속 쓴다. 서버가 CSRF_TOKEN_INVALID 로 거절하면
  아래 응답 인터셉터가 토큰을 비우고 새로 받아 그 요청을 한 번만 다시 보낸다.
*/
api.interceptors.request.use(async (config) => {
    if (!["get", "head", "options"].includes(config.method?.toLowerCase())) {
        if (!token) await loadCsrfToken();
        config.headers["X-XSRF-TOKEN"] = token;
    }

    return config;
});

/*
로그인 상태 복원·연장:
1) POST /auth/refresh → refresh_token 쿠키로 새 access·refresh 토큰 쿠키 발급
   쿠키가 없으면(로그인 전) 서버가 { refreshed: false } 를 주고 → null 반환 (비로그인)
2) GET /members/me   → 회원 정보를 받아 store 에 저장하고 반환
여러 곳에서 동시에 불러도 서버 요청은 한 번만 한다. (이미 쓴 refresh 토큰은 서버가 거부하므로)
*/
export function refresh() {
    refreshPromise ??= api.post("/auth/refresh", null, { timeout: RESTORE_TIMEOUT_MS })
        .then(({ data }) => {
            if (data?.data?.refreshed === false) return null; // 로그인 전
            // _retry: true → 이 요청이 401 이어도 아래 인터셉터가 다시 refresh 하지 않게 한다
            return api.get("/members/me", { _retry: true, timeout: RESTORE_TIMEOUT_MS });
        })
        .then((res) => {
            if (res === null) {
                useAuth.getState().logout();
                return null;
            }
            const { data } = res;
            if (!data?.data?.memberId) throw new Error(`${WRONG_SERVER} [받은 응답: ${preview(data)}]`);
            useAuth.getState().login(data.data);
            return data.data;
        })
        .finally(() => { refreshPromise = null; });
    return refreshPromise;
}

/*
앱 시작 시 로그인 상태 복원 (AppRouter 에서 한 번 호출)
쿠키가 남아 있으면 user 를 store 에 넣고, 로그인 전이면 비로그인 상태로 시작한다.
반환값: null = 정상(로그인·비로그인), "network" = 서버에 연결할 수 없음, "500" = 서버 오류
       → AppRouter 가 서버 문제일 때만 에러 화면을 보여 준다.
*/
export async function restoreLogin() {
    try {
        try {
            await refresh();
        } catch (e) {
            // 새로고침을 연타하면 직전 페이지의 요청과 겹쳐 잠깐 실패할 수 있다 (409 동시 처리, 시간 초과·연결 끊김)
            // → 잠시 뒤 한 번만 다시 확인한다. 401(로그인 만료)은 다시 해도 같으므로 바로 넘긴다
            if (e.response?.status === 401 || (e.response && e.response.status !== 409)) throw e;
            await new Promise((resolve) => setTimeout(resolve, 500));
            await refresh();
        }
        return null;
    } catch (e) {
        // 401 = 로그인이 만료됨 (정상). 그 밖의 오류는 서버 연결·설정 문제
        if (e.response?.status === 401) return null;
        console.error("로그인 복원 실패:", e.message, e);
        if (!e.response) return "network";
        if (e.response.status < 500) return null;
        // 우리 백엔드는 항상 { success, code } 로 답한다 → 그 형식이 아니면 프록시(Vite·nginx)가 백엔드에 연결하지 못한 것
        return e.response.data?.code ? "500" : "network";
    }
}

api.interceptors.response.use(
    (r) => r,
    async (error) => {
        const config = error.config;
        // CSRF 토큰이 바뀌었거나 만료됨 → 새 토큰으로 한 번만 다시 보낸다
        if (error.response?.status === 403 && error.response.data?.code === "CSRF_TOKEN_INVALID" &&
            config && !config._csrfRetry) {
            config._csrfRetry = true;
            // 서버가 403 응답에 '이 요청에서 받아 줄 토큰'(data.token)을 담아 준다 → 그 값으로 다시 보낸다
            // (없으면 /auth/csrf 로 새로 받는다)
            token = error.response.data?.data?.token ?? null;
            if (!token) {
                try {
                    await loadCsrfToken();
                } catch {
                    return Promise.reject(error);
                }
            }
            return api(config);
        }
        // 401(토큰 만료·강제 로그아웃 등)이면 refresh 후 원래 요청을 한 번만 다시 보낸다.
        // config._retry: 같은 요청을 여러 번 재시도하지 않도록 표시하는 사용자 정의 플래그
        // /auth/ 요청(로그인·refresh 등)은 재시도하지 않는다.
        if (error.response?.status === 401 && config && !config._retry &&
            !config.url.startsWith("/auth/")) {
            config._retry = true;
            try {
                if (!(await refresh())) {
                    // 로그인 쿠키가 없음 → 비로그인 상태로 원래 오류 전달
                    return Promise.reject(error);
                }
                return await api(config);
            } catch (e) {
                if (e.response?.status === 401) {
                    const wasLoggedIn = Boolean(useAuth.getState().user);
                    useAuth.getState().logout();
                    if (wasLoggedIn) notifySessionEnded();
                }
                return Promise.reject(error);
            }
        }
        return Promise.reject(error);
    },
);

/*
로그인이 끊겼을 때 한 번만 안내 (동시에 실패한 요청이 여러 개여도 알림은 한 번)
같은 아이디로 다른 기기에서 로그인하면 서버가 이 기기의 로그인 기록을 지운다 (동시 로그인 불가).
*/
let sessionNoticeShown = false;
function notifySessionEnded() {
    if (sessionNoticeShown) return;
    sessionNoticeShown = true;
    setTimeout(() => { sessionNoticeShown = false; }, 3000);
    alert("다른 기기에서 같은 아이디로 로그인했거나 로그인 시간이 만료되어 로그아웃되었습니다.\n다시 로그인해 주세요.");
}

export async function logout() {
    if (refreshPromise) {
        try { await refreshPromise; } catch { /* 서버 로그아웃으로 쿠키를 정리한다. */ }
    }
    try {
        await api.post("/auth/logout");
    } finally {
        useAuth.getState().logout();
    }
}

/*
로그인 유지: access_token(30분)이 끝나기 전에 미리 갱신해서 401 이 생기지 않게 한다.
- 4분마다 /auth/refresh 호출 → 서버는 access 가 5분 넘게 남았으면 그대로 두고, 5분 이하일 때만 새로 발급한다.
- 탭을 다시 열었을 때(절전·다른 탭에 오래 있다가 돌아온 경우)도 바로 한 번 확인한다.
- 로그인 상태일 때만 동작한다.
*/
const KEEP_ALIVE_MS = 4 * 60 * 1000;
let keepAliveTimer = null;

function keepAlive() {
    if (!useAuth.getState().user) return;
    refresh().catch((e) => {
        // refresh 토큰도 끝났거나 다른 기기에서 로그인함 → 로그아웃 처리
        if (e.response?.status === 401) {
            useAuth.getState().logout();
            notifySessionEnded();
        }
    });
}

useAuth.subscribe((state) => {
    if (state.user && !keepAliveTimer) {
        keepAliveTimer = setInterval(keepAlive, KEEP_ALIVE_MS);
    } else if (!state.user && keepAliveTimer) {
        clearInterval(keepAliveTimer);
        keepAliveTimer = null;
    }
});

document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") keepAlive();
});

// 인증번호 발송·확인(sendCode · confirmCode)은 services/authService.js 로 옮겼다

// 검증 실패(INVALID_INPUT)는 칸별 메시지 중 첫 번째를 덧붙인다 → 칸 아래 안내를 아직 연결하지 않은 화면도 무엇이 틀렸는지 알 수 있게
function withFieldDetail(e) {
    const body = e.response?.data;
    const fields = body?.code === "INVALID_INPUT" && body.data && typeof body.data === "object" ? Object.values(body.data) : [];
    return fields.length ? `${body.message} (${fields[0]})` : "";
}

// 서버 메시지 → (서버가 응답했지만 메시지가 없으면) 상태코드 → (직접 만든 오류면) 그 메시지 → 연결 오류
export const errorText = (e) =>
    withFieldDetail(e) ||
    e.response?.data?.message ||
    (e.response ? `요청을 처리하지 못했습니다. (HTTP ${e.response.status})` : null) ||
    (!e.isAxiosError && e.message) ||
    "서버 연결을 확인해주세요.";

/*
안내 메시지 종류 — <Message text={...} /> 에 문자열을 넘기면 오류(빨강), 아래 함수로 감싸면 다른 색으로 표시
  notice.info("인증번호를 보냈습니다.")      → 회색 안내
  notice.success("사용할 수 있는 아이디입니다.") → 초록 완료
*/
export const notice = {
    info: (text) => ({ text, tone: "info" }),
    success: (text) => ({ text, tone: "success" }),
};

// 인증번호를 보내기 전에 이메일·휴대폰 형식을 확인하고, 틀리면 칸에 맞는 안내 문구를 돌려준다 (맞으면 "")
export function contactFormatError(type, value) {
    if (type === "EMAIL") {
        return /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test((value ?? "").trim())
            ? "" : "이메일 주소를 정확히 입력해주세요. (예: name@example.com)";
    }
    return /^01[0-9]{8,9}$/.test((value ?? "").replace(/\D/g, ""))
        ? "" : "휴대폰 번호를 정확히 입력해주세요. (예: 010-1234-5678)";
}

/* 입력값 규칙 (백엔드 검증과 같음) — input 의 pattern 속성에 사용 */
// 아이디: 영문으로 시작, 영문·숫자·밑줄(_) 4~20자 (서버에서 소문자로 저장)
export const ID_PATTERN = "[A-Za-z][A-Za-z0-9_]{3,19}";
// 비밀번호: 8~20자, 영문·숫자·특수문자 각 1자 이상, 공백 불가
export const PASSWORD_PATTERN = "(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d\\s])\\S{8,20}";
// 이름: 한글·영문 2~20자, 숫자·공백·특수문자 불가 (회원가입·회원정보 수정·관리자 수정 공용)
// 화면·API 에서는 name, DB 에는 기존 member.nickname 칸에 저장한다
export const NAME_PATTERN = "[가-힣A-Za-z]{2,20}";
const NAME_CHARS = /^[가-힣A-Za-z]+$/;
// 이름 형식 안내 문구. 통과하면 ""
export function nameError(value) {
    const name = (value ?? "").trim();
    if (name.length < 2 || name.length > 20) return "이름은 2~20자로 입력해 주세요.";
    if (!NAME_CHARS.test(name)) return "이름은 한글 또는 영문으로만 입력해 주세요. (숫자·공백·특수문자 불가)";
    return "";
}
// 휴대폰: 010-1234-5678 또는 01012345678
export const PHONE_PATTERN = "01[0-9]-?[0-9]{3,4}-?[0-9]{4}";

// 입력 중 하이픈 자동 삽입: '01012345678' → '010-1234-5678'
export function formatPhone(value) {
    const d = (value ?? "").replace(/\D/g, "").slice(0, 11);
    if (d.length < 4) return d;
    if (d.length < 8) return `${d.slice(0, 3)}-${d.slice(3)}`;
    if (d.length < 11) return `${d.slice(0, 3)}-${d.slice(3, 6)}-${d.slice(6)}`;
    return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`;
}

// '2026-10-20T15:04:05.123' → '2026.10.20 15:04'
export const formatDateTime = (v) => (v ? `${v.slice(0, 10).replaceAll("-", ".")} ${v.slice(11, 16)}` : "-");
