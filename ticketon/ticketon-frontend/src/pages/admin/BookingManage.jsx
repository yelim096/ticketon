import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { getAdminBookings, getAdminBooking, cancelAdminBooking, resolveRefundPending, downloadBookingsCsv } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import AdminPagination from './AdminPagination';
import useListParams from './useListParams';
import BookingCompensation from './BookingCompensation';
import { gradeLabel } from './gradeLabel';
import './Admin.css';
import { Link, useSearchParams } from 'react-router-dom';


const PAGE_SIZE = 10;
const BOOKING_STATUS = [
  { value: '', label: '전체' },
  { value: 'PENDING', label: '결제 대기' },
  { value: 'CONFIRMED', label: '예매 확정' },
  { value: 'CANCELLED', label: '취소' },
  { value: 'EXPIRED', label: '기한 만료' },
];

const PAYMENT_STATUS = [
  { value: '', label: '전체' },
  { value: 'READY', label: '결제 전' },
  { value: 'PAID', label: '결제 완료' },
  { value: 'REFUNDED', label: '환불' },
  { value: 'CANCELLED', label: '결제 취소' },
  { value: 'FAILED', label: '결제 실패' },
];

const PAYMENT_METHOD = { CARD: '카드', TRANSFER: '계좌이체', EASY_PAY: '간편결제' };
const TICKET_STATUS = { ISSUED: '발급', USED: '사용', CANCELLED: '취소' };

const labelOf = (list, value) => list.find((s) => s.value === value)?.label ?? value ?? '-';
// 환불 대기 = 예매는 취소됐는데 결제는 아직 PAID (대시보드 "환불 대기"와 같은 기준)
const isRefundPending = (status, paymentStatus) => status === 'CANCELLED' && paymentStatus === 'PAID';
const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;
const point = (v) => `${Number(v ?? 0).toLocaleString()}P`;

// 좌석 위치: '1층 A열 3번' (값이 없는 칸은 건너뜀)
const seatText = (s) =>
  [s.section, s.rowLabel && `${s.rowLabel}열`, s.seatNumber && `${s.seatNumber}번`].filter(Boolean).join(' ');

const EMPTY_SEARCH = { from: '', to: '', status: '', paymentStatus: '', q: '' };
/*
 * 수수료 직접 입력값 정리: 숫자만 남기고(-, +, 소수점, e 는 지움) 최대값을 넘으면 최대값으로
 * '-1000' 을 붙여 넣어도 '1000', '00500' → '500', 빈칸은 그대로 빈칸
 */
const feeInputOf = (raw, max) => {
  const digits = String(raw).replace(/\D/g, '').replace(/^0+(?=\d)/, '');
  if (digits === '') return '';
  return String(Math.min(Number(digits), max));
};

// feeMode: full(전액 환불) / policy(회원 정책 수수료) / custom(직접 입력)
const EMPTY_CANCEL = { reason: '', cancelFee: '', feeMode: 'full' };

// ===== 회원 취소 정책 (백엔드 BookingCancellationPolicy 와 같게 유지) =====
//  관람일 8일 전 이상 0% / 7~4일 전 20% / 3~1일 전 30% / 당일·이후 회원은 취소 불가
//  수수료 = 결제 금액 × 수수료율(%) ÷ 100, 원 단위 반올림 (백엔드 HALF_UP 과 같음)
//  ※ 관리자 취소는 날짜 제한이 없고 수수료도 직접 정함 → 여기 값은 "선택지로 보여 주기" 용도
const policyRateOf = (days) => (days >= 8 ? 0 : days >= 4 ? 20 : 30);   // 퍼센트(정수)

// 관람일까지 남은 날 수 · 수수료율(%) · 수수료 (closed: 회원 정책상 취소 불가 기간)
const policyFeeOf = (startAt, paidAmount) => {
  if (!startAt) return null;
  const showDay = new Date(`${startAt.slice(0, 10)}T00:00:00`);   // 관람일 0시
  const today = new Date();
  today.setHours(0, 0, 0, 0);                                      // 오늘 0시
  const days = Math.round((showDay - today) / 86_400_000);

  if (days <= 0) return { days, rate: 0, fee: 0, closed: true };
  const rate = policyRateOf(days);
  // 정수끼리 곱한 뒤 100 으로 나눠 반올림 → 0.3 같은 소수 곱셈 오차 없이 백엔드와 1원까지 같게
  const fee = Math.round((Number(paidAmount ?? 0) * rate) / 100);
  return { days, rate, fee, closed: false };
};

