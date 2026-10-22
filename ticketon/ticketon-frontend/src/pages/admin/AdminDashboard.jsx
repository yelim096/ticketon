export default function AdminDashboard() { return <section><h1>관리자 대시보드</h1></section>; }


import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getDashboard } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';

const INQUIRY_STATUS_LABEL = {
  WAITING: '답변 대기',
  ANSWERED: '답변 완료',
};

// 증감률 표시: null이면 '-', 양수면 '+3.2%', 음수면 '-1.5%'
const formatRate = (rate) => {
  if (rate === null || rate === undefined) return '-';
  const sign = rate > 0 ? '+' : '';
  return `${sign}${rate.toFixed(1)}%`;
};

export default function AdminDashboard() {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        setDashboard(await getDashboard());
      } catch (e) {
        setError(errorText(e));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, []);

  if (loading) return <p>불러오는 중...</p>;
  if (error) return <p>대시보드를 불러오지 못했습니다. {error}</p>;

  // 요약 카드 4개 (디자인 순서)
  const cards = [
    {
      label: '오늘 예매',
      value: `${dashboard.todayBookingCount.toLocaleString()}건`,
      sub: `전일 대비 ${formatRate(dashboard.bookingChangeRate)}`,
    },
    {
      label: '오늘 결제 금액',
      value: `${dashboard.todayPaymentAmount.toLocaleString()}원`,
      sub: `전일 대비 ${formatRate(dashboard.paymentChangeRate)}`,
    },
    {
      label: '취소·환불 요청',
      value: `${dashboard.cancelRequestCount.toLocaleString()}건`,
      sub: `처리 대기 ${dashboard.cancelPendingCount.toLocaleString()}건`,
    },
    {
      label: '신규 가입',
      value: `${dashboard.todaySignupCount.toLocaleString()}명`,
      sub: `누적 ${dashboard.totalMemberCount.toLocaleString()}명`,
    },
  ];

  return (
    <section className="admin-page">
      {/* 경로 + 제목 + 기간 */}
      <p className="admin-breadcrumb">관리자 › 대시보드</p>
      <div className="admin-page-header">
        <h1>대시보드</h1>
        <label>
          기간{' '}
          {/* 예매 데이터가 생기면 기간별 조회 연결 */}
          <select value="today" disabled>
            <option value="today">오늘</option>
          </select>
        </label>
      </div>

      {/* 요약 카드 */}
      <ul className="dashboard-cards">
        {cards.map((card) => (
          <li key={card.label} className="dashboard-card">
            <span className="dashboard-card-label">{card.label}</span>
            <strong className="dashboard-card-value">{card.value}</strong>
            <span className="dashboard-card-sub">{card.sub}</span>
          </li>
        ))}
      </ul>

      {/* 차트 영역 (예매 데이터가 생기면 연결) */}
      <div className="dashboard-charts">
        <div className="dashboard-panel">
          <h2>예매·매출 추이 (최근 7일)</h2>
          <p className="dashboard-empty">예매 데이터가 연결되면 표시됩니다.</p>
        </div>
        <div className="dashboard-panel">
          <h2>장르별 예매 비중</h2>
          <p className="dashboard-empty">예매 데이터가 연결되면 표시됩니다.</p>
        </div>
      </div>

      {/* 하단 표 2개 */}
      <div className="dashboard-tables">
        {/* 1:1 문의 */}
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <h2>
              1:1 문의 <small>(답변 대기 {dashboard.waitingInquiryCount}건)</small>
            </h2>
            <Link to="/admin/inquiries">문의 관리 ›</Link>
          </div>

          <table className="admin-table">
            <thead>
              <tr>
                <th>제목</th>
                <th>회원</th>
                <th>문의일시</th>
                <th>상태</th>
              </tr>
            </thead>
            <tbody>
              {dashboard.recentInquiries.length === 0 ? (
                <tr>
                  <td colSpan={4}>문의가 없습니다.</td>
                </tr>
              ) : (
                dashboard.recentInquiries.map((inquiry) => (
                  <tr key={inquiry.id}>
                    <td>
                      <Link to="/admin/inquiries">{inquiry.title}</Link>
                    </td>
                    {/* 내일 통합 후 loginId가 응답에 추가되면 자동으로 아이디 표시 */}
                    <td>{inquiry.loginId ?? inquiry.nickname}</td>
                    <td>{formatDateTime(inquiry.createdAt)}</td>
                    <td>
                      <span className={`status-badge status-${inquiry.status.toLowerCase()}`}>
                        {INQUIRY_STATUS_LABEL[inquiry.status]}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* 최근 예매 (예매 데이터가 생기면 연결) */}
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <h2>최근 예매</h2>
            <span>예매 관리 ›</span>
          </div>

          <table className="admin-table">
            <thead>
              <tr>
                <th>예매번호</th>
                <th>회원</th>
                <th>결제금액</th>
                <th>상태</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td colSpan={4}>예매 데이터가 연결되면 표시됩니다.</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>
  );
}

export default function AdminDashboard() { return <section><h1>관리자 대시보드</h1></section>; }
