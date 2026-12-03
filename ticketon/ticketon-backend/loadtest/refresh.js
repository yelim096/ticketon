// 재발급 연타 테스트: 같은 refresh 토큰으로 POST /api/auth/refresh 를 동시에 여러 번 (새로고침 연타 재현)
// - VU 마다 자기 계정으로 한 번 로그인한 뒤, 매 반복마다 BURST 개를 동시에 보낸다
// - FORCE_ROTATE=1(기본)이면 access_token 쿠키를 지우고 보내 매번 토큰 교체(행 잠금 경쟁)가 일어나게 한다
// 측정: 200·401·503 비율, p95
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';
import { BASE_URL, accountFor, jsonHeaders, login, requirePassword } from './lib/common.js';

const BURST = parseInt(__ENV.BURST || '5', 10);
const FORCE_ROTATE = (__ENV.FORCE_ROTATE || '1') === '1';

const refresh200 = new Rate('refresh_200');
const refresh401 = new Rate('refresh_401');   // 0 이어야 정상 (유예 30초 안의 연타는 모두 받아 줘야 함)
const refresh503 = new Rate('refresh_503');   // 잠금 대기 3초 초과 (REQUEST_BUSY)
const relogin = new Rate('relogin_needed');   // 401 뒤 다시 로그인해야 했던 반복 비율

export const options = {
  scenarios: {
    refresh_burst: {
      executor: 'constant-vus',
      vus: parseInt(__ENV.VUS || '20', 10),
      duration: __ENV.DURATION || '1m',
    },
  },
  thresholds: {
    'http_req_duration{name:refresh}': ['p(95)<800'],
    refresh_401: ['rate<0.01'],
    refresh_503: ['rate<0.01'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  requirePassword();
}

let loggedIn = false;

export default function () {
  if (!loggedIn) {
    const res = login(accountFor(__VU));
    loggedIn = check(res, { 'login 200': (r) => r.status === 200 });
    if (!loggedIn) {
      sleep(1);
      return;
    }
  }

  const jar = http.cookieJar();
  if (FORCE_ROTATE) {
    jar.delete(`${BASE_URL}/api/`, 'access_token');
  }

  const headers = jsonHeaders();
  const requests = [];
  for (let i = 0; i < BURST; i++) {
    requests.push({
      method: 'POST',
      url: `${BASE_URL}/api/auth/refresh`,
      body: null,
      params: { headers, tags: { name: 'refresh' }, responseCallback: http.expectedStatuses(200) },
    });
  }
  const responses = http.batch(requests);

  let anyUnauthorized = false;
  for (const res of responses) {
    refresh200.add(res.status === 200);
    refresh401.add(res.status === 401);
    refresh503.add(res.status === 503);
    anyUnauthorized = anyUnauthorized || res.status === 401;
  }
  check(responses, { 'all refresh 200': (rs) => rs.every((r) => r.status === 200) });

  // 401 이면 로그인 기록이 지워졌을 수 있으므로 다음 반복에서 다시 로그인한다
  relogin.add(anyUnauthorized);
  if (anyUnauthorized) {
    loggedIn = false;
  }

  sleep(1);
}
