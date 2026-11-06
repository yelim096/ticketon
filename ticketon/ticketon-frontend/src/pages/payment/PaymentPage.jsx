import { useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  confirmPayment,
  createPayment,
  fetchPaymentSummary,
} from '../../api/paymentApi';
import { PHONE_PATTERN, formatPhone } from '../../api/api';
import Loading from '../../components/common/Loading';
import './PaymentPage.css';

const METHODS = [
  { key: 'CARD', label: '신용·체크카드', pg: 'card', enabled: true },
  { key: 'TRANSFER', label: '계좌이체', pg: 'trans', enabled: false },
  { key: 'EASY_PAY', label: '간편결제', pg: 'card', enabled: false },
  { key: 'VBANK', label: '무통장입금', pg: 'vbank', enabled: false },
];

const REQUIRED_TERMS = [
  '예매 및 취소 수수료 규정 동의',
  '개인정보 제3자 제공 동의',
  '결제 대행 서비스 약관 동의',
];

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';
const BUYER_PHONE_PATTERN = /^010-\d{4}-\d{4}$/;
const money = (value) => `${Number(value || 0).toLocaleString('ko-KR')}원`;
const formatBuyerPhone = (value) => {
  const digits = String(value || '').replace(/\D/g, '').slice(0, 11);
  if (digits.length <= 3) return digits;
  if (digits.length <= 7) return `${digits.slice(0, 3)}-${digits.slice(3)}`;
  return `${digits.slice(0, 3)}-${digits.slice(3, 7)}-${digits.slice(7)}`;
};
const paymentSeatLabel = (seat) => {
  const location = String(seat.label || '').replace(/^(?:일반석|휠체어석)\s*/, '');
  const ticketTypeLabel = {
    GENERAL: '일반',
    STUDENT: '학생',
    DISABLED_VETERAN: '장애인·국가유공자',
  }[seat.ticketType];
  const label = seat.wheelchair ? '휠체어석' : (ticketTypeLabel || '일반석');
  return `${label} ${location}`.trim();
};

const calculateCouponDiscount = (coupon, orderAmount) => {
  if (!coupon) return 0;

  const minimum = Number(coupon.minOrderAmount || 0);

  if (orderAmount < minimum) return 0;

  const discountValue = Number(coupon.discountValue || 0);
  let discount = 0;

  if (coupon.discountType === 'FIXED') {
    discount = discountValue;
  } else if (coupon.discountType === 'RATE') {
    discount = Math.floor(orderAmount * discountValue / 100);

    if (coupon.maxDiscountAmount != null) {
      discount = Math.min(discount, Number(coupon.maxDiscountAmount));
    }
  }

  return Math.min(orderAmount, Math.max(0, discount));
};

