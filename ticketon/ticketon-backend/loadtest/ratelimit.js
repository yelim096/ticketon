// 요청 제한 확인: 같은 IP 에서 1분 안에 로그인 11회 → 11번째가 429 인지
// 서버는 요청 제한을 켠 상태(기본 프로필, RATE_LIMIT_LOGIN=10)로 띄운다. loadtest 프로필로 띄우면 실패한다.
// 직전 1분 안에 로그인을 보낸 적이 없어야 한다 (login.js 직후라면 1분 기다린 뒤 실행)
import { check } from 'k6';
import { accountFor, login, requirePassword } from './lib/common.js';

const LIMIT = parseInt(__ENV.LOGIN_LIMIT || '10', 10);

export const options = {
  vus: 1,
  iterations: 1,
  thresholds: {
    checks: ['rate==1'],
  },
};

export function setup() {
  requirePassword();
}

export default function () {
  const account = accountFor(1);
  const statuses = [];
  let last;
  for (let i = 1; i <= LIMIT + 1; i++) {
    last = login(account, { name: `login_${i <= LIMIT ? 'within_limit' : 'over_limit'}` });
    statuses.push(last.status);
  }
  console.log(`로그인 ${LIMIT + 1}회 응답 상태: ${statuses.join(', ')}`);

  check(statuses, {
    [`처음 ${LIMIT}회는 429 가 아님`]: (s) => s.slice(0, LIMIT).every((code) => code !== 429),
    [`${LIMIT + 1}번째는 429`]: (s) => s[LIMIT] === 429,
  });
  check(last, {
    'Retry-After 헤더 있음': (r) => !!r.headers['Retry-After'],
    '응답 code = TOO_MANY_REQUESTS': (r) => {
      try {
        return r.json('code') === 'TOO_MANY_REQUESTS';
      } catch (e) {
        return false;
      }
    },
  });
}
