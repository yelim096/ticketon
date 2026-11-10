import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { errorText, formatDateTime } from '../../api/api';
import { getDashboardOperations } from '../../services/adminService';

/*
 * 대시보드 "오늘 운영" 영역 (AdminDashboard 의 KPI 카드 아래).
 *  1) 처리할 일: 환불 대기 · 답변 대기 문의 · 결제 대기 · 환불 덜 끝난 취소 회차 · 좌석 없는 예정 회차
 *  2) 오늘 공연 회차: 좌석 판매율 막대 · 남은 좌석 · 입장률 → [좌석] / [입장 확인]
 *     처음엔 3개만 보이고 [더보기]로 나머지를 펼친다 (대시보드가 너무 길어지지 않게)
 *  3) 확인이 필요한 회차 목록
 * 환불 대기·답변 대기 수는 이미 받아 온 대시보드 값(dashboard)을 그대로 쓴다
 */

const ATTENTION_LABEL = {
  REFUND_REMAINING: '환불 미완료',
  NO_SEATS: '좌석 없음',
};

const percent = (part, whole) => (whole > 0 ? Math.round((part * 100) / whole) : 0);

const PREVIEW_COUNT = 3;   // 오늘 회차를 처음에 몇 개까지 보여 줄지

export default function DashboardOperations({ dashboard }) {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [expanded, setExpanded] = useState(false);   // [더보기]로 오늘 회차 전부 펼침

  const load = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      setData(await getDashboardOperations());
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // 처리할 일 (0건이면 회색, 1건 이상이면 빨간 강조)
  const todos = [
    { label: '환불 대기', count: dashboard.cancelPendingCount, to: '/admin/bookings?status=CANCELLED&paymentStatus=PAID', hint: '취소됐는데 결제가 아직 환불되지 않음' },
    { label: '답변 대기 문의', count: dashboard.waitingInquiryCount, to: '/admin/inquiries?status=WAITING' },
    { label: '결제 대기 예매', count: data?.pendingPaymentCount, to: '/admin/bookings?status=PENDING', hint: '결제 화면에 있거나 기한 만료 처리 전' },
    { label: '환불 미완료 취소 회차', count: data?.refundRemainingCount, hint: '아래 목록의 [회차]에서 [환불 확인]' },
    { label: '좌석 없는 회차 (14일 내)', count: data?.noSeatScheduleCount, hint: '회원이 예매할 수 없음' },
  ];

  const schedules = data?.schedules ?? [];
  const visibleSchedules = expanded ? schedules : schedules.slice(0, PREVIEW_COUNT);
  const hiddenCount = schedules.length - PREVIEW_COUNT;
  const attention = data?.attentionSchedules ?? [];

  return (
    <div className="dashboard-ops">
      {/* 1) 처리할 일 */}
      <ul className="dashboard-todos">
        {todos.map((t) => {
          const count = t.count ?? null;
          const content = (
            <>
              <span className="dashboard-todo-label">{t.label}</span>
              <strong className="dashboard-todo-count">{count === null ? '-' : `${count.toLocaleString()}건`}</strong>
            </>
          );
          return (
            <li key={t.label} className={`dashboard-todo ${count > 0 ? 'is-alert' : ''}`} title={t.hint}>
              {t.to ? <Link to={t.to}>{content}</Link> : <div>{content}</div>}
            </li>
          );
        })}
      </ul>

      {/* 2) 오늘 공연 회차 (3개까지, 나머지는 [더보기]) */}
      <div className="dashboard-panel dashboard-ops-panel">
        <div className="dashboard-panel-header">
          <h2>
            오늘 공연 회차 <small>({schedules.length}회차)</small>
          </h2>
          <button type="button" className="admin-btn" onClick={load} disabled={loading}>
            {loading ? '불러오는 중...' : '새로고침'}
          </button>
        </div>

        {error && <p className="admin-message admin-error">오늘 운영 정보를 불러오지 못했습니다. {error}</p>}

        {!error && (
          <div className="admin-table-wrap">
            <table className="admin-table dashboard-ops-table">
              <thead>
                <tr>
                  <th>시작</th>
                  <th>공연 / 공연장</th>
                  <th>좌석 판매율</th>
                  <th className="text-right">남은 좌석</th>
                  <th>입장</th>
                  <th className="text-center">바로가기</th>
                </tr>
              </thead>
              <tbody>
                {!loading && schedules.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="admin-empty">오늘 시작하는 회차가 없습니다.</td>
                  </tr>
                ) : (
                  visibleSchedules.map((s) => {
                    const sold = s.bookedSeats + s.heldSeats;            // 결제 중(선점)도 팔린 쪽으로 봄
                    const sellable = s.totalSeats - s.blockedSeats;      // 판매 중지 좌석은 분모에서 뺌
                    const soldRate = percent(sold, sellable);
                    const enterRate = percent(s.enteredTickets, s.issuedTickets);
                    return (
                      <tr key={s.scheduleId}>
                        <td className="nowrap">
                          <strong>{formatDateTime(s.startAt).slice(11)}</strong>
                        </td>
                        <td>
                          <div className="cell-main">{s.performanceTitle}</div>
                          <div className="cell-sub">{s.venueName ?? '-'}</div>
                        </td>
                        <td>
                          {s.totalSeats === 0 ? (
                            <span className="admin-error">좌석 없음</span>
                          ) : (
                            <div className="dashboard-meter" title={`예매 ${s.bookedSeats} · 결제 중 ${s.heldSeats} · 중지 ${s.blockedSeats} / 전체 ${s.totalSeats}`}>
                              <div className="dashboard-meter-track">
                                <div className="dashboard-meter-fill" style={{ width: `${soldRate}%` }} />
                              </div>
                              <span className="dashboard-meter-text">
                                {soldRate}% <small>({sold.toLocaleString()}/{sellable.toLocaleString()})</small>
                              </span>
                            </div>
                          )}
                        </td>
                        <td className="text-right nowrap">
                          {s.availableSeats.toLocaleString()}석
                          {s.blockedSeats > 0 && <div className="cell-sub">중지 {s.blockedSeats}석</div>}
                        </td>
                        <td className="nowrap">
                          {s.issuedTickets === 0 ? (
                            <span className="cell-sub">-</span>
                          ) : (
                            <>
                              {enterRate}% <small className="cell-sub">({s.enteredTickets}/{s.issuedTickets})</small>
                            </>
                          )}
                        </td>
                        <td className="text-center nowrap">
                          <Link className="admin-btn" to={`/admin/schedules/${s.scheduleId}/seats`}>
                            좌석
                          </Link>
                          <Link className="admin-btn" to="/admin/tickets/check">
                            입장 확인
                          </Link>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        )}

        {/* 3개보다 많으면 [더보기 (n개)] / [접기] */}
        {!error && hiddenCount > 0 && (
          <button type="button" className="admin-btn admin-btn-text dashboard-more-btn" onClick={() => setExpanded((v) => !v)}>
            {expanded ? '접기 ▲' : `더보기 (${hiddenCount}개) ▼`}
          </button>
        )}
      </div>

      {/* 3) 확인이 필요한 회차 (있을 때만) */}
      {attention.length > 0 && (
        <div className="dashboard-panel dashboard-ops-panel">
          <div className="dashboard-panel-header">
            <h2>
              확인이 필요한 회차 <small>(종류별 최대 5건)</small>
            </h2>
          </div>
          <p className="sr-only">줄을 누르면 그 공연의 회차 관리로 이동합니다.</p>
          <ul className="dashboard-attention-list">
              {attention.map((a) => {
                const label = ATTENTION_LABEL[a.type] ?? a.type;
                const desc = a.type === 'REFUND_REMAINING' ? `남은 확정 예매 ${a.count}건` : '좌석이 없어 예매 불가';
                const to = `/admin/performances/${a.performanceId}/schedules`;
                return (
                  // 줄 어디를 눌러도 이동 (마우스). 키보드·스크린리더는 오른쪽 [회차 관리 ›] 링크로 이동
                  <li key={`${a.type}-${a.scheduleId}`} className="is-clickable" onClick={() => navigate(to)}>
                    <span className={`admin-badge ${a.type === 'REFUND_REMAINING' ? 'status-pending' : ''}`}>
                      {label}
                    </span>
                    <span className="dashboard-attention-title">
                      {a.performanceTitle} <span className="cell-sub">· {formatDateTime(a.startAt)}</span>
                    </span>
                    <span className="cell-sub">{desc}</span>
                    <Link
                      className="admin-link"
                      to={to}
                      aria-label={`${label}: ${a.performanceTitle}, ${formatDateTime(a.startAt)} 회차, ${desc} — 회차 관리 열기`}
                      onClick={(e) => e.stopPropagation()}
                    >
                      회차 관리 ›
                    </Link>
                  </li>
                );
              })}
            </ul>
        </div>
      )}
    </div>
  );
}