const formatDateTime = (value) => {
  if (!value) return '';

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return '';

  return date.toLocaleString('ko-KR', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
};

export default function PaymentPage() {
  const { bookingId } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const buyerTelInputRef = useRef(null);

  const [summary, setSummary] = useState(null);
  const [posterFailed, setPosterFailed] = useState(false);
  const [method, setMethod] = useState('CARD');
  const [buyerTel, setBuyerTel] = useState('');
  const telValid = new RegExp(`^${PHONE_PATTERN}$`).test(buyerTel.trim());
  const [telMessage, setTelMessage] = useState('');
  const [agreed, setAgreed] = useState([false, false, false]);
  const [pointAmount, setPointAmount] = useState('0');
  const [selectedCouponId, setSelectedCouponId] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [remaining, setRemaining] = useState(5 * 60 + 12);

  useEffect(() => {
    if (summary && !USE_MOCK && !buyerTel.trim()) {
      buyerTelInputRef.current?.focus();
    }
  }, [summary, buyerTel]);

  useEffect(() => {
    let active = true;

    fetchPaymentSummary(bookingId)
      .then((res) => {
        if (!active) return;

        const data = res.data;
        const coupons = data.availableCoupons || [];

        setSummary(data);
        setPosterFailed(false);
        setBuyerTel(formatPhone(data.buyerPhone || ''));
        // Start with no points applied so loading a prior booking summary cannot
        // silently turn the payment into a zero amount points-only checkout.
        setPointAmount('0');

        // 현재 예매에 예약된 쿠폰이 있다면 선택 상태를 복구한다.
        const currentReservedCoupon = coupons.find((coupon) => (
          coupon.status === 'RESERVED'
          && Number(coupon.reservedBookingId) === Number(bookingId)
        ));

        setSelectedCouponId(
          currentReservedCoupon
            ? String(
              currentReservedCoupon.memberCouponId
              ?? currentReservedCoupon.id
            )
            : ''
        );

        if (data.paymentDueAt) {
          const left = Math.floor(
            (new Date(data.paymentDueAt).getTime() - Date.now()) / 1000
          );

          setRemaining(Math.max(0, left));
        }
      })
      .catch(() => {
        if (active) {
          setError('예매 정보를 불러오지 못했습니다.');
        }
      });

    return () => {
      active = false;
    };
  }, [bookingId]);

  useEffect(() => {
    if (!summary || remaining <= 0) return undefined;

    const timer = window.setTimeout(
      () => setRemaining((value) => value - 1),
      1000
    );

    return () => window.clearTimeout(timer);
  }, [summary, remaining]);

  const total = Number(summary?.totalAmount ?? 0);
  const paymentSeats = summary?.seatDetails?.length
    ? summary.seatDetails
    : (summary?.seats || []).map((label) => ({
        label,
        amount: Number(summary?.totalAmount || 0) / (summary?.seats?.length || 1),
        wheelchair: false,
      }));
  const regularSeats = paymentSeats.filter((seat) => !seat.wheelchair);
  const wheelchairSeats = paymentSeats.filter((seat) => seat.wheelchair);
  const availablePoints = Number(summary?.availablePoints ?? 0);
  const availableCoupons = summary?.availableCoupons || [];

  const selectedCoupon = availableCoupons.find(
    (coupon) => (
      String(coupon.memberCouponId ?? coupon.id) === selectedCouponId
    )
  );

  // 다른 예매에서 예약한 쿠폰은 선택할 수 없다.
  const reservedByOtherCoupons = availableCoupons.filter((coupon) => (
    coupon.status === 'RESERVED'
    && Number(coupon.reservedBookingId) !== Number(bookingId)
  ));

  // 현재 예매에서 사용할 수 있는 쿠폰 수를 계산한다.
  const selectableCouponCount = availableCoupons.filter((coupon) => {
    const isReservedByOther = (
      coupon.status === 'RESERVED'
      && Number(coupon.reservedBookingId) !== Number(bookingId)
    );

    const isCurrentBookingCoupon = (
      coupon.status === 'RESERVED'
      && Number(coupon.reservedBookingId) === Number(bookingId)
    );

    return !isReservedByOther && (
      coupon.isSelectable === true
      || coupon.status === 'AVAILABLE'
      || isCurrentBookingCoupon
    );
  }).length;

  // 쿠폰 할인액은 선택된 쿠폰에 대해서만 계산한다.
  const couponDiscount = selectedCoupon
    ? calculateCouponDiscount(selectedCoupon, total)
    : 0;

  const maxUsablePoints = Math.min(availablePoints, Math.max(0, total - couponDiscount));
  const requestedPoints = Number.parseInt(pointAmount, 10) || 0;
  const appliedPoints = Math.min(maxUsablePoints, Math.max(0, requestedPoints));
  
  const totalDiscount = couponDiscount + appliedPoints;

  const finalAmount = Math.max(
    0,
    total - totalDiscount + Number(summary?.bookingFee ?? 0)
  );

  const timeLabel = useMemo(
    () => `${String(Math.floor(remaining / 60)).padStart(2, '0')}:${String(remaining % 60).padStart(2, '0')}`,
    [remaining]
  );

  const allAgreed = agreed.every(Boolean);
  const validBuyerTel = BUYER_PHONE_PATTERN.test(buyerTel);

  const toggleAll = (checked) => {
    setAgreed(REQUIRED_TERMS.map(() => checked));
  };

  const toggleTerm = (index) => {
    setAgreed((values) =>
      values.map((value, i) => (i === index ? !value : value))
    );
  };

  const handleSubmit = async () => {
    if (!USE_MOCK) {
      if (!buyerTel.trim()) {
        setTelMessage('휴대폰 번호를 입력해 주세요.');
        buyerTelInputRef.current?.focus();
        return;
      }
      if (!telValid) {
        setTelMessage('휴대폰 번호 형식에 맞지 않습니다. (예: 010-1234-5678)');
        buyerTelInputRef.current?.focus();
        return;
      }
    }
    if ((!USE_MOCK && !allAgreed) || remaining <= 0) {
      return;
    }

    setSubmitting(true);
    setError('');

    try {
      const { data: payment } = await createPayment({
        bookingId: Number(bookingId),
        paymentMethod: method,
        usePoints: appliedPoints > 0,
        memberCouponId: selectedCouponId
          ? Number(selectedCouponId)
          : null,
        pointAmount: appliedPoints,
      }, finalAmount);

      const snapshot = {
        ...summary,
        couponDiscount,
        selectedCouponName: selectedCoupon?.name || null,
        finalAmount: Number(payment.amount),
        paymentMethod: method,
        paymentId: payment.paymentId,
        orderId: payment.orderId,
        isMock: USE_MOCK,
      };

      sessionStorage.setItem(
        `ticketon-payment-${payment.paymentId}`,
        JSON.stringify(snapshot)
      );

      if (USE_MOCK) {
        const { data: confirmed } = await confirmPayment(payment.paymentId, {
          paymentKey: `mock-${payment.paymentId}`,
          amount: payment.amount,
        });

        if (confirmed.status !== 'PAID') {
          throw new Error(
            confirmed.failReason || '테스트 결제를 완료하지 못했습니다.'
          );
        }

        navigate(
          `/payment/result?status=success&paymentId=${payment.paymentId}&bookingId=${bookingId}`,
          { replace: true }
        );

        return;
      }

      if (Number(payment.amount) === 0) {
        const { data: confirmed } = await confirmPayment(payment.paymentId, {
          paymentKey: `POINTS-${payment.paymentId}`,
          amount: 0,
        });

        if (confirmed.status !== 'PAID') {
          throw new Error(
            confirmed.failReason || '포인트 결제를 완료하지 못했습니다.'
          );
        }

        navigate(
          `/payment/result?status=success&paymentId=${payment.paymentId}&bookingId=${bookingId}`,
          { replace: true }
        );

        return;
      }

      const imp = window.IMP;
      const customerCode = import.meta.env.VITE_PORTONE_CUSTOMER_CODE;
      const channelKey = import.meta.env.VITE_PORTONE_CHANNEL_KEY;

      if (!imp || !customerCode || !channelKey) {
        throw new Error('포트원 결제 설정을 확인해 주세요.');
      }

      imp.init(customerCode);

      const selectedMethod = METHODS.find(
        (item) => item.key === method
      );

      const result = await new Promise((resolve, reject) => {
        imp.request_pay({
          channelKey,
          pay_method: selectedMethod.pg,
          merchant_uid: payment.orderId,
          name: summary.performanceTitle,
          amount: Number(payment.amount),
          buyer_name: summary.buyerName || 'TicketOn 예매자',
          buyer_email: summary.buyerEmail || undefined,
          buyer_tel: buyerTel,
          m_redirect_url: `${window.location.origin}/payment/result?paymentId=${payment.paymentId}&bookingId=${bookingId}`,
        }, (response) => {
          if (response?.success === true && response?.imp_uid) {
            resolve(response);
          } else {
            console.warn('[PortOne] 결제 미승인', response);
              const userCancelled = response?.error_code === 'F000'
                || /사용자(?:가|에 의해).{0,12}취소/.test(response?.error_msg || '');
            reject(
                Object.assign(
                  new Error(response?.error_msg || '결제가 취소되었거나 실패했습니다.'),
                  { userCancelled }
                )
            );
          }
        });
      });

      const { data: confirmed } = await confirmPayment(payment.paymentId, {
        paymentKey: result.imp_uid,
        amount: payment.amount,
      });

      if (confirmed.status !== 'PAID') {
        throw new Error(
          confirmed.failReason || '결제 확인에 실패했습니다.'
        );
      }

      navigate(
        `/payment/result?status=success&paymentId=${payment.paymentId}&bookingId=${bookingId}`,
        { replace: true }
      );
    } catch (e) {
      if (e.userCancelled) {
        navigate(`/mypage/bookings/${bookingId}`, { replace: true });
        return;
      }

      const msg =
        e.response?.data?.message ||
        e.message ||
        '결제에 실패했습니다.';

      navigate(
        `/payment/result?status=fail&message=${encodeURIComponent(msg)}`
      );
    } finally {
      setSubmitting(false);
    }
  };

  if (error && !summary) {
    return <p className="to-payment__failure">{error}</p>;
  }

  if (!summary) {
    return <Loading />;
  }

  return (
    <main className="checkout-page">
      <nav className="checkout-steps" aria-label="예매 진행 단계">
        {['관람일·회차', '좌석 선택', '예매 확인·결제', '예매 완료'].map((step, index) => (
          <span
            className={index === 2 ? 'is-active' : ''}
            key={step}
          >
            <b>{index + 1}</b>
            {step}
          </span>
        ))}
      </nav>

      <div className="checkout-layout">
        <section className="checkout-main">
          <h1>예매 확인 · 결제</h1>

          {USE_MOCK && (
            <p className="checkout-hint" role="status">
              테스트 모드: 실제 결제 없이 모의 결제와 티켓 발급을 진행합니다.
            </p>
          )}

          <section className="checkout-panel">
            <h2>예매자 정보</h2>

            <div className="buyer-fields">
              <label>
                이름
                <input
                  value={summary.buyerName || '[이름]'}
                  readOnly
                />
              </label>

              <label>
                이메일
                <input
                  value={summary.buyerEmail || '[이메일]'}
                  readOnly
                />
              </label>

              {!USE_MOCK && (
                <label>
                  연락처
                  <span className="buyer-contact-control">
                    <input
                      ref={buyerTelInputRef}
                      type="tel"
                      autoComplete="tel"
                      inputMode="numeric"
                      required
                      maxLength={13}
                      pattern={PHONE_PATTERN}
                      title="010-1234-5678 형식으로 입력해 주세요."
                      value={buyerTel}
                      onChange={(event) => {
                        setBuyerTel(formatPhone(event.target.value));
                        setTelMessage('');
                      }}
                      placeholder="010-1234-5678"
                      aria-invalid={Boolean(telMessage) || (Boolean(buyerTel.trim()) && !telValid)}
                    />
		    {telMessage ? (
                      <span className="checkout-required" role="alert">
                        {telMessage}
                      </span>
                    ) : !buyerTel.trim() ? (
                      <span className="checkout-required" role="status">
                        연락처 입력은 필수입니다.
                      </span>
                    ) : !telValid && (
                      <span className="checkout-required" role="status">
                        휴대폰 번호 형식이 올바르지 않아요.<br/> (예: 010-1234-5678)
                      </span>
                    )}
                  </span>
                </label>
              )}
            </div>
          </section>

          <section className="checkout-panel">
            <h2>할인</h2>

            <label className="checkout-row">
              쿠폰

              <select
                value={selectedCouponId}
                disabled={!availableCoupons.length}
                onChange={(event) => setSelectedCouponId(event.target.value)}
              >
                <option value="">
                  쿠폰 사용 안 함 (사용 가능 {selectableCouponCount}장)
                </option>

                {availableCoupons.map((coupon) => {
                  const memberCouponId = coupon.memberCouponId ?? coupon.id;
                  const minimum = Number(coupon.minOrderAmount || 0);

                  const isReservedByOther = (
                    coupon.status === 'RESERVED'
                    && Number(coupon.reservedBookingId) !== Number(bookingId)
                  );

                  const isCurrentBookingCoupon = (
                    coupon.status === 'RESERVED'
                    && Number(coupon.reservedBookingId) === Number(bookingId)
                  );

                  // 다른 예매에서 예약된 쿠폰은 무조건 선택 불가.
                  const isSelectable = (
                    !isReservedByOther && (
                      coupon.isSelectable === true
                      || coupon.status === 'AVAILABLE'
                      || isCurrentBookingCoupon
                    )
                  );

                  const isBelowMinimum = total < minimum;

                  const isDisabled = (
                    !isSelectable || isBelowMinimum
                  );

                  let statusText = '';

                  if (isReservedByOther) {
                    statusText = ' (다른 예매에서 사용 중)';
                  } else if (isBelowMinimum) {
                    statusText = ` (최소 ${money(minimum)} 이상)`;
                  } else if (isCurrentBookingCoupon) {
                    statusText = ' (현재 예매에 예약됨)';
                  }

                  return (
                    <option
                      key={memberCouponId}
                      value={memberCouponId}
                      disabled={isDisabled}
                    >
                      {coupon.name}
                      {' - '}
                      {coupon.discountType === 'FIXED'
                        ? money(coupon.discountValue)
                        : `${coupon.discountValue}% 할인`}
                      {statusText}
                    </option>
                  );
                })}
              </select>
            </label>

            {selectedCoupon && (
              <p className="checkout-hint">
                {selectedCoupon.name} 적용 예상 할인:
                {' '}
                {money(couponDiscount)}
              </p>
            )}

            {reservedByOtherCoupons.length > 0 && (
              <div className="checkout-coupon-notices">
                {reservedByOtherCoupons.map((coupon) => (
                  <div
                    className="checkout-coupon-notice"
                    key={coupon.memberCouponId ?? coupon.id}
                    role="status"
                  >
                    <div className="checkout-coupon-notice__header">
                      <span className="checkout-coupon-notice__icon">!</span>

                      <div>
                        <strong>이미 사용 중인 쿠폰입니다.</strong>
                        <p>
                          다른 예매에 적용된 쿠폰으로 현재 예매에서는 사용할 수 없어요.
                        </p>
                      </div>
                    </div>

                    <div className="checkout-coupon-notice__coupon">
                      <span>사용 중인 쿠폰</span>
                      <strong>{coupon.name}</strong>
                    </div>

                    <div className="checkout-coupon-notice__details">
                      <div>
                        <span>예매번호</span>
                        <strong>
                          {coupon.reservedBookingNumber || '정보 없음'}
                        </strong>
                      </div>

                      <div>
                        <span>공연명</span>
                        <strong>
                          {coupon.reservedPerformanceTitle || '정보 없음'}
                        </strong>
                      </div>

                      <div>
                        <span>결제 마감</span>
                        <strong>
                          {formatDateTime(coupon.reservedPaymentDueAt) || '정보 없음'}
                        </strong>
                      </div>
                    </div>

                    <p className="checkout-coupon-notice__footer">
                      기존 예매를 취소하거나 예약이 만료되면
                      쿠폰을 다시 사용할 수 있습니다.
                    </p>
                  </div>
                ))}
              </div>
            )}

            <div className="checkout-row">
              포인트

              <div className="points-control">
                <input
                  type="text"
                  inputMode="numeric"
                  aria-label="사용할 포인트"
                  value={pointAmount}
                  onChange={(event) => setPointAmount(event.target.value.replace(/\D/g, ''))}
                  onBlur={() => setPointAmount(String(appliedPoints))}
                  disabled={!availablePoints}
                />
                <span>P</span>

                <button
                  type="button"
                  disabled={!availablePoints}
                  onClick={() => setPointAmount(String(appliedPoints >= maxUsablePoints ? 0 : maxUsablePoints))}
                >
                  {appliedPoints >= maxUsablePoints && appliedPoints > 0 ? '사용 취소' : '전액 사용'}
                </button>
              </div>
            </div>

            <p className="checkout-hint">
              보유 포인트 {availablePoints.toLocaleString()}P ·
              {' '}사용 가능 포인트만 적용됩니다.
            </p>
          </section>

          <section className="checkout-panel">
            <h2>결제 수단</h2>

            <div className="payment-methods">
              {METHODS.map((item) => (
                <label
                  className={[
                    method === item.key ? 'is-selected' : '',
                    item.enabled ? '' : 'is-disabled',
                  ].join(' ').trim()}
                  key={item.key}
                >
                  <input
                    type="radio"
                    name="payment-method"
                    value={item.key}
                    checked={method === item.key}
                    disabled={!item.enabled}
                    onChange={() => setMethod(item.key)}
                  />

                  {item.label}

                  {!item.enabled && (
                    <small className="method-soon">준비 중</small>
                  )}
                </label>
              ))}
            </div>

            <p className="checkout-hint">
              {USE_MOCK
                ? '테스트 모드에서는 외부 결제창을 열지 않습니다.'
                : '포트원 결제창에서 결제가 진행됩니다. 승인 후 서버에서 결제 금액을 다시 확인합니다.'}
            </p>
          </section>

          {!USE_MOCK && (
            <section className="checkout-panel checkout-terms">
              <h2>약관 동의</h2>

              <label className="term-line is-all">
                <input
                  type="checkbox"
                  checked={allAgreed}
                  onChange={(event) => toggleAll(event.target.checked)}
                />
                전체 동의
              </label>

              {REQUIRED_TERMS.map((term, index) => (
                <label className="term-line" key={term}>
                  <input
                    type="checkbox"
                    checked={agreed[index]}
                    onChange={() => toggleTerm(index)}
                  />
                  [필수] {term}

                  <button
                    type="button"
                    className="term-view"
                    onClick={() => window.alert(
                      `${term}\n\n결제 진행을 위한 필수 동의 항목입니다.`
                    )}
                  >
                    보기
                  </button>
                </label>
              ))}
            </section>
          )}
        </section>

        <aside className="checkout-aside">
          <div className="checkout-performance">
            <div className="poster-placeholder">
              {summary.posterUrl ? (
                <img
                  src={summary.posterUrl}
                  alt={`${summary.performanceTitle} 포스터`}
                  onError={(e) => {
                    e.currentTarget.style.display = 'none';
                  }}
                />
              ) : (
                <span>포스터 없음</span>
              )}
            </div>

            <div>
              <strong>{summary.performanceTitle}</strong>
              <span>{summary.startAt}</span>
              <span>{summary.venueName}</span>
            </div>
          </div>

          <div className="checkout-price-seats">
            {regularSeats.length > 0 && (
              <section className="checkout-seat-group">
                <h3>일반석</h3>
                {regularSeats.map((seat, index) => (
                  <p key={`regular-${seat.label}-${index}`}>
                    {paymentSeatLabel(seat)}<strong>{money(seat.amount)}</strong>
                  </p>
                ))}
              </section>
            )}
            {wheelchairSeats.length > 0 && (
              <section className="checkout-seat-group checkout-seat-group--wheelchair">
                <h3>휠체어석</h3>
                {wheelchairSeats.map((seat, index) => (
                  <p key={`wheelchair-${seat.label}-${index}`}>
                    {paymentSeatLabel(seat)}<strong>{money(seat.amount)}</strong>
                  </p>
                ))}
              </section>
            )}
          </div>

          <dl className="checkout-price-list">
            <div>
              <dt>티켓 금액</dt>
              <dd>{money(total)}</dd>
            </div>

            <div>
              <dt>쿠폰 할인</dt>
              <dd>-{money(couponDiscount)}</dd>
            </div>

            <div>
              <dt>포인트 할인</dt>
              <dd>-{money(appliedPoints)}</dd>
            </div>

            <div>
              <dt>예매 수수료</dt>
              <dd>{money(summary.bookingFee || 0)}</dd>
            </div>
          </dl>

          <div className="checkout-final">
            <span>최종 결제 금액</span>
            <strong>{money(finalAmount)}</strong>
          </div>

          <div className={`checkout-timer ${remaining < 60 ? 'is-urgent' : ''}`}>
            좌석 선점 남은 시간
            <strong>{timeLabel}</strong>
          </div>

          {remaining <= 0 && (
            <p className="checkout-expired">
              좌석 선점 시간이 만료되었습니다. 좌석을 다시 선택해 주세요.
            </p>
          )}

          <button
            className="checkout-pay-button"
            disabled={
              (!USE_MOCK && !allAgreed) ||
              submitting ||
              remaining <= 0
            }
            onClick={handleSubmit}
          >
            {submitting
              ? (USE_MOCK ? '테스트 처리 중…' : '결제창 연결 중…')
              : USE_MOCK
                ? '모의 결제 완료'
                : `${money(finalAmount)} 결제하기`}
          </button>

          <button
            className="checkout-back"
            type="button"
            onClick={() => {
              const scheduleId = summary.scheduleId ?? location.state?.scheduleId;
              if (scheduleId) {
                navigate('/booking/confirm', {
                  state: { scheduleId, resumeTicketSelection: true },
                });
              } else {
                window.alert('좌석 선택 정보를 찾지 못했습니다. 예매 상세에서 다시 시도해 주세요.');
              }
            }}
          >
            ‹ 권종 다시 선택
          </button>
        </aside>
      </div>
    </main>
  );
}
