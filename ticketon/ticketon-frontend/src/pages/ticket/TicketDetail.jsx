import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react'; // npm i qrcode.react
import { fetchTicket } from '../../api/ticketApi';
import Loading from '../../components/common/Loading';
import './TicketDetail.css';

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
    year: 'numeric', month: 'long', day: 'numeric', weekday: 'long',
    hour: '2-digit', minute: '2-digit', hour12: false,
  }).format(date);
};

export default function TicketDetail() {
  const { id } = useParams();
  const [ticket, setTicket] = useState(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    fetchTicket(id).then((res) => setTicket(res.data)).catch(() => setError(true));
  }, [id]);

  if (error) return <p className="to-empty">티켓을 찾을 수 없습니다.</p>;
  if (!ticket) return <Loading />;

  const status = ticket.bookingStatus === 'CANCELLED' ? 'CANCELLED' : ticket.status;
  const usable = status === 'ISSUED';

  return (
    <section className="to-ticket-page to-ticket__detail">
      <div className="to-ticket__card">
        <div className="to-ticket__detail-heading">
          <span className={`to-ticket__status is-${status.toLowerCase()}`}>
            {{ ISSUED: '사용 가능', USED: '사용 완료', CANCELLED: '취소됨' }[status] || status}
          </span>
          {ticket.bookingNumber && <span className="to-ticket__detail-booking">예매번호 {ticket.bookingNumber}</span>}
        </div>
        <h1 className="to-ticket__performance">{ticket.performanceTitle || '공연 정보 준비 중'}</h1>
        <dl className="to-ticket__event-info">
          <div><dt>공연 일시</dt><dd>{formatStartAt(ticket.startAt)}</dd></div>
          <div><dt>공연장</dt><dd>{ticket.venueName || '공연장 정보 준비 중'}</dd></div>
          <div><dt>좌석</dt><dd>{ticketSeatLabel(ticket)}</dd></div>
        </dl>

        <div className={`to-ticket__qr ${usable ? '' : 'is-disabled'}`}>
          <QRCodeSVG value={ticket.qrToken} size={200} />
          {!usable && <span className="to-ticket__used">{status === 'USED' ? '사용 완료' : '취소됨'}</span>}
        </div>

        <p className="to-ticket__number">티켓번호 <strong>{ticket.ticketNumber}</strong></p>
        <p className="to-ticket__qr-help">입장 시 이 QR 코드를 제시해 주세요.</p>
      </div>
    </section>
  );
}
