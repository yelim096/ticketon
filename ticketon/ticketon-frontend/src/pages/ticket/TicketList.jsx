import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { fetchMyTickets } from '../../api/ticketApi';
import Loading from '../../components/common/Loading';
import './TicketList.css';

const STATUS_LABEL = { ISSUED: '사용 가능', USED: '사용 완료', CANCELLED: '취소됨' };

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
          {tickets.map((t) => (
            <li key={t.ticketId}>
              <Link to={`/tickets/${t.ticketId}`} className="to-ticket__card">
                <div className="to-ticket__performance">{t.performanceTitle}</div>
                <div className="to-ticket__seat">{t.startAt} · {t.seatLabel}</div>
                <div className="to-ticket__number">{t.ticketNumber}</div>
                <span className={`to-ticket__status is-${t.status.toLowerCase()}`}>{STATUS_LABEL[t.status]}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
