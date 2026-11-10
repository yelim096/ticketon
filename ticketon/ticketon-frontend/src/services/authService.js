import { api, logout } from "../api/api";
import { authPaths } from "../api/endpoints";

/*
인증 API (로그인·회원가입·비밀번호 찾기·인증번호·보안문자)
반환값은 axios 응답 그대로다 → 화면에서 const { data } = await login(...); data.data 로 꺼낸다.
(로그인 유지용 refresh · restoreLogin · logout 은 axios 인터셉터와 붙어 있어 api/api.js 에 있다. logout 은 여기서도 내보낸다)
*/
export { logout };

// 보안문자가 필요할 때(실패 5회 이상)만 captcha = { captchaId, answer } 를 헤더로 함께 보낸다
const loginTo = (path, { id, password }, captcha) =>
    api.post(
        path,
        { id, password },
        captcha ? { headers: { "X-Captcha-Id": captcha.captchaId, "X-Captcha-Answer": captcha.answer } } : undefined
    );

// 회원 로그인 (관리자 계정은 ADMIN_LOGIN_REQUIRED)
export const login = (form, captcha) => loginTo(authPaths.login, form, captcha);

// 관리자 로그인 (ADMIN 계정만, 일반 회원 계정은 LOGIN_FAILED)
export const adminLogin = (form, captcha) => loginTo(authPaths.adminLogin, form, captcha);

// 로그인 보안문자 발급 → data.data = { captchaId, image, expiresInSeconds }
export const getLoginCaptcha = () => api.get(authPaths.captcha);

// 아이디 사용 가능 여부 → data.data = { available }
export const checkIdAvailable = (id) => api.get(authPaths.idAvailability, { params: { id } });

// 회원가입 (MemberDto: id, password, name, email 또는 phone, 주소(선택), 약관 동의)
export const signup = (body) => api.post(authPaths.signup, body);

// 비밀번호 찾기 → 새 비밀번호 설정 { id, password, email 또는 phone }
export const resetPassword = (body) => api.post(authPaths.passwordReset, body);

/*
인증번호 발송·확인 (회원가입, 비밀번호 찾기, 이메일·전화번호 변경에서 공용)
purpose: "signup" | "password-reset" | "email-change" | "phone-change"
type   : "EMAIL" | "SMS"
params : 쿼리 파라미터 (비밀번호 찾기는 { id: 아이디 } 를 함께 보내 그 아이디에 등록된 정보인지 확인)
*/
export async function sendCode(purpose, type, target, params) {
    const { data } = await api.post(authPaths.verification(purpose), {
        verificationType: type,
        verificationTarget: target,
    }, params ? { params } : undefined);
    return data.data; // { expiresAt, resendCount, ... }
}

export async function confirmCode(type, target, code) {
    await api.post(authPaths.verificationConfirm, {
        verificationType: type,
        verificationTarget: target,
        verificationCode: code,
    });
}
