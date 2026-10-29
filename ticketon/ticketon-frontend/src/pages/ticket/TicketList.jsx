import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchMyTickets } from '../../api/ticketApi';
import Loading from '../../components/common/Loading';
import './TicketList.css';

const STATUS_LABEL = { ISSUED: '사용 가능', USED: '사용 완료', CANCELLED: '취소됨' };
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

  useEffect(() => {
    fetchMyTickets().then((res) => setTickets(res.data)).catch(() => setTickets([]));
  }, []);

  if (!tickets) return <Loading />;

  return (
    <section className="to-ticket-page">
      <h2>내 티켓</h2>
      {tickets.length === 0 ? (
        <p className="to-empty">발급된 티켓이 없습니다.</p>
      ) : (
        <ul>
          {tickets.map((t) => {
            const status = t.bookingStatus === 'CANCELLED' ? 'CANCELLED' : t.status;
            return (
              <li key={t.ticketId}>
                <Link to={`/tickets/${t.ticketId}`} className="to-ticket__card">
                  <div className="to-ticket__booking">{t.bookingNumber ? `예매번호 ${t.bookingNumber}` : `티켓번호 ${t.ticketNumber}`}</div>
                  <div className="to-ticket__performance">{t.performanceTitle || '공연 정보 준비 중'}</div>
                  <div className="to-ticket__meta">{formatStartAt(t.startAt)}{t.venueName ? ` · ${t.venueName}` : ''}</div>
                  <div className="to-ticket__seat">
                    {t.seatGrade ? `${t.seatGrade}석 · ` : ''}{t.seatLabel || '좌석 정보 준비 중'}
                  </div>
                  <div className="to-ticket__number">티켓번호 {t.ticketNumber}</div>
                  <span className={`to-ticket__status is-${status.toLowerCase()}`}>{STATUS_LABEL[status]}</span>
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
