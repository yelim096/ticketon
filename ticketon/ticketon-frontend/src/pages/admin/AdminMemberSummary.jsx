import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { errorText, formatDateTime } from '../../api/api';
import { getAdminMemberSummary } from '../../services/adminService';
import './Admin.css';

/*
 * 회원 상세 요약 카드 (회원 상세 화면 오른쪽 맨 위).
 * 예매 확정·취소·전체, 누적 결제액(순, 환불 뺀 금액), 마지막 예매, 문의(답변 대기) 를 숫자로 보여준다.
 * 회원 상세 화면(MemberEdit, 곽예림 님)은 이 카드를 붙이기만 하고, 데이터는 여기서 따로 불러온다.
 *
 * props
 *  - memberId : 회원 번호
 *  - loginId  : 아이디 (예매 내역 바로가기 주소에 이름 표시용)
 */
const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;
const count = (v) => `${Number(v ?? 0).toLocaleString()}건`;

export default function AdminMemberSummary({ memberId, loginId }) {
  const [summary, setSummary] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let ignore = false;   // 다른 회원으로 빠르게 이동했을 때 늦게 온 응답 무시
    setSummary(null);
    setError('');
    getAdminMemberSummary(memberId)
      .then((data) => !ignore && setSummary(data))
      .catch((e) => !ignore && setError(errorText(e)));
    return () => {
      ignore = true;
    };
  }, [memberId]);

  const bookingsLink = `/admin/bookings?memberId=${memberId}${loginId ? `&member=${encodeURIComponent(loginId)}` : ''}`;

  return (
    <div className="admin-card member-summary">
      <div className="admin-card-header">
        <h2 className="admin-card-title">활동 요약</h2>
        <Link className="admin-btn admin-btn-text" to={bookingsLink}>예매 내역 ›</Link>
      </div>

      <div className="admin-card-body">
        {error && <p className="admin-message admin-error">{error}</p>}
        {!error && !summary && <p className="admin-message">불러오는 중...</p>}

        {summary && (
          <>
            <dl className="member-summary-grid">
              <div>
                <dt>예매 확정</dt>
                <dd>{count(summary.confirmedBookings)}</dd>
              </div>
              <div>
                <dt>취소</dt>
                <dd>{count(summary.cancelledBookings)}</dd>
              </div>
              <div>
                <dt>누적 결제 (환불 제외)</dt>
                <dd>{won(summary.netPaidAmount)}</dd>
              </div>
              <div>
                <dt>1:1 문의</dt>
                <dd>
                  {count(summary.inquiryCount)}
                  {summary.waitingInquiryCount > 0 && (
                    <small className="admin-error"> · 대기 {summary.waitingInquiryCount}</small>
                  )}
                </dd>
              </div>
            </dl>
            <p className="admin-card-hint">
              전체 예매 {count(summary.totalBookings)} (결제 대기·기한 만료 포함) · 마지막 예매{' '}
              {summary.lastBookingAt ? formatDateTime(summary.lastBookingAt) : '없음'}
            </p>
          </>
        )}
      </div>
    </div>
  );
}