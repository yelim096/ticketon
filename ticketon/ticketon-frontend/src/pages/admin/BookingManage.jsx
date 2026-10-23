import { useEffect, useRef, useState } from 'react';
import { getAdminBookings, getAdminBooking } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import AdminPagination from './AdminPagination';
import './Admin.css';


/* 실제 통합 후 수정해야함!!! */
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

export default function BookingManage() {
  // 검색 조건: 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔
  const [form, setForm] = useState(EMPTY_SEARCH);
  const [search, setSearch] = useState(EMPTY_SEARCH);
  const [page, setPage] = useState(0);

  const [result, setResult] = useState({ content: [], page: { totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [detail, setDetail] = useState(null);   // 선택한 예매 상세
  const [detailLoading, setDetailLoading] = useState(false);

  // 페이지·조건을 빠르게 바꿀 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록
  const requestIdRef = useRef(0);

  useEffect(() => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;

    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const data = await getAdminBookings({ ...search, page, size: PAGE_SIZE });
        if (isLatest()) setResult(data);
      } catch (e) {
        if (isLatest()) setError(errorText(e));
      } finally {
        if (isLatest()) setLoading(false);
      }
    };
    load();
  }, [search, page]);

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

  const openDetail = async (bookingId) => {
    try {
      setDetailLoading(true);
      setDetail(await getAdminBooking(bookingId));
    } catch (e) {
      alert(errorText(e));
    } finally {
      setDetailLoading(false);
    }
  };

  const { content: bookings, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 판매 › 예매 관리</p>
      <div className="admin-page-header">
        <h1>예매·결제 관리</h1>
      </div>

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
              <button type="button" className="admin-btn admin-btn-text" onClick={() => setDetail(null)} aria-label="닫기">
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
                {detail.member.nickname} · {detail.member.loginId}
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
          </aside>
        )}
      </div>
    </section>
  );
}