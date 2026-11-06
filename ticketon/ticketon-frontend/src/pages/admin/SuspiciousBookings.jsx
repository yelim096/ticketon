import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { getSuspiciousMembers } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import useListParams from './useListParams';
import './Admin.css';

/*
관리자 의심 예매 모니터링
- 기간 안에 매크로·되팔이로 의심되는 회원을 보여준다 (판단은 서버, 기준값도 서버가 내려줌)
- 정지는 이 화면에서 하지 않고 [회원 상세](곽예림 님 화면)로 이동해서 한다
- 사유 탭은 서버를 다시 부르지 않고, 받아 온 목록을 화면에서만 거른다
- 기간·사유 탭은 주소에 저장 (?preset=30d&reason=BURST / 직접 고른 기간은 ?preset=custom&from=…&to=…)
  → 회원 상세·예매 내역에 갔다가 뒤로 가기해도 보던 기간·탭 그대로
*/

const MAX_DAYS = 31;   // 서버 AdminSuspiciousService.MAX_DAYS 와 같게

// Date → 'YYYY-MM-DD' (toISOString()은 UTC 기준이라 오전 9시 전에 하루 전 날짜가 나와서 직접 만든다 — SalesStats 와 같은 방식)
const toDateText = (date) => {
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${m}-${d}`;
};
const addDays = (date, n) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + n);

const PRESETS = [
  { key: 'today', label: '오늘', days: 1 },
  { key: '7d', label: '최근 7일', days: 7 },
  { key: '30d', label: '최근 30일', days: 30 },
];

const presetRange = (key) => {
  const today = new Date();
  const { days } = PRESETS.find((p) => p.key === key);
  return { from: toDateText(addDays(today, -(days - 1))), to: toDateText(today) };
};

// 'YYYY-MM-DD' 두 개 사이 날짜 수 (양 끝 포함)
const dayCount = (from, to) => Math.round((new Date(to) - new Date(from)) / 86_400_000) + 1;

const MEMBER_STATUS = { ACTIVE: '정상', SUSPENDED: '정지', WITHDRAWN: '탈퇴' };

export default function SuspiciousBookings() {
  // 주소에 저장된 조건: preset(빠른 선택 '7d' 등, 직접 고르면 'custom') · from/to(직접 고른 기간) · reason(사유 탭)
  const { search: params, update } = useListParams({ preset: '7d', from: '', to: '', reason: '' });
  const savedPreset = PRESETS.some((p) => p.key === params.preset) ? params.preset
    : params.preset === 'custom' && params.from && params.to ? 'custom' : '7d';   // 이상한 값이면 최근 7일

  // 실제로 조회에 쓰는 기간 (빠른 선택이면 오늘 기준으로 계산, 직접 고른 기간이면 주소 값 그대로)
  const search = useMemo(
    () => (savedPreset === 'custom' ? { from: params.from, to: params.to } : presetRange(savedPreset)),
    [savedPreset, params.from, params.to],
  );
  const navigate = useNavigate();
  const [preset, setPreset] = useState(savedPreset === 'custom' ? '' : savedPreset); // 탭 표시 (날짜를 직접 고르면 '')
  const [form, setForm] = useState(search);                  // 입력 중인 기간
  const [reloadKey, setReloadKey] = useState(0);             // 같은 기간으로 다시 눌러도 다시 조회되게

  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const reasonTab = params.reason;                           // '' = 전체, 아니면 사유 코드
  const setReasonTab = (value) => update({ reason: value });

  // 조회 기간이 바뀔 때마다 서버에서 다시 받기
  useEffect(() => {
    let ignore = false;   // 빠르게 기간을 바꿨을 때 늦게 온 예전 응답이 덮어쓰지 않게
    setLoading(true);
    setError('');
    getSuspiciousMembers(search)
      .then((data) => {
        if (ignore) return;
        setResult(data);
      })
      .catch((e) => !ignore && setError(errorText(e)))
      .finally(() => !ignore && setLoading(false));
    return () => { ignore = true; };
  }, [search, reloadKey]);

  // 사유 코드 → 이름 ('MANY_BOOKINGS' → '다량 예매')
  const ruleLabel = useMemo(
    () => Object.fromEntries((result?.rules ?? []).map((r) => [r.type, r.label])),
    [result],
  );

  // 사유별 인원 수 (탭 옆 숫자)
  const reasonCounts = useMemo(() => {
    const counts = {};
    (result?.members ?? []).forEach((m) => m.reasons.forEach((r) => { counts[r] = (counts[r] ?? 0) + 1; }));
    return counts;
  }, [result]);

  const members = (result?.members ?? []).filter((m) => !reasonTab || m.reasons.includes(reasonTab));

  const choosePreset = (key) => {
    setPreset(key);
    setForm(presetRange(key));
    update({ preset: key, from: '', to: '', reason: '' });   // 기간이 바뀌면 사유 탭은 전체로
    setReloadKey((k) => k + 1);
  };

  const changeDate = (name, value) => {
    setPreset('');
    setForm({ ...form, [name]: value });
  };

  const handleSearch = (e) => {
    e.preventDefault();
    if (!form.from || !form.to) {
      alert('조회 기간을 선택해 주세요.');
      return;
    }
    if (dayCount(form.from, form.to) > MAX_DAYS) {
      alert(`조회 기간은 최대 ${MAX_DAYS}일까지 선택할 수 있습니다.`);
      return;
    }
    update({ preset: 'custom', from: form.from, to: form.to, reason: '' });
    setReloadKey((k) => k + 1);   // 같은 기간으로 다시 눌러도 다시 조회됨
  };

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 의심 예매</p>
      <div className="admin-page-header">
        <h1>의심 예매 모니터링</h1>
      </div>

      {/* 기간 선택 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <div className="admin-field">
            빠른 선택
            <div className="admin-tabs admin-sales-presets" role="tablist" aria-label="빠른 기간 선택">
              {PRESETS.map((p) => (
                <button
                  key={p.key}
                  type="button"
                  role="tab"
                  className="admin-tab"
                  aria-selected={preset === p.key}
                  onClick={() => choosePreset(p.key)}
                >
                  {p.label}
                </button>
              ))}
            </div>
          </div>
          <div className="admin-field">
            예매일
            <div className="admin-date-range">
              <input
                type="date"
                aria-label="예매일 시작"
                value={form.from}
                max={form.to || undefined}
                onChange={(e) => changeDate('from', e.target.value)}
              />
              <span>~</span>
              <input
                type="date"
                aria-label="예매일 종료"
                value={form.to}
                min={form.from || undefined}
                onChange={(e) => changeDate('to', e.target.value)}
              />
            </div>
          </div>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">조회</button>
        </form>
      </div>

      {/* 판단 기준 (서버가 내려준 값 그대로) */}
      {result?.rules && (
        <div className="admin-card">
          <div className="admin-card-header">
            <h2 className="admin-card-title">판단 기준</h2>
            <span className="admin-card-hint">하나라도 해당하면 목록에 표시됩니다 · 관리자 계정은 제외</span>
          </div>
          <ul className="admin-card-body admin-suspicious-rules">
            {result.rules.map((r) => (
              <li key={r.type}>
                <span className="status-badge badge-suspicious">{r.label}</span>
                <span>{r.description}</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {/* 목록 */}
      <div className="admin-card">
        <div className="admin-card-header">
          <h2 className="admin-card-title">
            의심 회원 {(result?.members.length ?? 0).toLocaleString()}명
          </h2>
          {result && result.members.length > 0 && (
            <div className="admin-tabs admin-tabs-sm admin-sales-presets" role="tablist" aria-label="사유별 보기">
              <button type="button" role="tab" className="admin-tab" aria-selected={reasonTab === ''} onClick={() => setReasonTab('')}>
                전체
              </button>
              {result.rules.map((r) => (
                <button
                  key={r.type}
                  type="button"
                  role="tab"
                  className="admin-tab"
                  aria-selected={reasonTab === r.type}
                  onClick={() => setReasonTab(r.type)}
                >
                  {r.label} {reasonCounts[r.type] ?? 0}
                </button>
              ))}
            </div>
          )}
        </div>

        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}

        {!loading && !error && (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>회원</th>
                  <th>의심 사유</th>
                  <th className="text-right">예매 시도</th>
                  <th className="text-right">확정</th>
                  <th className="text-right">직접 취소</th>
                  <th className="text-right">미결제 만료</th>
                  <th>한 회차 최대 좌석</th>
                  <th className="text-center">10분 내 최대</th>
                  <th className="text-center">마지막 예매</th>
                  <th className="text-center">바로가기</th>
                </tr>
              </thead>
              <tbody>
                {members.length === 0 ? (
                  <tr>
                    <td colSpan={10} className="admin-empty">
                      {reasonTab ? '이 사유에 해당하는 회원이 없습니다.' : '이 기간에 의심되는 예매가 없습니다.'}
                    </td>
                  </tr>
                ) : (
                  members.map((m) => (
                     <tr
                      key={m.memberId}
                      className="is-clickable"
                      onClick={() => navigate(`/admin/members/${m.memberId}`)}
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && e.target === e.currentTarget) navigate(`/admin/members/${m.memberId}`);
                      }}
                    >
                      <td>
                        <div className="cell-main">
                          {m.loginId}
                          {m.memberStatus !== 'ACTIVE' && (
                            <span className="status-badge status-cancelled admin-suspicious-member-status">
                              {MEMBER_STATUS[m.memberStatus] ?? m.memberStatus}
                            </span>
                          )}
                        </div>
                        <div className="cell-sub">{m.name}</div>
                      </td>
                      <td>
                        <div className="admin-suspicious-reasons">
                          {m.reasons.map((r) => (
                            <span key={r} className="status-badge badge-suspicious">{ruleLabel[r] ?? r}</span>
                          ))}
                        </div>
                      </td>
                      <td className="text-right nowrap"><strong>{m.bookingCount}</strong>건</td>
                      <td className="text-right nowrap">{m.confirmedCount}건</td>
                      <td className="text-right nowrap">{m.memberCancelCount}건</td>
                      <td className="text-right nowrap">{m.expiredCount}건</td>
                      <td>
                        {m.maxSeatsInSchedule > 0 ? (
                          <>
                            <div className="cell-main">{m.maxSeatsInSchedule}석 · {m.maxSeatsPerformance ?? '-'}</div>
                            <div className="cell-sub">{formatDateTime(m.maxSeatsStartAt)}</div>
                          </>
                        ) : (
                          '-'
                        )}
                      </td>
                      <td className="text-center nowrap">{m.maxBurstCount > 0 ? `${m.maxBurstCount}건` : '-'}</td>
                      <td className="text-center nowrap">{formatDateTime(m.lastBookingAt)}</td>
                      <td className="text-center nowrap" onClick={(e) => e.stopPropagation()}>
                        {/* 예매 관리 화면의 "이 회원 예매만 보기" 주소 (?memberId=&member=) 를 그대로 사용 */}
                        <Link
                          className="admin-btn admin-btn-text"
                          to={`/admin/bookings?memberId=${m.memberId}&member=${encodeURIComponent(m.loginId)}`}
                        >
                          예매 내역
                        </Link>
                        <Link className="admin-btn admin-btn-outline" to={`/admin/members/${m.memberId}`}>
                          회원 상세
                        </Link>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  );
}