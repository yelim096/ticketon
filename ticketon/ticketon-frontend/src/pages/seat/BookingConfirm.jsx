import { useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';

const formatPrice = (price) =>
  `${Number(price ?? 0).toLocaleString('ko-KR')}원`;

const formatDateTime = (value) => {
  if (!value) return '정보 없음';

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return String(value).replace('T', ' ');
  }

  return date.toLocaleString('ko-KR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
};

const getSeatLabel = (seat) =>
  `${seat.section ?? ''}구역 ${seat.rowLabel ?? ''}열 ${
    seat.seatNumber ?? ''
  }번`;

export default function BookingConfirm() {
  const location = useLocation();
  const navigate = useNavigate();

  const {
    scheduleId,
    booking,
    selectedSeats = [],
  } = location.state ?? {};

  useEffect(() => {
    if (!booking || !scheduleId) {
      if (scheduleId) {
        navigate(`/schedules/${scheduleId}/seats`, {
          replace: true,
        });
      } else {
        navigate('/', { replace: true });
      }
    }
  }, [booking, scheduleId, navigate]);

  if (!booking || !scheduleId) {
    return (
      <main className="to-booking-page">
        <p role="status">예매 정보를 확인하고 있습니다.</p>
      </main>
    );
  }

  const {
    bookingId,
    bookingNumber,
    status,
    totalAmount,
    couponDiscount,
    pointUsed,
    finalAmount,
    paymentDueAt,
    createdAt,
  } = booking;

  const handleProceedToPayment = () => {
    navigate('/payment', {
      state: {
        scheduleId,
        booking,
        bookingId,
        bookingNumber,
        selectedSeats,
      },
    });
  };

  const handleBackToSeats = () => {
    navigate(`/schedules/${scheduleId}/seats`);
  };

  return (
    <main className="to-booking-page">
      <header className="to-booking__header">
        <h1 className="to-booking__title">예매 정보 확인</h1>
        <p className="to-booking__description">
          예매 정보와 선택한 좌석을 확인해 주세요.
        </p>
      </header>

      <section className="to-booking__info">
        <h2 className="to-booking__section-title">예매 정보</h2>

        <dl className="to-booking__info-list">
          <div className="to-booking__info-item">
            <dt>예매 번호</dt>
            <dd>{bookingNumber ?? '-'}</dd>
          </div>

          <div className="to-booking__info-item">
            <dt>예매 ID</dt>
            <dd>{bookingId ?? '-'}</dd>
          </div>

          <div className="to-booking__info-item">
            <dt>예매 상태</dt>
            <dd>{status ?? '-'}</dd>
          </div>

          <div className="to-booking__info-item">
            <dt>예매 생성 시각</dt>
            <dd>{formatDateTime(createdAt)}</dd>
          </div>

          <div className="to-booking__info-item">
            <dt>결제 기한</dt>
            <dd>{formatDateTime(paymentDueAt)}</dd>
          </div>
        </dl>
      </section>

      <section className="to-booking__seats">
        <h2 className="to-booking__section-title">선택 좌석</h2>

        {selectedSeats.length === 0 ? (
          <p className="to-booking__empty">
            선택 좌석 정보를 확인할 수 없습니다.
          </p>
        ) : (
          <ul className="to-booking__seat-list">
            {selectedSeats.map((seat) => (
              <li
                key={seat.scheduleSeatId}
                className="to-booking__seat-item"
              >
                <div className="to-booking__seat-info">
                  <strong className="to-booking__seat-name">
                    {getSeatLabel(seat)}
                  </strong>

                  <span className="to-booking__seat-grade">
                    {seat.seatGrade ?? '등급 미정'}
                  </span>
                </div>

                <span className="to-booking__seat-price">
                  {formatPrice(seat.price)}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="to-booking__payment-summary">
        <h2 className="to-booking__section-title">결제 금액</h2>

        <dl className="to-booking__price-list">
          <div className="to-booking__price-item">
            <dt>총 금액</dt>
            <dd>{formatPrice(totalAmount)}</dd>
          </div>

          <div className="to-booking__price-item">
            <dt>쿠폰 할인</dt>
            <dd>-{formatPrice(couponDiscount)}</dd>
          </div>

          <div className="to-booking__price-item">
            <dt>사용 포인트</dt>
            <dd>-{formatPrice(pointUsed)}</dd>
          </div>

          <div className="to-booking__price-item to-booking__price-item--total">
            <dt>최종 결제 금액</dt>
            <dd>{formatPrice(finalAmount)}</dd>
          </div>
        </dl>
      </section>

      <p className="to-booking__notice">
        결제가 완료되기 전까지 예매가 확정되지 않습니다.
        결제 기한이 지나면 예매가 취소될 수 있습니다.
      </p>

      <div className="to-booking__actions">
        <button
          type="button"
          className="to-button to-button--secondary"
          onClick={handleBackToSeats}
        >
          좌석 선택으로 돌아가기
        </button>

        <button
          type="button"
          className="to-button to-button--primary"
          onClick={handleProceedToPayment}
          disabled={!bookingId || selectedSeats.length === 0}
        >
          결제 페이지로 이동
        </button>
      </div>
    </main>
  );
}