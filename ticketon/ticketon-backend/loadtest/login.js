// 로그인 부하 테스트: VU 10 → 25 → 50 으로 늘리며 단계마다 1분씩 POST /api/auth/login
// 실행: loadtest/README.md 참고 (서버는 loadtest 프로필로 띄워 요청 제한을 끈다)
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';
import { accountFor, login, requirePassword } from './lib/common.js';

const loginOk = new Rate('login_ok');          // 200 비율
const login429 = new Rate('login_429');        // 요청 제한(429) 비율 — loadtest 프로필이면 0 이어야 함
const login5xx = new Rate('login_5xx');        // 서버 오류 비율

export const options = {
  scenarios: {
    login_ramp: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '10s', target: 10 },
        { duration: '1m', target: 10 },
        { duration: '10s', target: 25 },
        { duration: '1m', target: 25 },
        { duration: '10s', target: 50 },
        { duration: '1m', target: 50 },
        { duration: '10s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    'http_req_duration{name:login}': ['p(95)<800'],
    login_ok: ['rate>0.99'],
    login_5xx: ['rate<0.01'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  requirePassword();
}

export default function () {
  const res = login(accountFor(__VU));

  loginOk.add(res.status === 200);
  login429.add(res.status === 429);
  login5xx.add(res.status >= 500);
  check(res, { 'login 200': (r) => r.status === 200 });

  sleep(1);
}
