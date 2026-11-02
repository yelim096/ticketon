import { useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { confirmPayment, createPayment, fetchPaymentSummary } from '../../api/paymentApi';
import Loading from '../../components/common/Loading';
import './PaymentPage.css';

// MVP: 카드만 활성화. 나머지 수단은 PG 별도 계약이 필요해 '준비 중'으로 비활성화한다.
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
const money = (value) => `${Number(value || 0).toLocaleString('ko-KR')}원`;

export default function PaymentPage() {
  const { bookingId } = useParams();
  const navigate = useNavigate();
  const [summary, setSummary] = useState(null);
  const [method, setMethod] = useState('CARD');
  const [buyerTel, setBuyerTel] = useState('');
  const [agreed, setAgreed] = useState([false, false, false]);
  const [pointInput, setPointInput] = useState(''); // 사용할 포인트 (직접 입력, 숫자만)
  const [pointNotice, setPointNotice] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [remaining, setRemaining] = useState(5 * 60 + 12);

  useEffect(() => {
    let active = true;
    fetchPaymentSummary(bookingId)
      .then((res) => {
        if (!active) return;
        setSummary(res.data);
        setPointInput(Number(res.data.appliedPoints || 0) > 0 ? String(res.data.appliedPoints) : '');
        // 서버가 내려준 결제 마감 시각 기준으로 남은 시간을 맞춘다. (목업은 값이 없어 기본값 유지)
        if (res.data.paymentDueAt) {
          const left = Math.floor((new Date(res.data.paymentDueAt).getTime() - Date.now()) / 1000);
          setRemaining(Math.max(0, left));
        }
      })
      .catch(() => { if (active) setError('예매 정보를 불러오지 못했습니다.'); });
    return () => { active = false; };
  }, [bookingId]);

  useEffect(() => {
    if (!summary || remaining <= 0) return undefined;
    const timer = window.setTimeout(() => setRemaining((value) => value - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [summary, remaining]);

  const total = Number(summary?.totalAmount ?? 0);
  const discount = Number(summary?.discountAmount ?? 0);
  const availablePoints = Number(summary?.availablePoints ?? 0);
  // 쓸 수 있는 최대 포인트 = 보유 포인트와 결제할 금액(할인 후) 중 작은 값
  const maxPoints = Math.min(availablePoints, Math.max(0, total - discount));
  const appliedPoints = Math.min(Number(pointInput || 0), maxPoints);
  const finalAmount = Math.max(0, total - discount - appliedPoints + Number(summary?.bookingFee ?? 0));
  const timeLabel = useMemo(() => `${String(Math.floor(remaining / 60)).padStart(2, '0')}:${String(remaining % 60).padStart(2, '0')}`, [remaining]);
  const allAgreed = agreed.every(Boolean);

  // 숫자만 받고, 최대보다 크게 입력하면 최대로 맞춘 뒤 안내
  const changePoints = (text) => {
    const digits = text.replace(/\D/g, '').replace(/^0+(?=\d)/, '');
    if (digits && Number(digits) > maxPoints) {
      setPointInput(String(maxPoints));
      setPointNotice(`최대 ${maxPoints.toLocaleString()}P까지 사용할 수 있어요.`);
      return;
    }
    setPointInput(digits);
    setPointNotice('');
  };
  const useAllPoints = () => {
    setPointNotice('');
    setPointInput(appliedPoints === maxPoints && maxPoints > 0 ? '' : String(maxPoints));
  };

  const toggleAll = (checked) => setAgreed(REQUIRED_TERMS.map(() => checked));
  const toggleTerm = (index) => setAgreed((values) => values.map((value, i) => i === index ? !value : value));

  const handleSubmit = async () => {
    if ((!USE_MOCK && (!allAgreed || !buyerTel.trim())) || remaining <= 0) return;
    setSubmitting(true);
    setError('');
    try {
      const { data: payment } = await createPayment({ bookingId: Number(bookingId), paymentMethod: method, usePoints: appliedPoints > 0, pointAmount: appliedPoints }, finalAmount);
      // 서버가 정한 결제 금액이 화면 금액과 다르면 멈춘다.
      // (예: 서버가 포인트를 화면과 다르게 적용 → 금액 0원으로 결제 없이 예매가 확정되는 일을 막는다)
      if (!USE_MOCK && Number(payment.amount) !== finalAmount) {
        throw new Error(`결제 금액이 화면(${money(finalAmount)})과 서버(${money(payment.amount)})가 다릅니다. 새로고침한 뒤 다시 시도해 주세요.`);
      }
      const snapshot = { ...summary, finalAmount: Number(payment.amount), paymentMethod: method, paymentId: payment.paymentId, orderId: payment.orderId, isMock: USE_MOCK };
      sessionStorage.setItem(`ticketon-payment-${payment.paymentId}`, JSON.stringify(snapshot));

      if (USE_MOCK) {
        const { data: confirmed } = await confirmPayment(payment.paymentId, {
          paymentKey: `mock-${payment.paymentId}`,
          amount: payment.amount,
        });
        if (confirmed.status !== 'PAID') throw new Error(confirmed.failReason || '테스트 결제를 완료하지 못했습니다.');
        navigate(`/payment/result?status=success&paymentId=${payment.paymentId}`, { replace: true });
        return;
      }

      if (Number(payment.amount) === 0) {
        const { data: confirmed } = await confirmPayment(payment.paymentId, {
          paymentKey: `POINTS-${payment.paymentId}`,
          amount: 0,
        });
        if (confirmed.status !== 'PAID') throw new Error(confirmed.failReason || '포인트 결제를 완료하지 못했습니다.');
        navigate(`/payment/result?status=success&paymentId=${payment.paymentId}`, { replace: true });
        return;
      }

      const imp = window.IMP;
      const customerCode = import.meta.env.VITE_PORTONE_CUSTOMER_CODE;
      const channelKey = import.meta.env.VITE_PORTONE_CHANNEL_KEY;
      if (!imp || !customerCode || !channelKey) throw new Error('포트원 결제 설정을 확인해 주세요.');
      imp.init(customerCode);
      const selectedMethod = METHODS.find((item) => item.key === method);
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
          m_redirect_url: `${window.location.origin}/payment/result?paymentId=${payment.paymentId}`,
        }, (response) => {
          // 포트원은 결제가 실패·취소돼도 imp_uid 를 내려주므로 success 로 승인 여부를 판단한다
          if (response?.success === true && response?.imp_uid) resolve(response);
          else {
            console.warn('[PortOne] 결제 미승인', response);
            reject(new Error(response?.error_msg || '결제가 취소되었거나 실패했습니다.'));
          }
        });
      });

      const { data: confirmed } = await confirmPayment(payment.paymentId, {
        paymentKey: result.imp_uid,
        amount: payment.amount,
      });
      if (confirmed.status !== 'PAID') throw new Error(confirmed.failReason || '결제 확인에 실패했습니다.');
      navigate(`/payment/result?status=success&paymentId=${payment.paymentId}`, { replace: true });
    } catch (e) {
      const msg = e.response?.data?.message || e.message || '결제에 실패했습니다.';
      navigate(`/payment/result?status=fail&message=${encodeURIComponent(msg)}`, { replace: true });
    } finally {
      setSubmitting(false);
    }
  };

  if (error && !summary) return <p className="to-payment__failure">{error}</p>;
  if (!summary) return <Loading />;

  return (
    <main className="checkout-page">
      <nav className="checkout-steps" aria-label="예매 진행 단계">
        {['관람일·회차', '좌석 선택', '예매 확인·결제', '예매 완료'].map((step, index) => (
          <span className={index === 2 ? 'is-active' : ''} key={step}><b>{index + 1}</b>{step}</span>
        ))}
      </nav>
      <div className="checkout-layout">
        <section className="checkout-main">
          <h1>예매 확인 · 결제</h1>
          {USE_MOCK && <p className="checkout-hint" role="status">테스트 모드: 실제 결제 없이 모의 결제와 티켓 발급을 진행합니다.</p>}

          <section className="checkout-panel">
            <h2>예매자 정보</h2>
            <div className="buyer-fields">
              <label>이름(닉네임)<input value={summary.buyerName || '[닉네임]'} readOnly /></label>
              <label>이메일<input value={summary.buyerEmail || '[이메일]'} readOnly /></label>
              {!USE_MOCK && <label>연락처<input type="tel" value={buyerTel} onChange={(event) => setBuyerTel(event.target.value)} placeholder="010-1234-5678" /></label>}
            </div>
          </section>

          <section className="checkout-panel">
            <h2>할인 <small>2차</small></h2>
            <label className="checkout-row">쿠폰
              <select value="" disabled={!summary.availableCoupons?.length} onChange={() => {}}>
                <option value="">사용 가능한 쿠폰 [{summary.availableCoupons?.length || 0}]장</option>
                {(summary.availableCoupons || []).map((coupon) => <option key={coupon.id} value={coupon.id}>{coupon.name}</option>)}
              </select>
            </label>
            <div className="checkout-row">포인트
              <div className="points-control">
                <input
                  type="text"
                  inputMode="numeric"
                  value={pointInput}
                  onChange={(e) => changePoints(e.target.value)}
                  disabled={!maxPoints}
                  placeholder="0"
                  aria-label="사용할 포인트"
                />
                <span className="points-unit">P</span>
                <button type="button" disabled={!maxPoints} onClick={useAllPoints}>
                  {appliedPoints === maxPoints && maxPoints > 0 ? '사용 취소' : '전액 사용'}
                </button>
              </div>
            </div>
            <p className="checkout-hint">
              보유 포인트 {availablePoints.toLocaleString()}P · 최대 {maxPoints.toLocaleString()}P 사용 가능
              {pointNotice && <strong className="points-notice"> · {pointNotice}</strong>}
            </p>
          </section>

          <section className="checkout-panel">
            <h2>결제 수단</h2>
            <div className="payment-methods">
              {METHODS.map((item) => (
                <label className={[method === item.key ? 'is-selected' : '', item.enabled ? '' : 'is-disabled'].join(' ').trim()} key={item.key}>
                  <input type="radio" name="payment-method" value={item.key} checked={method === item.key} disabled={!item.enabled} onChange={() => setMethod(item.key)} />
                  {item.label}
                  {!item.enabled && <small className="method-soon">준비 중</small>}
                </label>
              ))}
            </div>
            <p className="checkout-hint">{USE_MOCK ? '테스트 모드에서는 외부 결제창을 열지 않습니다.' : '포트원 결제창에서 결제가 진행됩니다. 승인 후 서버에서 결제 금액을 다시 확인합니다.'}</p>
          </section>

          {!USE_MOCK && <section className="checkout-panel checkout-terms">
            <h2>약관 동의</h2>
            <label className="term-line is-all"><input type="checkbox" checked={allAgreed} onChange={(event) => toggleAll(event.target.checked)} />전체 동의</label>
            {REQUIRED_TERMS.map((term, index) => (
              <label className="term-line" key={term}>
                <input type="checkbox" checked={agreed[index]} onChange={() => toggleTerm(index)} />[필수] {term}
                <button type="button" className="term-view" onClick={() => window.alert(`${term}\n\n결제 진행을 위한 필수 동의 항목입니다.`)}>보기</button>
              </label>
            ))}
          </section>}
        </section>

        <aside className="checkout-aside">
          <div className="checkout-performance">
            <div className="poster-placeholder" />
            <div><strong>{summary.performanceTitle}</strong><span>{summary.startAt}</span><span>{summary.venueName}</span></div>
          </div>
          <div className="checkout-price-seats">
            {summary.seats.map((seat) => <p key={seat}>{seat}<strong>{money(Number(summary.totalAmount) / summary.seats.length)}</strong></p>)}
          </div>
          <dl className="checkout-price-list">
            <div><dt>티켓 금액</dt><dd>{money(total)}</dd></div>
            <div><dt>할인</dt><dd>-{money(discount + appliedPoints)}</dd></div>
            <div><dt>예매 수수료</dt><dd>{money(summary.bookingFee || 0)}</dd></div>
          </dl>
          <div className="checkout-final"><span>최종 결제 금액</span><strong>{money(finalAmount)}</strong></div>
          <div className={`checkout-timer ${remaining < 60 ? 'is-urgent' : ''}`}>좌석 선점 남은 시간 <strong>{timeLabel}</strong></div>
          {remaining <= 0 && <p className="checkout-expired">좌석 선점 시간이 만료되었습니다. 좌석을 다시 선택해 주세요.</p>}
          <button className="checkout-pay-button" disabled={(!USE_MOCK && (!allAgreed || !buyerTel.trim())) || submitting || remaining <= 0} onClick={handleSubmit}>
            {submitting ? (USE_MOCK ? '테스트 처리 중…' : '결제창 연결 중…') : USE_MOCK ? '모의 결제 완료' : `${money(finalAmount)} 결제하기`}
          </button>
          <button className="checkout-back" type="button" onClick={() => navigate(-1)}>‹ 좌석 다시 선택</button>
        </aside>
      </div>
    </main>
  );
}
