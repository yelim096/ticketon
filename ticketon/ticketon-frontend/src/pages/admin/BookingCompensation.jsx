import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { errorText, formatDateTime } from '../../api/api';
import { getBookingCompensations, compensateBooking } from '../../services/adminService';

/*
 * 예매 상세(BookingManage 오른쪽 패널)의 "보상 포인트" 영역.
 * 좌석 파손·시설 문제 등으로 불편을 드린 회원에게 예매 건 기준으로 포인트를 지급한다.
 *  - 이 예매에 지급한 보상 이력을 보여 준다
 *  - [보상 포인트 지급] → 모달에서 포인트·사유 입력 → 지급
 *  - 이미 보상한 예매면 서버가 409(COMPENSATION_ALREADY_GIVEN)로 막고, 한 번 더 확인받은 뒤 추가 지급(additional=true)
 * BookingManage 에서 key={bookingId} 로 그려서 다른 예매를 열면 상태가 새로 시작된다
 */

const REASON_PRESETS = ['좌석 파손으로 다른 좌석 안내', '시설 문제로 관람 불편', '공연 지연으로 불편'];
const AMOUNT_MAX = 1000000;  // 백엔드 AdminBookingCompensationRequest @Max 와 같게 (관리자 포인트 지급 한도와 동일)
const REASON_MAX = 200;      // 백엔드 @Size(max = 200) 과 같게
const EMPTY_FORM = { amount: '', reason: '' };

// 예매 확정·취소 건만 보상 가능 (서버도 같은 조건)
const canCompensate = (booking) => booking.status === 'CONFIRMED' || booking.status === 'CANCELLED';

const point = (v) => `${Number(v ?? 0).toLocaleString()}P`;

