import { useEffect, useMemo, useState } from 'react';
import { errorText, formatDateTime } from '../../api/api';
import { checkInAdminTicket, getScheduleTickets } from '../../services/adminService';
import { gradeLabel } from './gradeLabel';

/*
 * 오늘 입장 현황 → 회차를 펼쳤을 때 나오는 티켓 명단 (TicketCheck.jsx 에서 사용)
 *
 * - 탭: 전체 / 미입장 / 입장 (숫자 같이 표시)
 * - 검색: 닉네임·아이디·좌석·티켓번호 (화면에서 거르기 → 회차 하나 분량이라 서버 검색까지는 필요 없음)
 * - 미입장 줄의 [입장 처리]: 휴대폰이 꺼진 관객 등 QR 없이 이름·좌석으로 찾아서 바로 처리
 *
 * props
 *   scheduleId  펼친 회차
 *   refreshKey  바뀌면 다시 불러온다 (위쪽 [새로고침]·QR 입장 처리 후)
 *   onCheckedIn 여기서 입장 처리했을 때 부모에 알림 (최근 처리 내역·입장 숫자 갱신)
 */

const TABS = [
  { value: 'ALL', label: '전체' },
  { value: 'WAITING', label: '미입장' },
  { value: 'USED', label: '입장' },
];

const isEntered = (ticket) => ticket.ticketStatus === 'USED';

export default function TodayTicketList({ scheduleId, refreshKey, onCheckedIn }) {
  const [tickets, setTickets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [tab, setTab] = useState('WAITING');   // 현장에서는 "아직 안 들어온 사람"을 더 자주 본다
  const [keyword, setKeyword] = useState('');
  const [busyId, setBusyId] = useState(null);  // 입장 처리 중인 티켓 (버튼 연타 방지)

  useEffect(() => {
    let live = true;
    setLoading(true);
    setError('');
    getScheduleTickets(scheduleId)
      .then((list) => {
        if (live) setTickets(list);
      })
      .catch((e) => {
        if (live) setError(errorText(e));
      })
      .finally(() => {
        if (live) setLoading(false);
      });
    return () => {
      live = false;
    };
  }, [scheduleId, refreshKey]);

  const counts = useMemo(() => {
    const entered = tickets.filter(isEntered).length;
    return { ALL: tickets.length, USED: entered, WAITING: tickets.length - entered };
  }, [tickets]);

  const visible = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    return tickets.filter((t) => {
      if (tab === 'USED' && !isEntered(t)) return false;
      if (tab === 'WAITING' && isEntered(t)) return false;
      if (!q) return true;
      return [t.memberNickname, t.memberLoginId, t.seatLabel, t.ticketNumber]
        .some((v) => String(v ?? '').toLowerCase().includes(q));
    });
  }, [tickets, tab, keyword]);

  const handleCheckIn = async (ticket) => {
    if (busyId) return;
    if (!window.confirm(`${ticket.memberNickname} (${ticket.seatLabel}) 입장 처리할까요?`)) return;
    setBusyId(ticket.ticketId);
    try {
      const updated = await checkInAdminTicket(ticket.ticketId);
      // 명단에서 그 줄만 바꾼다 (전체를 다시 불러오지 않아도 바로 '입장'으로 보이게)
      setTickets((prev) => prev.map((t) => (t.ticketId === updated.ticketId ? updated : t)));
      onCheckedIn?.(updated);
    } catch (e) {
      alert(errorText(e));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="admin-ticket-roster">
      <div className="admin-ticket-roster-bar">
        <div className="admin-tabs admin-tabs-sm" role="tablist" aria-label="입장 여부">
          {TABS.map((t) => (
            <button
              key={t.value}
              type="button"
              role="tab"
              className="admin-tab"
              aria-selected={tab === t.value}
              onClick={() => setTab(t.value)}
            >
              {t.label} {counts[t.value]}
            </button>
          ))}
        </div>
        <input
          className="admin-ticket-roster-search"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          placeholder="닉네임·아이디·좌석·티켓번호"
          aria-label="명단 검색"
        />
      </div>

      {/* 처음 불러올 때만 '불러오는 중' 표시 (새로고침 때는 기존 명단을 그대로 보여 주다가 바뀐 것만 반영 → 깜빡임 없음) */}
      {loading && tickets.length === 0 && <p className="admin-empty">명단을 불러오는 중...</p>}
      {error && <p className="admin-empty admin-error">{error}</p>}

      {(!loading || tickets.length > 0) && !error && (
        visible.length === 0 ? (
          <p className="admin-empty">
            {keyword.trim() ? '검색 결과가 없습니다.' : tab === 'WAITING' ? '모두 입장했습니다.' : '해당하는 티켓이 없습니다.'}
          </p>
        ) : (
          <div className="admin-table-wrap admin-ticket-roster-table">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>좌석</th>
                  <th>회원</th>
                  <th>티켓번호</th>
                  <th className="text-center">상태</th>
                  <th>입장 시각</th>
                  <th className="text-center">관리</th>
                </tr>
              </thead>
              <tbody>
                {visible.map((t) => (
                  <tr key={t.ticketId}>
                    <td className="nowrap">
                      <strong>{t.seatLabel}</strong> {gradeLabel(t.seatGrade)}
                      {t.wheelchair && <span className="admin-badge admin-ticket-check-wheelchair">휠체어석</span>}
                    </td>
                    <td>
                      {t.memberNickname}
                      <div className="cell-sub">{t.memberLoginId}</div>
                    </td>
                    <td className="nowrap">{t.ticketNumber}</td>
                    <td className="text-center">
                      <span className={`admin-badge ${isEntered(t) ? 'badge-active' : ''}`}>
                        {isEntered(t) ? '입장' : '미입장'}
                      </span>
                    </td>
                    <td className="nowrap">{t.usedAt ? formatDateTime(t.usedAt).slice(11) : '-'}</td>
                    <td className="text-center nowrap">
                      {t.checkable ? (
                        <button
                          type="button"
                          className="admin-btn admin-btn-primary"
                          onClick={() => handleCheckIn(t)}
                          disabled={busyId !== null}
                        >
                          {busyId === t.ticketId ? '처리 중...' : '입장 처리'}
                        </button>
                      ) : (
                        '-'
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )
      )}
    </div>
  );
}