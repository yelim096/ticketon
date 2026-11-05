import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchMyTickets } from '../../api/ticketApi';
import Loading from '../../components/common/Loading';
import './TicketList.css';

const STATUS_LABEL = { ISSUED: '사용 가능', USED: '사용 완료', CANCELLED: '취소됨' };
// 필터 순서 (전체 + 상태 3가지)
const FILTERS = [
  { key: 'ALL', label: '전체' },
  { key: 'ISSUED', label: STATUS_LABEL.ISSUED },
  { key: 'USED', label: STATUS_LABEL.USED },
  { key: 'CANCELLED', label: STATUS_LABEL.CANCELLED },
];
const FIRST_COUNT = 6; // 먼저 보여줄 티켓 수 (2열 × 3줄). 더 있으면 '전체 보기'로 펼친다
// 예매가 취소됐으면 티켓 상태와 상관없이 취소됨으로 본다
const ticketStatus = (ticket) => (ticket.bookingStatus === 'CANCELLED' ? 'CANCELLED' : ticket.status);
const ticketSeatLabel = (ticket) => {
  const parts = [];
  if (ticket.wheelchair) parts.push('휠체어석');
  const type = { GENERAL: '일반', STUDENT: '학생', DISABLED_VETERAN: '장애인·국가유공자' }[ticket.ticketType];
  if (type) parts.push(type);
  if (ticket.seatGrade && ticket.seatGrade !== '일반석' && !parts.includes(ticket.seatGrade)) parts.push(ticket.seatGrade);
  if (ticket.seatLabel) parts.push(ticket.seatLabel);
  return parts.join(' · ') || '좌석 정보 준비 중';
};
const formatStartAt = (value) => {
  if (!value) return '공연 일시 정보 없음';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat('ko-KR', {
    year: 'numeric', month: '2-digit', day: '2-digit', weekday: 'short',
    hour: '2-digit', minute: '2-digit', hour12: false,
  }).format(date);
};

export default function TicketList() {
  const [tickets, setTickets] = useState(null);
  const [filter, setFilter] = useState('ALL');
  const [showAll, setShowAll] = useState(false);

  useEffect(() => {
    fetchMyTickets().then((res) => setTickets(res.data)).catch(() => setTickets([]));
  }, []);

  if (!tickets) return <Loading />;

  const counts = tickets.reduce(
    (acc, t) => ({ ...acc, [ticketStatus(t)]: (acc[ticketStatus(t)] ?? 0) + 1 }),
    { ALL: tickets.length },
  );
  const filtered = filter === 'ALL' ? tickets : tickets.filter((t) => ticketStatus(t) === filter);
  const shown = showAll ? filtered : filtered.slice(0, FIRST_COUNT);
  const changeFilter = (key) => {
    setFilter(key);
    setShowAll(false); // 필터를 바꾸면 다시 접힌 상태로
  };

  return (
    <section className="to-ticket-page">
      <div className="to-ticket-head">
      <h2>내 티켓</h2>
      {tickets.length > 0 && (
          <div className="to-ticket-filter" role="group" aria-label="티켓 상태 필터">
            {FILTERS.map((f) => (
              <button
                key={f.key}
                type="button"
                aria-pressed={filter === f.key}
                aria-label={`${f.label} ${counts[f.key] ?? 0}장`}
                title={`${counts[f.key] ?? 0}장`}
                onClick={() => changeFilter(f.key)}
              >
                {f.label}
              </button>
            ))}
          </div>
        )}
      </div>
      {tickets.length === 0 ? (
        <p className="to-empty">발급된 티켓이 없습니다.</p>
	) : filtered.length === 0 ? (
        <p className="to-empty">{STATUS_LABEL[filter]} 티켓이 없습니다.</p>
      ) : (
        <ul>
          {shown.map((t) => {
            const status = ticketStatus(t);
            return (
              <li key={t.ticketId}>
                <Link to={`/tickets/${t.ticketId}`} className="to-ticket__card">
                  <div className="to-ticket__booking">{t.bookingNumber ? `예매번호 ${t.bookingNumber}` : `티켓번호 ${t.ticketNumber}`}</div>
                  <div className="to-ticket__performance">{t.performanceTitle || '공연 정보 준비 중'}</div>
                  <div className="to-ticket__meta">{formatStartAt(t.startAt)}{t.venueName ? ` · ${t.venueName}` : ''}</div>
                  <div className="to-ticket__seat">
                    {ticketSeatLabel(t)}
                  </div>
                  <div className="to-ticket__number">티켓번호 {t.ticketNumber}</div>
                  <span className={`to-ticket__status is-${status.toLowerCase()}`}>{STATUS_LABEL[status]}</span>
                </Link>
              </li>
            );
          })}
        </ul>
      )}
      {filtered.length > FIRST_COUNT && (
        <button type="button" className="to-ticket-more" aria-expanded={showAll} onClick={() => setShowAll(!showAll)}>
          {showAll ? '접기' : `전체 ${filtered.length}장 보기`}
        </button>
      )}
    </section>
  );
}