// 정책 한 줄 설명: '관람 5일 전 · 수수료 20% (2,000원)'
const policyText = (policy) => {
  if (policy.closed) return '관람일 당일·이후 — 회원은 직접 취소할 수 없음';
  if (policy.rate === 0) return `관람 ${policy.days}일 전 · 수수료 없음 (전액 환불)`;
  return `관람 ${policy.days}일 전 · 수수료 ${policy.rate}% (${won(policy.fee)})`;
};

const CANCELLED_BY_LABEL = { MEMBER: '회원', ADMIN: '관리자', SYSTEM: '자동' };
const REASON_MAX = 200;

// 관리자 취소 가능: 예매 확정 + 결제 완료 + 입장(USED)한 티켓 없음 (서버도 같은 조건으로 한 번 더 검사)
const canCancel = (d) =>
  d.status === 'CONFIRMED' &&
  d.payment?.status === 'PAID' &&
  !d.seats.some((s) => s.ticketStatus === 'USED');

/*
 * 주소의 ?memberId=3&member=user01 → 그 회원의 예매만 (회원 상세의 [예매 내역] 버튼)
 * 주소의 ?bookingId=83 → 들어오자마자 그 예매 상세를 연다 (좌석 현황의 [예매 #83] 링크)
 * memberId 가 바뀌면(뒤로 가기 등) key 로 화면을 새로 그려서 페이지·상세·검색 조건이 섞이지 않게 한다
 */
export default function BookingManage() {
  const [searchParams] = useSearchParams();
  const onlyDigits = (v) => (/^\d+$/.test(v ?? '') ? v : '');   // 숫자가 아니면 무시
  const memberId = onlyDigits(searchParams.get('memberId'));
  const bookingId = onlyDigits(searchParams.get('bookingId'));
  return (
    <BookingManageView
      key={memberId}
      memberId={memberId}
      memberLabel={searchParams.get('member') ?? ''}
      initialBookingId={bookingId}
    />
  );
}

