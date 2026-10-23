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
});

// 응답 형식이 다를 때 보여줄 안내 (8080 에 다른 서버가 떠 있거나 vite 프록시가 적용되지 않은 경우)
const WRONG_SERVER =
    "TicketOn 백엔드의 응답이 아닙니다. 8080 포트에서 TicketOn 백엔드가 실행 중인지, vite.config.js 의 /api 프록시가 적용됐는지 확인해주세요.";

// 원인 확인용: 실제로 받은 응답 앞부분
const preview = (data) =>
    (typeof data === "string" ? data : JSON.stringify(data) ?? "(빈 응답)").replace(/\s+/g, " ").slice(0, 120);

let token = null;
let csrfPromise = null;
let refreshPromise = null;

api.interceptors.request.use(async (config) => {
    if (!["get", "head", "options"].includes(config.method?.toLowerCase())) {
        // 변경 요청(POST·PUT·PATCH·DELETE)마다 CSRF 토큰을 받아 X-XSRF-TOKEN 헤더에 넣는다.
        // `??=` : 변수 값이 null 또는 undefined 일 때만 새 값을 저장 (동시에 여러 요청이 와도 토큰 요청은 한 번)
        csrfPromise ??= api.get("/auth/csrf").then(({ data }) => {
            // TicketOn 백엔드 공통 응답 { success, code, data: { token } } 이 아니면 다른 서버가 응답한 것
            if (!data?.data?.token) throw new Error(`${WRONG_SERVER} [받은 응답: ${preview(data)}]`);
            token = data.data.token;
        }).finally(() => { csrfPromise = null; });
        await csrfPromise;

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
    refreshPromise ??= api.post("/auth/refresh")
        .then(({ data }) => {
            if (data?.data?.refreshed === false) return null; // 로그인 전
            // _retry: true → 이 요청이 401 이어도 아래 인터셉터가 다시 refresh 하지 않게 한다
            return api.get("/members/me", { _retry: true });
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
*/
export async function restoreLogin() {
    try {
        await refresh();
    } catch (e) {
        // 401 = 로그인이 만료됨 (정상). 그 밖의 오류는 서버 연결·설정 문제
        if (e.response?.status !== 401) console.error("로그인 복원 실패:", e.message, e);
    }
}

api.interceptors.response.use(
    (r) => r,
    async (error) => {
        const config = error.config;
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
                if (e.response?.status === 401) useAuth.getState().logout();
                return Promise.reject(error);
            }
        }
        return Promise.reject(error);
    },
);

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
인증번호 발송·확인 (회원가입, 비밀번호 찾기, 전화번호 변경에서 공용)
purpose: "signup" | "password-reset" | "phone-change"   (password-reset 은 EMAIL·SMS 모두 가능)
type   : "EMAIL" | "SMS"
*/
// params: 쿼리 파라미터 (비밀번호 찾기는 { id: 아이디 } 를 함께 보내 아이디에 등록된 정보인지 확인)
export async function sendCode(purpose, type, target, params) {
    const { data } = await api.post(`/auth/verifications/${purpose}`, {
        verificationType: type,
        verificationTarget: target,
    }, params ? { params } : undefined);
    return data.data; // { expiresAt, resendCount, ... }
}

export async function confirmCode(type, target, code) {
    await api.post("/auth/verifications/confirm", {
        verificationType: type,
        verificationTarget: target,
        verificationCode: code,
    });
}

// 서버 메시지 → (서버가 응답했지만 메시지가 없으면) 상태코드 → (직접 만든 오류면) 그 메시지 → 연결 오류
export const errorText = (e) =>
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
