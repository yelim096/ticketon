import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react'; // npm i qrcode.react
import { fetchTicket } from '../../api/ticketApi';
import Loading from '../../components/common/Loading';
import './TicketDetail.css';

export default function TicketDetail() {
  const { id } = useParams();
  const [ticket, setTicket] = useState(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    fetchTicket(id).then((res) => setTicket(res.data)).catch(() => setError(true));
  }, [id]);

  if (error) return <p className="to-empty">티켓을 찾을 수 없습니다.</p>;
  if (!ticket) return <Loading />;

  const usable = ticket.status === 'ISSUED';

  return (
    <section className="to-ticket-page to-ticket__detail">
      <div className="to-ticket__card">
        <h2 className="to-ticket__performance">{ticket.performanceTitle}</h2>
        <p>{ticket.startAt} · {ticket.venueName}</p>
        <p className="to-ticket__seat">{ticket.seatLabel} ({ticket.seatGrade})</p>

        <div className={`to-ticket__qr ${usable ? '' : 'is-disabled'}`}>
          <QRCodeSVG value={ticket.qrToken} size={200} />
          {!usable && <span className="to-ticket__used">{ticket.status === 'USED' ? '사용 완료' : '취소됨'}</span>}
        </div>

        <p className="to-ticket__number">티켓번호 {ticket.ticketNumber}</p>
      </div>
    </section>
  );
}