export default function BookingCompensation({ booking }) {
  const [histories, setHistories] = useState([]);
  const [loadError, setLoadError] = useState('');
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const savingRef = useRef(false);   // 빠른 두 번 클릭 방지

  const load = async () => {
    try {
      setLoadError('');
      setHistories(await getBookingCompensations(booking.bookingId));
    } catch (e) {
      setLoadError(errorText(e));
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [booking.bookingId]);

  const close = () => {
    if (saving) return;
    setOpen(false);
    setForm(EMPTY_FORM);
  };

  const send = (amount, reason, additional) =>
    compensateBooking(booking.bookingId, { amount, reason, additional });

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (savingRef.current) return;

    const amount = Number(form.amount);
    const reason = form.reason.trim();
    if (!Number.isInteger(amount) || amount < 1 || amount > AMOUNT_MAX) {
      alert(`보상 포인트는 1 ~ ${AMOUNT_MAX.toLocaleString()}P 사이로 입력해 주세요.`);
      return;
    }
    if (!reason) {
      alert('보상 사유를 입력해 주세요.');
      return;
    }
    if (!window.confirm(`${booking.member.nickname} 회원에게 ${point(amount)}를 지급할까요?\n지급 후에는 회원 상세 › 포인트에서 회수할 수 있습니다.`)) {
      return;
    }

    savingRef.current = true;
    setSaving(true);
    try {
      try {
        await send(amount, reason, false);
      } catch (err) {
        // 이미 이 예매에 보상한 경우: 한 번 더 확인받고 추가 지급
        if (err.response?.data?.code !== 'COMPENSATION_ALREADY_GIVEN') throw err;
        const ok = window.confirm('이 예매에는 이미 보상 포인트를 지급했습니다.\n그래도 추가로 지급할까요?');
        if (!ok) return;
        await send(amount, reason, true);
      }
      alert(`${point(amount)}를 지급했습니다.`);
      setOpen(false);
      setForm(EMPTY_FORM);
      load();
    } catch (err) {
      alert('지급에 실패했습니다. ' + errorText(err));
    } finally {
      savingRef.current = false;
      setSaving(false);
    }
  };

  const total = histories.reduce((sum, h) => sum + Number(h.amount ?? 0), 0);

  // 금액을 정할 때 참고: 결제금액 · 좌석 수 · 1석 가격 (보상 금액은 관리자가 직접 입력)
  const seatPrices = (booking.seats ?? []).map((s) => Number(s.price ?? 0));
  const maxSeatPrice = seatPrices.length > 0 ? Math.max(...seatPrices) : 0;

  return (
    <div className="booking-comp">
      <h3 className="admin-section-title">
        보상 포인트
        {histories.length > 0 && <span className="booking-comp-total"> · 총 {point(total)}</span>}
      </h3>

      {loadError && <p className="admin-message admin-error">{loadError}</p>}
      {!loadError && histories.length === 0 && <p className="admin-message">지급한 보상이 없습니다.</p>}
      {histories.length > 0 && (
        <ul className="booking-comp-list">
          {histories.map((h) => (
            <li key={h.pointHistoryId}>
              <div className="booking-comp-row">
                <strong>+{point(h.amount)}</strong>
                <span className="cell-sub">{formatDateTime(h.createdAt)}</span>
              </div>
              <div className="cell-sub">{h.description}</div>
            </li>
          ))}
        </ul>
      )}

      {canCompensate(booking) && (
        <button type="button" className="admin-btn admin-btn-outline booking-comp-open" onClick={() => setOpen(true)}>
          보상 포인트 지급
        </button>
      )}

      {/* 취소·환불 모달과 같은 이유로 body 아래에 그린다 (상세 패널 sticky·transform 에 갇히지 않게) */}
      {open &&
        createPortal(
          <div className="admin-page admin-modal-backdrop" onClick={close}>
            <div className="admin-modal booking-cancel-modal" onClick={(e) => e.stopPropagation()}>
              <h2>보상 포인트 지급</h2>

              <dl className="admin-dl booking-cancel-summary">
                <dt>예매번호</dt>
                <dd>{booking.bookingNumber}</dd>
                <dt>회원</dt>
                <dd>
                  {booking.member.nickname} · {booking.member.loginId}
                </dd>
                <dt>공연</dt>
                <dd>
                  {booking.performanceTitle ?? '-'} · {formatDateTime(booking.startAt)}
                </dd>
              </dl>

              <form className="admin-form" onSubmit={handleSubmit}>
                <label>
                  보상 포인트 (P)
                  <input
                    type="number"
                    min={1}
                    max={AMOUNT_MAX}
                    step={1}
                    value={form.amount}
                    onChange={(e) => setForm({ ...form, amount: e.target.value })}
                    placeholder="지급할 포인트를 입력해 주세요"
                    autoFocus
                  />
                </label>
                <p className="admin-form-help">
                  {Number(form.amount) > 0 && <strong className="booking-cancel-refund">{point(form.amount)} · </strong>}
                  참고: 결제금액 {Number(booking.finalAmount ?? 0).toLocaleString()}원 · 좌석 {seatPrices.length}석
                  {maxSeatPrice > 0 && ` (1석 ${maxSeatPrice.toLocaleString()}원)`}
                </p>

                <label>
                  사유
                  <textarea
                    rows={3}
                    maxLength={REASON_MAX}
                    value={form.reason}
                    onChange={(e) => setForm({ ...form, reason: e.target.value })}
                    placeholder="예) 좌석 파손으로 다른 좌석 안내"
                  />
                </label>
                <div className="booking-comp-presets">
                  {REASON_PRESETS.map((r) => (
                    <button
                      type="button"
                      key={r}
                      className="admin-btn admin-btn-text"
                      onClick={() => setForm((prev) => ({ ...prev, reason: r }))}
                    >
                      {r}
                    </button>
                  ))}
                </div>
                <p className="admin-form-help">
                  {form.reason.length} / {REASON_MAX}자 · 회원 포인트 내역에 "[예매 보상] {booking.bookingNumber} · 사유"로 보입니다.
                </p>

                <div className="admin-form-actions">
                  <button type="button" className="admin-btn" onClick={close} disabled={saving}>
                    닫기
                  </button>
                  <button type="submit" className="admin-btn admin-btn-primary" disabled={saving}>
                    {saving ? '지급 중...' : '지급'}
                  </button>
                </div>
              </form>
            </div>
          </div>,
          document.body
        )}
    </div>
  );
}