function BookingManageView({ memberId, memberLabel, initialBookingId }) {
  const [, setSearchParams] = useSearchParams();

  // 검색 조건·페이지는 주소에 저장 (?status=CONFIRMED&from=2026-11-01&page=2)
  // → 회원 상세·배치도에 갔다 오거나 새로고침해도 보던 목록 그대로 (?memberId=·?bookingId= 는 그대로 둠)
  // 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔 (form 은 주소의 값으로 시작)
  const { search, page, update, urlWith } = useListParams(EMPTY_SEARCH);
  const [form, setForm] = useState(search);
  const setPage = (next) => update({ page: next });

  const [result, setResult] = useState({ content: [], page: { totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // 선택한 예매 상세
  const [detail, setDetail] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  // 관리자 취소·환불 폼 (상세 패널 아래쪽)
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelForm, setCancelForm] = useState(EMPTY_CANCEL);
  const [cancelling, setCancelling] = useState(false);

  const [downloading, setDownloading] = useState(false);   // 엑셀 다운로드 중

  // 취소 후 목록을 다시 불러오기 위한 값 (바뀌면 useEffect 가 다시 실행됨)
  const [reloadKey, setReloadKey] = useState(0);

  // 페이지·조건을 빠르게 바꿀 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록
  const requestIdRef = useRef(0);

  useEffect(() => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;

    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const data = await getAdminBookings({ ...search, memberId, page, size: PAGE_SIZE });
        if (isLatest()) setResult(data);
      } catch (e) {
        if (isLatest()) setError(errorText(e));
      } finally {
        if (isLatest()) setLoading(false);
      }
    };
    load();
  }, [search, page, reloadKey]);

  // 조회 버튼: 검색어까지 확정
  const handleSearch = (e) => {
    e.preventDefault();
    update({ ...form, q: form.q.trim(), page: 0 });
    setDetail(null);
  };

  // 날짜·상태는 고르는 즉시 조회 (검색어는 마지막으로 '조회'한 값 그대로)
  const changeFilter = (name, value) => {
    setForm((prev) => ({ ...prev, [name]: value }));
    update({ [name]: value, page: 0 });
    setDetail(null);
  };

  const handleReset = () => {
    setForm(EMPTY_SEARCH);
    update({ ...EMPTY_SEARCH, page: 0 });
    setDetail(null);
  };

  const closeCancelForm = () => {
    setCancelOpen(false);
    setCancelForm(EMPTY_CANCEL);
  };

  const openDetail = async (bookingId) => {
    closeCancelForm();
    try {
      setDetailLoading(true);
      setDetail(await getAdminBooking(bookingId));
    } catch (e) {
      alert(errorText(e));
    } finally {
      setDetailLoading(false);
    }
  };

  // ?bookingId=83 이 주소에 있으면 그 예매 상세를 연다 (들어올 때 + 주소의 bookingId 가 바뀔 때)
  useEffect(() => {
    if (initialBookingId) openDetail(Number(initialBookingId));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialBookingId]);

  // 상세 닫기: 주소의 ?bookingId 도 지운다 (안 지우면 새로고침할 때 닫은 상세가 다시 열림)
  const closeDetail = () => {
    setDetail(null);
    closeCancelForm();
    if (initialBookingId) {
      setSearchParams((prev) => {
        const next = new URLSearchParams(prev);
        next.delete('bookingId');
        return next;
      }, { replace: true });
    }
  };

  const handleCancel = async (e) => {
    e.preventDefault();
    const reason = cancelForm.reason.trim();
    const cancelFee = Number(cancelForm.cancelFee || 0);
    const paidAmount = Number(detail.payment.amount);

    if (!reason) {
      alert('취소 사유를 입력해 주세요.');
      return;
    }
    // 환불액이 0원이 되면 안 됨 (포트원은 0원 취소를 전액 취소로 볼 수 있음) → 수수료는 결제금액 미만
    const maxFee = Math.max(paidAmount - 1, 0);
    if (!Number.isInteger(cancelFee) || cancelFee < 0 || cancelFee > maxFee) {
      alert(`취소 수수료는 0원 ~ ${won(maxFee)} 사이로 입력해 주세요.`);
      return;
    }

    // PG 환불은 되돌릴 수 없어서 한 번 더 확인
    const usedPoint = Number(detail.pointUsed ?? 0);
    const message =
      `예매번호 ${detail.bookingNumber}\n` +
      `카드 환불 ${won(paidAmount - cancelFee)} (수수료 ${won(cancelFee)})\n` +
      (usedPoint > 0 ? `포인트 복구 ${point(usedPoint)}\n` : '') +
      '\n예매를 취소하고 환불할까요? 되돌릴 수 없습니다.';
    if (!window.confirm(message)) return;

    try {
      setCancelling(true);
      const updated = await cancelAdminBooking(detail.bookingId, { reason, cancelFee });
      setDetail(updated);              // 응답이 바뀐 상세라서 바로 갱신
      closeCancelForm();
      setReloadKey((key) => key + 1);  // 목록의 상태 뱃지도 갱신
      alert('예매를 취소하고 환불했습니다.');
    } catch (e) {
      alert(errorText(e));
    } finally {
      setCancelling(false);
    }
  };

    // ===== 환불 대기 정리 =====
  const handleResolveRefund = async (pgRefund) => {
    if (cancelling) return;
    const refund = Number(detail.payment.amount) - Number(detail.cancelFee ?? 0);
    const guide = pgRefund
      ? `포트원에 ${won(refund)} 환불을 다시 요청합니다.\n실패하면 상태는 그대로 남습니다.`
      : `포트원 콘솔에서 이미 ${won(refund)}을 환불했을 때만 사용하세요.\n결제사 요청 없이 상태만 "환불"로 바꿉니다.`;
    const reason = window.prompt(`${guide}\n\n처리 사유를 입력해 주세요.`, pgRefund ? 'PG 환불 누락 재처리' : 'PG 콘솔에서 직접 환불');
    if (reason === null) return;                    // 취소 누름
    if (!reason.trim()) {
      alert('처리 사유를 입력해 주세요.');
      return;
    }
    try {
      setCancelling(true);
      const updated = await resolveRefundPending(detail.bookingId, { reason: reason.trim(), pgRefund });
      setDetail(updated);
      setReloadKey((key) => key + 1);   // 목록 배지도 갱신
      alert('환불 대기를 정리했습니다.');
    } catch (e) {
      alert('처리하지 못했습니다. ' + errorText(e));
    } finally {
      setCancelling(false);
    }
  };

  // 엑셀(CSV) 다운로드: 지금 목록에 적용된 조건(search) + 회원 조건 그대로. 입력만 하고 '조회'를 안 누른 검색어는 포함 안 됨
  const handleDownload = async () => {
    try {
      setDownloading(true);
      await downloadBookingsCsv({ ...search, memberId, memberLabel });
    } catch (e) {
      alert('다운로드에 실패했습니다. ' + errorText(e));
    } finally {
      setDownloading(false);
    }
  };

  // 회원 조건 해제 → 주소에서 memberId 를 빼면 전체 예매 화면으로 다시 그려짐
  const clearMember = () => setSearchParams({});

  const { content: bookings, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 예매 관리</p>
      <div className="admin-page-header">
        <h1>예매·결제 관리</h1>
        <div className="admin-page-actions">
          <button
            type="button"
            className="admin-btn admin-btn-lg"
            onClick={handleDownload}
            disabled={downloading || pageInfo.totalElements === 0}
            title="지금 검색 조건의 예매 전체를 CSV(엑셀)로 받습니다"
          >
            {downloading ? '내려받는 중...' : '엑셀 다운로드'}
          </button>
        </div>
      </div>

      {/* 회원 상세에서 들어온 경우: 이 회원의 예매만 보는 중 */}
      {memberId && (
        <div className="admin-member-filter">
          <span>
            <strong>{memberLabel || `회원 #${memberId}`}</strong> 회원의 예매만 보고 있습니다.
          </span>
          <Link className="admin-btn admin-btn-text" to={`/admin/members/${memberId}`}>회원 상세 ›</Link>
          <button type="button" className="admin-btn admin-btn-outline" onClick={clearMember}>
            전체 예매 보기
          </button>
        </div>
      )}

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <div className="admin-field">
            예매일
            <div className="admin-date-range">
              <input
                type="date"
                aria-label="예매일 시작"
                value={form.from}
                max={form.to || undefined}
                onChange={(e) => changeFilter('from', e.target.value)}
              />
              <span>~</span>
              <input
                type="date"
                aria-label="예매일 종료"
                value={form.to}
                min={form.from || undefined}
                onChange={(e) => changeFilter('to', e.target.value)}
              />
            </div>
          </div>
          <label className="admin-field">
            예매 상태
            <select value={form.status} onChange={(e) => changeFilter('status', e.target.value)}>
              {BOOKING_STATUS.map((s) => (
                <option key={s.value} value={s.value}>{s.label}</option>
              ))}
            </select>
          </label>
          <label className="admin-field">
            결제 상태
            <select value={form.paymentStatus} onChange={(e) => changeFilter('paymentStatus', e.target.value)}>
              {PAYMENT_STATUS.map((s) => (
                <option key={s.value} value={s.value}>{s.label}</option>
              ))}
            </select>
          </label>
          <label className="admin-field admin-field-grow">
            예매번호 / 아이디 / 이메일
            <input
              value={form.q}
              onChange={(e) => setForm({ ...form, q: e.target.value })}
              placeholder="검색어 입력"
            />
          </label>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">
            조회
          </button>
          <button type="button" className="admin-btn admin-btn-text admin-btn-lg" onClick={handleReset}>
            초기화
          </button>
        </form>
      </div>

      <div className={detail ? 'admin-split' : undefined}>
        {/* 목록 */}
        <div className="admin-card">
          <div className="admin-card-header">
            <h2 className="admin-card-title">총 {pageInfo.totalElements.toLocaleString()}건</h2>
            <span className="admin-card-hint">줄을 누르면 오른쪽에 상세가 표시됩니다</span>
          </div>

          {loading && <p className="admin-empty">불러오는 중...</p>}
          {error && <p className="admin-empty admin-error">{error}</p>}

          {!loading && !error && (
            <div className="admin-table-wrap">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>예매번호</th>
                    <th>회원</th>
                    <th>공연 / 회차</th>
                    <th className="text-right">좌석</th>
                    <th className="text-right">결제금액</th>
                    <th className="text-center">예매</th>
                    <th className="text-center">결제</th>
                    <th>예매일시</th>
                  </tr>
                </thead>
                <tbody>
                  {bookings.length === 0 ? (
                    <tr>
                      <td colSpan={8} className="admin-empty">예매 내역이 없습니다.</td>
                    </tr>
                  ) : (
                    bookings.map((b) => (
                      <tr
                        key={b.bookingId}
                        className={`is-clickable ${detail?.bookingId === b.bookingId ? 'is-selected' : ''}`}
                        onClick={() => openDetail(b.bookingId)}
                        tabIndex={0}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') openDetail(b.bookingId);
                        }}
                      >
                        <td className="nowrap">{b.bookingNumber}</td>
                        <td>{b.loginId ?? b.name}</td>
                        <td>
                          <div className="cell-main">{b.performanceTitle ?? '-'}</div>
                          <div className="cell-sub">{formatDateTime(b.startAt)}</div>
                        </td>
                        <td className="text-right nowrap">{b.seatCount}석</td>
                        <td className="text-right nowrap"><strong>{won(b.finalAmount)}</strong></td>
                        <td className="text-center">
                          <span className={`status-badge status-${b.status.toLowerCase()}`}>
                            {labelOf(BOOKING_STATUS, b.status)}
                          </span>
                        </td>
                        <td className="text-center">
                          {isRefundPending(b.status, b.paymentStatus) ? (
                            <span className="status-badge pay-refund-pending" title="예매는 취소됐지만 결제가 아직 환불되지 않았습니다">
                              환불 대기
                            </span>
                          ) : b.paymentStatus ? (
                            <span className={`status-badge pay-${b.paymentStatus.toLowerCase()}`}>
                              {labelOf(PAYMENT_STATUS, b.paymentStatus)}
                            </span>
                          ) : (
                            '-'
                          )}
                        </td>
                        <td className="nowrap">{formatDateTime(b.createdAt)}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          )}

          <AdminPagination page={page} totalPages={pageInfo.totalPages} onChange={setPage} />
        </div>

        {/* 상세 (오른쪽 패널) */}
        {detail && (
          <aside className="admin-side-panel" aria-busy={detailLoading}>
            <div className="side-panel-head">
              <h2>예매 상세</h2>
              <button type="button" className="admin-btn admin-btn-text" onClick={closeDetail} aria-label="닫기">
                ✕
              </button>
            </div>

            <dl className="admin-dl detail-dl">
              <dt>예매번호</dt>
              <dd><strong>{detail.bookingNumber}</strong></dd>
              <dt>상태</dt>
              <dd>
                <span className={`status-badge status-${detail.status.toLowerCase()}`}>
                  {labelOf(BOOKING_STATUS, detail.status)}
                </span>
              </dd>
              <dt>회원</dt>
              <dd>
                {/* 회원 상세로 이동 (예매 내역 ↔ 회원 상세 왕복) */}
                <Link className="admin-link" to={`/admin/members/${detail.member.memberId}`}>
                  {detail.member.name} · {detail.member.loginId}
                </Link>
                {detail.member.email && <div className="cell-sub">{detail.member.email}</div>}
              </dd>
              <dt>공연</dt>
              <dd>{detail.performanceTitle ?? '-'}</dd>
              <dt>회차</dt>
              <dd>{formatDateTime(detail.startAt)}</dd>
              <dt>공연장</dt>
              <dd>{detail.venueName ?? '-'}</dd>
              <dt>예매일시</dt>
              <dd>{formatDateTime(detail.createdAt)}</dd>
              {detail.cancelledAt && (
                <>
                  <dt>취소일시</dt>
                  <dd>
                    {formatDateTime(detail.cancelledAt)}
                    {detail.cancelledBy && (
                      <span className="cell-sub"> ({CANCELLED_BY_LABEL[detail.cancelledBy] ?? detail.cancelledBy})</span>
                    )}
                  </dd>
                  {Number(detail.cancelFee) > 0 && (
                    <>
                      <dt>취소 수수료</dt>
                      <dd>{won(detail.cancelFee)}</dd>
                    </>
                  )}
                </>
              )}
              {/* 확정 예매: 지금 회원이 취소하면 수수료가 얼마인지 (문의 응대용) */}
              {detail.status === 'CONFIRMED' && detail.payment?.status === 'PAID' && (() => {
                const policy = policyFeeOf(detail.startAt, detail.payment.amount);
                return policy && (
                  <>
                    <dt>회원 취소 시</dt>
                    <dd className={policy.closed ? 'cell-sub' : undefined}>{policyText(policy)}</dd>
                  </>
                );
              })()}
            </dl>

            <h3 className="admin-section-title booking-seat-title">
              좌석 · 티켓
              {/* 회차 좌석 현황 화면에서 이 예매 좌석만 강조해서 보기 (취소된 예매도 "어느 자리였는지" 확인 가능) */}
              {detail.scheduleId && detail.seats.length > 0 && (
                <Link
                  className="admin-link booking-seat-map-link"
                  to={`/admin/schedules/${detail.scheduleId}/seats?seats=${detail.seats
                    .map((s) => s.scheduleSeatId)
                    .join(',')}&booking=${encodeURIComponent(detail.bookingNumber)}&bookingId=${detail.bookingId}`}
                  /* 배치도의 [‹ 예매 상세로]가 "보던 목록(조건·페이지) + 이 예매 상세"로 돌아오게 */
                  state={{ bookingListUrl: urlWith({ bookingId: detail.bookingId }) }}
                >
                  배치도에서 보기 ›
                </Link>
              )}
            </h3>
            <ul className="booking-seat-list">
              {detail.seats.map((s) => (
                <li key={s.bookingSeatId}>
                  <span>
                    <strong>{gradeLabel(s.seatGrade)}</strong> · {seatText(s)}
                  </span>
                  <span className="booking-seat-right">
                    {won(s.price)}
                    {s.ticketStatus && (
                      <span className={`status-badge ticket-${s.ticketStatus.toLowerCase()}`}>
                        {TICKET_STATUS[s.ticketStatus] ?? s.ticketStatus}
                      </span>
                    )}
                  </span>
                </li>
              ))}
            </ul>

            <h3 className="admin-section-title">결제</h3>
            {detail.payment ? (
              <dl className="admin-dl detail-dl">
                <dt>상태</dt>
                <dd>
                  <span className={`status-badge pay-${detail.payment.status.toLowerCase()}`}>
                    {labelOf(PAYMENT_STATUS, detail.payment.status)}
                  </span>
                </dd>
                <dt>결제수단</dt>
                <dd>{PAYMENT_METHOD[detail.payment.method] ?? detail.payment.method ?? '-'}</dd>
                <dt>결제 키</dt>
                <dd className="cell-sub">{detail.payment.paymentKey ?? '-'}</dd>
                <dt>결제일시</dt>
                <dd>{formatDateTime(detail.payment.paidAt)}</dd>
                {detail.payment.refundedAt && (
                  <>
                    <dt>환불</dt>
                    <dd>
                      {won(detail.payment.refundAmount)} · {formatDateTime(detail.payment.refundedAt)}
                    </dd>
                  </>
                )}
              </dl>
            ) : (
              <p className="admin-message">결제 정보가 없습니다.</p>
            )}

            {/* 금액 요약 */}
            <dl className="booking-amount">
              <dt>총액</dt>
              <dd>{won(detail.totalAmount)}</dd>
              <dt>쿠폰 할인</dt>
              <dd>{Number(detail.couponDiscount) > 0 ? `-${won(detail.couponDiscount)}` : won(0)}</dd>
              <dt>포인트 사용</dt>
              <dd>{Number(detail.pointUsed) > 0 ? `-${point(detail.pointUsed)}` : point(0)}</dd>
              <dt className="is-total">결제금액</dt>
              <dd className="is-total">{won(detail.finalAmount)}</dd>
            </dl>

            {/* 관리자 취소·환불 (금액 요약 아래) */}
            {/* 환불 대기 정리 (예매 취소 + 결제 PAID) */}
            {detail.payment && isRefundPending(detail.status, detail.payment.status) && (
              <div className="booking-refund-pending">
                <p className="admin-message admin-error">
                  예매는 취소됐지만 결제가 아직 환불되지 않았습니다.
                </p>
                <div className="admin-form-actions">
                  <button
                    type="button"
                    className="admin-btn admin-btn-primary"
                    onClick={() => handleResolveRefund(true)}
                    disabled={cancelling}
                  >
                    환불 다시 요청
                  </button>
                  <button
                    type="button"
                    className="admin-btn"
                    onClick={() => handleResolveRefund(false)}
                    disabled={cancelling}
                  >
                    환불 완료로 표시
                  </button>
                </div>
              </div>
            )}
            {canCancel(detail) && (
              <button
                type="button"
                className="admin-btn admin-btn-primary admin-btn-lg booking-cancel-open"
                onClick={() => setCancelOpen(true)}
              >
                예매 취소 · 환불
              </button>
            )}

            {/* 보상 포인트 (좌석 파손 등) — 예매가 바뀌면 key 로 새로 그려서 이력·입력값이 섞이지 않게 */}
            <BookingCompensation key={detail.bookingId} booking={detail} />

            {/*
              취소 · 환불 입력 (모달)
              상세 패널(aside)은 sticky·좁은 화면 transform 이 걸려 있어서, 안에 두면 모달이 패널에 갇히거나 사이드바 밑에 깔린다
              → createPortal 로 body 바로 아래에 그린다 (React 이벤트·state 는 그대로 이 컴포넌트 것)
              body 아래는 .admin-page 밖이라 색상 변수·입력칸 스타일이 안 붙으므로 배경에 admin-page 클래스를 같이 준다
              (padding·background 는 Admin.css 에서 뒤에 나오는 .admin-modal-backdrop 값이 이김)
            */}
            {canCancel(detail) && cancelOpen && createPortal(
              <div className="admin-page admin-modal-backdrop" onClick={() => !cancelling && closeCancelForm()}>
                <div className="admin-modal booking-cancel-modal" onClick={(e) => e.stopPropagation()}>
                  <h2>예매 취소 · 환불</h2>

                  {/* 어떤 예매를 취소하는지 한 번 더 보여 줌 */}
                  <dl className="admin-dl booking-cancel-summary">
                    <dt>예매번호</dt>
                    <dd>{detail.bookingNumber}</dd>
                    <dt>카드 결제</dt>
                    <dd>{won(detail.payment.amount)}</dd>
                    {Number(detail.pointUsed) > 0 && (
                      <>
                        <dt>포인트 사용</dt>
                        <dd>{point(detail.pointUsed)}</dd>
                      </>
                    )}
                  </dl>

                  <form onSubmit={handleCancel} className="admin-form">
                    <label>
                      취소 사유
                      <textarea
                        value={cancelForm.reason}
                        onChange={(e) => setCancelForm({ ...cancelForm, reason: e.target.value })}
                        rows={3}
                        maxLength={REASON_MAX}
                        placeholder="예) 주최측 사정으로 인한 취소, 고객 요청(전화 접수)"
                        autoFocus
                      />
                    </label>
                    <p className="admin-form-help">
                      {cancelForm.reason.length} / {REASON_MAX}자
                    </p>

                    {/*
                      취소 수수료: 카드 3개 중 하나를 고른다 (입력칸 하나만 있으면 눈에 잘 안 띄어서)
                      - 전액 환불: 주최 측 사정 등 (기본값)
                      - 회원 정책: 관람일까지 남은 날로 계산한 20%/30% (수수료가 있는 기간에만 보임)
                      - 직접 입력: 협의한 금액
                    */}
                    {(() => {
                      const policy = policyFeeOf(detail.startAt, detail.payment.amount);
                      const showPolicy = policy && !policy.closed && policy.fee > 0;
                      const choose = (feeMode, cancelFee) => setCancelForm({ ...cancelForm, feeMode, cancelFee });
                      // 직접 입력 최대값: 결제 금액 - 1원 (환불액이 0원이 되면 안 됨)
                      const maxFee = Math.max(Number(detail.payment.amount) - 1, 0);
                      return (
                        <fieldset className="booking-fee" disabled={cancelling}>
                          <legend>취소 수수료</legend>
                          <div className="booking-fee-choices">
                            <button
                              type="button"
                              className={`booking-fee-choice${cancelForm.feeMode === 'full' ? ' is-active' : ''}`}
                              aria-pressed={cancelForm.feeMode === 'full'}
                              onClick={() => choose('full', '')}
                            >
                              <strong>전액 환불</strong>
                              <span>수수료 0원</span>
                            </button>
                            {showPolicy && (
                              <button
                                type="button"
                                className={`booking-fee-choice${cancelForm.feeMode === 'policy' ? ' is-active' : ''}`}
                                aria-pressed={cancelForm.feeMode === 'policy'}
                                onClick={() => choose('policy', String(policy.fee))}
                              >
                                <strong>회원 정책 {policy.rate}%</strong>
                                <span>관람 {policy.days}일 전 · {won(policy.fee)}</span>
                              </button>
                            )}
                            <button
                              type="button"
                              className={`booking-fee-choice${cancelForm.feeMode === 'custom' ? ' is-active' : ''}`}
                              aria-pressed={cancelForm.feeMode === 'custom'}
                              onClick={() => choose('custom', cancelForm.cancelFee)}
                            >
                              <strong>직접 입력</strong>
                              <span>협의한 금액</span>
                            </button>
                          </div>

                          {cancelForm.feeMode === 'custom' && (
                            <label className="booking-fee-input">
                              수수료 (원)
                              <input
                                type="text"
                                inputMode="numeric"
                                value={cancelForm.cancelFee}
                                onChange={(e) =>
                                  setCancelForm({ ...cancelForm, cancelFee: feeInputOf(e.target.value, maxFee) })
                                }
                                placeholder="0"
                                autoFocus
                              />
                              <small className="booking-fee-max">최대 {won(maxFee)}</small>
                            </label>
                          )}

                          {/* 회원 정책 안내: 수수료 없는 기간·당일 이후일 때도 상황을 알려 줌 */}
                          {policy && (
                            <p className={`booking-fee-policy${policy.closed ? ' is-closed' : ''}`}>
                              회원 정책 기준: {policyText(policy)}
                              {policy.closed && ' · 관리자 취소는 가능합니다'}
                            </p>
                          )}
                        </fieldset>
                      );
                    })()}

                    {/* 환불 예정 금액: 수수료를 입력하면 바로 바뀌고, 크게 보여서 잘못 입력했는지 한눈에 확인 */}
                    <div className="booking-refund-box">
                      <div className="booking-refund-row">
                        <span>카드 결제</span>
                        <span>{won(detail.payment.amount)}</span>
                      </div>
                      <div className={`booking-refund-row${Number(cancelForm.cancelFee || 0) > 0 ? ' is-fee' : ''}`}>
                        <span>취소 수수료</span>
                        <span>- {won(cancelForm.cancelFee || 0)}</span>
                      </div>
                      <div className="booking-refund-row is-total">
                        <span>카드 환불 예정</span>
                        <strong>
                          {won(Math.max(Number(detail.payment.amount) - Number(cancelForm.cancelFee || 0), 0))}
                        </strong>
                      </div>
                      {/* 포인트는 수수료와 상관없이 쓴 만큼 전부 회원에게 돌아간다 (PaymentService.refund → restoreUsedPoints) */}
                      {Number(detail.pointUsed) > 0 && (
                        <div className="booking-refund-row is-point">
                          <span>포인트 복구</span>
                          <strong>+{point(detail.pointUsed)}</strong>
                        </div>
                      )}
                    </div>
                    {Number(detail.pointUsed) > 0 && (
                      <p className="admin-form-help">수수료는 카드 결제 금액에서만 빠지고, 사용한 포인트는 전액 돌려줍니다.</p>
                    )}

                    <div className="admin-form-actions">
                      <button type="button" className="admin-btn" onClick={closeCancelForm} disabled={cancelling}>
                        닫기
                      </button>
                      <button type="submit" className="admin-btn admin-btn-primary" disabled={cancelling}>
                        {cancelling ? '처리 중...' : '취소 · 환불'}
                      </button>
                    </div>
                  </form>
                </div>
              </div>,
              document.body,
            )}
          </aside>
        )}
      </div>
    </section>
  );
}