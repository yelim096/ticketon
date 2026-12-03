// 부하 테스트 공통 도우미 (k6)
// 계정·비밀번호는 코드나 README 에 적지 않고 환경변수로만 받는다.
import http from 'k6/http';

export const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

// 테스트 계정: LOADTEST_ID_PREFIX + 3자리 번호 (예: loadtest001 ~ loadtest050), 비밀번호는 모두 같음
const ID_PREFIX = __ENV.LOADTEST_ID_PREFIX || 'loadtest';
const ACCOUNT_COUNT = parseInt(__ENV.LOADTEST_ACCOUNT_COUNT || '50', 10);
const PASSWORD = __ENV.LOADTEST_PASSWORD;

export function requirePassword() {
  if (!PASSWORD) {
    throw new Error('LOADTEST_PASSWORD 환경변수를 지정하세요 (예: k6 run -e LOADTEST_PASSWORD=... login.js)');
  }
}

/** VU 번호로 계정을 고른다. 동시 로그인 불가 정책이라 VU 마다 다른 계정을 쓰는 것이 좋다 */
export function accountFor(vu) {
  const index = ((vu - 1) % ACCOUNT_COUNT) + 1;
  return { id: `${ID_PREFIX}${String(index).padStart(3, '0')}`, password: PASSWORD };
}

/** XSRF-TOKEN 쿠키 값. 없으면 GET /api/auth/csrf 로 받아 온다 */
export function xsrfToken() {
  const jar = http.cookieJar();
  let cookies = jar.cookiesForURL(`${BASE_URL}/api/auth/`);
  if (!cookies['XSRF-TOKEN'] || cookies['XSRF-TOKEN'].length === 0) {
    http.get(`${BASE_URL}/api/auth/csrf`, { tags: { name: 'csrf' } });
    cookies = jar.cookiesForURL(`${BASE_URL}/api/auth/`);
  }
  const values = cookies['XSRF-TOKEN'] || [];
  return values.length > 0 ? values[values.length - 1] : '';
}

/** 상태를 바꾸는 요청(POST)에 붙일 헤더 */
export function jsonHeaders() {
  return {
    'Content-Type': 'application/json',
    'X-XSRF-TOKEN': xsrfToken(),
  };
}

/** POST /api/auth/login. 응답을 그대로 돌려준다 (쿠키는 VU 쿠키 저장소에 자동 저장) */
export function login(account, tags = { name: 'login' }) {
  return http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ id: account.id, password: account.password }),
    { headers: jsonHeaders(), tags, responseCallback: http.expectedStatuses(200) },
  );
}
