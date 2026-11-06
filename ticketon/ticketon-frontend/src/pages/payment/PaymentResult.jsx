import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import { confirmPayment, fetchPayment } from '../../api/paymentApi';
import { fetchMyTickets } from '../../api/ticketApi';
import './PaymentResult.css';

const readSnapshot = (id) => {
  try { return JSON.parse(sessionStorage.getItem(`ticketon-payment-${id}`)) || null; }
  catch { return null; }
};
const won = (value) => `${Number(value || 0).toLocaleString('ko-KR')}원`;
const PAYMENT_METHOD_LABELS = {
  CARD: '신용·체크카드',
  TRANSFER: '계좌이체',
  EASY_PAY: '간편결제',
  VBANK: '무통장입금',
};
const ticketSeatLabel = (seat) => {
  const parts = [];
  if (seat.wheelchair) parts.push('휠체어석');
  const type = { GENERAL: '일반', STUDENT: '학생', DISABLED_VETERAN: '장애인·국가유공자' }[seat.ticketType];
  if (type) parts.push(type);
  if (seat.seatGrade && seat.seatGrade !== '일반석' && !parts.includes(seat.seatGrade)) parts.push(seat.seatGrade);
  const location = String(seat.seatLabel || seat.label || '').replace(/^(?:일반석|휠체어석)\s*/, '');
  if (location) parts.push(location);
  return parts.join(' · ') || '좌석 정보 준비 중';
};

export default function PaymentResult() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const paymentId = params.get('paymentId');
  const bookingId = params.get('bookingId');
  const impUid = params.get('imp_uid');
  const redirectError = params.get('error_msg') || '';
  const userCancelled = params.get('error_code') === 'F000'
    || /사용자(?:가|에 의해).{0,12}취소/.test(redirectError);
  const [result, setResult] = useState(params.get('status'));
  const [message, setMessage] = useState(params.get('message') || '');
  const [summary] = useState(() => readSnapshot(paymentId));
  const [tickets, setTickets] = useState([]);

  useEffect(() => {
    if (userCancelled && bookingId) {
      navigate(`/mypage/bookings/${bookingId}`, { replace: true });
    }
  }, [bookingId, navigate, userCancelled]);

  useEffect(() => {
    if (!paymentId || !impUid) return undefined;
    let active = true;
    fetchPayment(paymentId)
      .then(({ data: payment }) => confirmPayment(paymentId, { paymentKey: impUid, amount: payment.amount }))
      .then(({ data: payment }) => {
        if (!active) return;
        setResult(payment.status === 'PAID' ? 'success' : 'fail');
        if (payment.status !== 'PAID') setMessage(payment.failReason || '결제 확인에 실패했습니다.');
      })
      .catch((error) => {
        if (!active) return;
        setResult('fail');
        setMessage(error.response?.data?.message || '결제 확인에 실패했습니다.');
      });
    return () => { active = false; };
  }, [paymentId, impUid]);

  useEffect(() => {
    if (result !== 'success') return undefined;
    let active = true;
    // 이번 예매의 티켓만 조회한다. (bookingId 없이 조회하면 다른 예매의 티켓이 섞일 수 있다)
    fetchMyTickets(bookingId ? { bookingId } : undefined)
      .then(({ data }) => { if (active) setTickets(data.filter((ticket) => ticket.status === 'ISSUED')); })
      .catch(() => { if (active) setTickets([]); });
    return () => { active = false; };
  }, [result, bookingId]);

  const pending = !result && Boolean(paymentId && impUid);
  if (userCancelled && bookingId) return null;
  if (pending) return <main className="booking-complete"><p>결제 결과를 확인하고 있습니다…</p></main>;
  if (result !== 'success') {
    return (
      <main className="booking-complete">
        <section className="result-state result-failed"><span aria-hidden="true">!</span><h1>결제에 실패했습니다</h1><p>{message || '잠시 후 다시 시도해 주세요.'}</p><Link className="result-secondary" to="/tickets">내 티켓으로</Link></section>
      </main>
    );
  }

  const seats = summary?.seatDetails?.length ? summary.seatDetails : (summary?.seats || []).map((label) => ({ label }));
  return (
    <main className="booking-complete">
      <nav className="checkout-steps" aria-label="예매 진행 단계">
        {['관람일·회차', '좌석 선택', '예매 확인·결제', '예매 완료'].map((step, index) => <span className={index === 3 ? 'is-active' : ''} key={step}><b>{index + 1}</b>{step}</span>)}
      </nav>
      {summary?.isMock && <p className="checkout-hint" role="status">테스트 결과입니다. 실제 결제는 진행되지 않았습니다.</p>}
      <section className="complete-heading"><span className="complete-check">✓</span><h1>예매가 완료되었습니다</h1><p>예매번호 <strong>[{tickets[0]?.bookingNumber || summary?.bookingNumber || '확인 중'}]</strong> · 예매 내역은 마이페이지에서 확인할 수 있어요.</p></section>
      <section className="complete-card">
        <h2>예매 정보</h2>
        <dl>
          <div><dt>공연</dt><dd>{summary?.performanceTitle || '[공연명]'}</dd></div>
          <div><dt>일시</dt><dd>{summary?.startAt || '[공연 일시]'}</dd></div>
          <div><dt>장소</dt><dd>{summary?.venueName || '[공연장]'}</dd></div>
          <div><dt>좌석</dt><dd>{seats.map(ticketSeatLabel).join(', ') || '[좌석 정보]'}</dd></div>
          <div><dt>결제</dt><dd>{PAYMENT_METHOD_LABELS[summary?.paymentMethod] || '기타 결제수단'} · {won(summary?.finalAmount)}</dd></div>
        </dl>
      </section>
      <section className="complete-tickets">
        <h2>모바일 티켓</h2>
        <div className="complete-ticket-grid">
          {seats.map((seat, index) => {
            const ticket = tickets[index];
            return <article className="mobile-ticket" key={`${seat.label || seat.seatLabel}-${index}`}>
              <div className="mobile-ticket-top"><small>TICKET {index + 1} / {seats.length || 1}</small><strong>{summary?.performanceTitle || '[공연명]'}</strong><span>{ticketSeatLabel(seat)}</span></div>
              <div className="mobile-ticket-bottom">
                {ticket?.qrToken ? <QRCodeSVG value={ticket.qrToken} size={104} /> : <div className="ticket-qr-placeholder">티켓 준비 중</div>}
                <div><small>티켓번호</small><strong>{ticket?.ticketNumber || '[발급 처리 중]'}</strong><span className="ticket-issued">사용 가능</span><small>입장 시 QR 스캔</small></div>
              </div>
            </article>;
          })}
        </div>
      </section>
      <div className="complete-actions"><Link className="complete-primary" to="/tickets">내 티켓 보기</Link><Link className="complete-secondary" to="/">메인으로</Link></div>
      <p className="complete-notice">예매 완료와 동시에 예매 내역과 알림이 생성됩니다.</p>
    </main>
  );
}
