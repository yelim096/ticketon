/*
예전 axios 인스턴스 (호환용)
- 예전에는 localStorage 의 accessToken 을 Bearer 헤더로 붙이는 별도 인스턴스였다.
  지금 백엔드는 HttpOnly 쿠키 + CSRF 로 인증하므로, 이 파일도 api.js 의 같은 인스턴스를 그대로 내보낸다.
  → baseURL "/api"(vite 프록시), 쿠키 전송, 변경 요청의 X-XSRF-TOKEN, 401 시 토큰 재발급이 모든 서비스에 똑같이 적용된다.
- 기존 코드 호환:
    import axiosInstance from '../api/axiosInstance';   // axiosInstance.get(...) 그대로 사용 가능
    import { request } from '../api/axiosInstance';     // request(url, { method, body, params }) → 응답 data
*/
import { api } from "./api";

const axiosInstance = api;

/**
 * fetch 와 비슷한 모양으로 부르는 도우미 (services/*Service.js 에서 사용)
 * @param url    "/bookings" 처럼 /api 뒤 경로
 * @param method "GET"(기본) | "POST" | "PUT" | "PATCH" | "DELETE"
 * @param body   보낼 데이터. 객체 또는 JSON 문자열 모두 가능
 * @param params 쿼리 파라미터 객체
 * @returns 공통 응답 { success, data } 이면 data, 아니면 응답 본문 그대로
 */
export async function request(url, { method = "GET", body, params } = {}) {
    const data = typeof body === "string" ? JSON.parse(body) : body;
    const res = await api.request({ url, method, data, params });
    const payload = res.data;
    return payload && typeof payload === "object" && "success" in payload ? payload.data : payload;
}

export default axiosInstance;