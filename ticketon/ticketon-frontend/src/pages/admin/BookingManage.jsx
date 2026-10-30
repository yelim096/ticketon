import { createPortal } from 'react-dom';
import { useEffect, useRef, useState } from 'react';
import { getAdminBookings, getAdminBooking, cancelAdminBooking, downloadBookingsCsv } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import AdminPagination from './AdminPagination';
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
const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;

// 좌석 위치: '1층 A열 3번' (값이 없는 칸은 건너뜀)
const seatText = (s) =>
  [s.section, s.rowLabel && `${s.rowLabel}열`, s.seatNumber && `${s.seatNumber}번`].filter(Boolean).join(' ');

const EMPTY_SEARCH = { from: '', to: '', status: '', paymentStatus: '', q: '' };

const EMPTY_CANCEL = { reason: '', cancelFee: '' };
const REASON_MAX = 200;

// 관리자 취소 가능: 예매 확정 + 결제 완료 + 입장(USED)한 티켓 없음 (서버도 같은 조건으로 한 번 더 검사)
const canCancel = (d) =>
  d.status === 'CONFIRMED' &&
  d.payment?.status === 'PAID' &&
  !d.seats.some((s) => s.ticketStatus === 'USED');

/*
 * 주소의 ?memberId=3&member=user01 → 그 회원의 예매만 (회원 상세의 [예매 내역] 버튼)
 * memberId 가 바뀌면(뒤로 가기 등) key 로 화면을 새로 그려서 페이지·상세·검색 조건이 섞이지 않게 한다
 */
export default function BookingManage() {
  const [searchParams] = useSearchParams();
  const raw = searchParams.get('memberId') ?? '';
  const memberId = /^\d+$/.test(raw) ? raw : '';   // 숫자가 아니면 무시 (전체 예매)
  return <BookingManageView key={memberId} memberId={memberId} memberLabel={searchParams.get('member') ?? ''} />;
}

function BookingManageView({ memberId, memberLabel }) {
  const [, setSearchParams] = useSearchParams();

  // 검색 조건: 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔
  const [form, setForm] = useState(EMPTY_SEARCH);
  const [search, setSearch] = useState(EMPTY_SEARCH);
  const [page, setPage] = useState(0);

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
    setSearch({ ...form, q: form.q.trim() });
    setPage(0);
    setDetail(null);
  };

  // 날짜·상태는 고르는 즉시 조회 (검색어는 마지막으로 '조회'한 값 그대로)
  const changeFilter = (name, value) => {
    setForm((prev) => ({ ...prev, [name]: value }));
    setSearch((prev) => ({ ...prev, [name]: value }));
    setPage(0);
    setDetail(null);
  };

  const handleReset = () => {
    setForm(EMPTY_SEARCH);
    setSearch(EMPTY_SEARCH);
    setPage(0);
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
    const message =
      `예매번호 ${detail.bookingNumber}\n` +
      `환불 금액 ${won(paidAmount - cancelFee)} (수수료 ${won(cancelFee)})\n\n` +
      '예매를 취소하고 환불할까요? 되돌릴 수 없습니다.';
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
                        <td>{b.loginId ?? b.nickname}</td>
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
                          {b.paymentStatus ? (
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
              <button type="button" className="admin-btn admin-btn-text" onClick={() => { setDetail(null); closeCancelForm(); }} aria-label="닫기">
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
                  {detail.member.nickname} · {detail.member.loginId}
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
                    {detail.cancelledBy && <span className="cell-sub"> ({detail.cancelledBy})</span>}
                  </dd>
                </>
              )}
            </dl>

            <h3 className="admin-section-title">좌석 · 티켓</h3>
            <ul className="booking-seat-list">
              {detail.seats.map((s) => (
                <li key={s.bookingSeatId}>
                  <span>
                    <strong>{s.seatGrade}석</strong> · {seatText(s)}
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
              <dt>할인 (쿠폰·포인트)</dt>
              <dd>{Number(detail.discountAmount) > 0 ? `-${won(detail.discountAmount)}` : won(0)}</dd>
              <dt className="is-total">결제금액</dt>
              <dd className="is-total">{won(detail.finalAmount)}</dd>
            </dl>

                        {/* 관리자 취소·환불 (금액 요약 아래) */}
            {canCancel(detail) && (
              <button
                type="button"
                className="admin-btn admin-btn-primary admin-btn-lg booking-cancel-open"
                onClick={() => setCancelOpen(true)}
              >
                예매 취소 · 환불
              </button>
            )}

            {/* 취소 · 환불 입력 (모달) — 패널이 좁아서 입력칸과 설명이 붙어 보이지 않도록 모달로 띄운다 */}
            {canCancel(detail) && cancelOpen && (
              <div className="admin-modal-backdrop" onClick={() => !cancelling && closeCancelForm()}>
                <div className="admin-modal booking-cancel-modal" onClick={(e) => e.stopPropagation()}>
                  <h2>예매 취소 · 환불</h2>

                  {/* 어떤 예매를 취소하는지 한 번 더 보여 줌 */}
                  <dl className="admin-dl booking-cancel-summary">
                    <dt>예매번호</dt>
                    <dd>{detail.bookingNumber}</dd>
                    <dt>결제금액</dt>
                    <dd>{won(detail.payment.amount)}</dd>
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

                    <label>
                      취소 수수료 (원)
                      <input
                        type="number"
                        min={0}
                        max={Math.max(Number(detail.payment.amount) - 1, 0)}
                        step={1}
                        value={cancelForm.cancelFee}
                        onChange={(e) => setCancelForm({ ...cancelForm, cancelFee: e.target.value })}
                        placeholder="0"
                      />
                    </label>
                    <p className="admin-form-help">
                      비우면 0원 (전액 환불) · 환불 예정{' '}
                      <strong className="booking-cancel-refund">
                        {won(Math.max(Number(detail.payment.amount) - Number(cancelForm.cancelFee || 0), 0))}
                      </strong>
                    </p>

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
              </div>
            )}
          </aside>
        )}
      </div>
    </section>
  );
}