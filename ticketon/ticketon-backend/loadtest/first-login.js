// 동시 첫 로그인: 가상 사용자 20명이 서로 다른 계정으로 한 번씩만 로그인한다 (재시도 없음)
import { Counter } from 'k6/metrics';
import { accountFor, login, requirePassword } from './lib/common.js';
const ok = new Counter('ok'), conflict = new Counter('conflict_409'), other = new Counter('other');
export const options = { scenarios: { first: { executor: 'per-vu-iterations', vus: 20, iterations: 1 } } };
export function setup() { requirePassword(); }
export default function () {
  const r = login(accountFor(__VU));
  (r.status === 200 ? ok : r.status === 409 ? conflict : other).add(1);
}
export function handleSummary(d) {
  const c = (n) => (d.metrics[n] ? d.metrics[n].values.count : 0);
  return { stdout: `ok=${c('ok')} 409=${c('conflict_409')} other=${c('other')}\n` };
}
