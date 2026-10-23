import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getDashboard } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import { TrendChart, GenreChart } from './DashboardCharts';
import './Admin.css';

const INQUIRY_STATUS_LABEL = {
  WAITING: '답변 대기',
  ANSWERED: '답변 완료',
};

const BOOKING_STATUS_LABEL = {
  PENDING: '결제 대기',
  CONFIRMED: '예매 확정',
  CANCELLED: '취소',
  EXPIRED: '기한 만료',
};

// 증감률 표시: null이면 '-', 양수면 '+3.2%', 음수면 '-1.5%'
const formatRate = (rate) => {
  if (rate === null || rate === undefined) return '-';
  const sign = rate > 0 ? '+' : '';
  return `${sign}${rate.toFixed(1)}%`;
};

// 금액 표시: 150000 → '150,000원' (BigDecimal은 숫자로 옴)
const formatWon = (amount) => `${Number(amount ?? 0).toLocaleString()}원`;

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

  if (loading) {
    return (
      <section className="admin-page">
        <p className="admin-message">불러오는 중...</p>
      </section>
    );
  }
  if (error) {
    return (
      <section className="admin-page">
        <p className="admin-message admin-error">대시보드를 불러오지 못했습니다. {error}</p>
      </section>
    );
  }

  // 요약 카드 4개 (디자인 순서)
  const cards = [
    {
      label: '오늘 예매',
      value: `${dashboard.todayBookingCount.toLocaleString()}건`,
      sub: `전일 대비 ${formatRate(dashboard.bookingChangeRate)}`,
    },
    {
      label: '오늘 결제 금액',
      value: formatWon(dashboard.todayPaymentAmount),
      sub: `전일 대비 ${formatRate(dashboard.paymentChangeRate)}`,
    },
    {
      label: '오늘 취소',
      value: `${dashboard.cancelRequestCount.toLocaleString()}건`,
      sub: `환불 대기 ${dashboard.cancelPendingCount.toLocaleString()}건`,
    },
    {
      label: '신규 가입',
      value: `${dashboard.todaySignupCount.toLocaleString()}명`,
      sub: `누적 ${dashboard.totalMemberCount.toLocaleString()}명`,
    },
  ];

  const recentBookings = dashboard.recentBookings ?? [];

  return (
    <section className="admin-page">
      {/* 경로 + 제목 + 기간 */}
      <p className="admin-breadcrumb">관리자 › 대시보드</p>
      <div className="admin-page-header">
        <h1>대시보드</h1>
        <label className="dashboard-period">
          기간
          {/* 기간별 조회는 차트 연결할 때 함께 */}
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

           {/* 차트 영역 */}
      <div className="dashboard-charts">
        <div className="dashboard-panel">
          <TrendChart stats={dashboard.dailyStats ?? []} />
        </div>
        <div className="dashboard-panel">
          <GenreChart stats={dashboard.genreStats ?? []} />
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
            <Link className="admin-link" to="/admin/inquiries?status=WAITING">
              문의 관리 ›
            </Link>
          </div>

          <div className="admin-table-wrap">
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
                    <td colSpan={4} className="admin-empty">문의가 없습니다.</td>
                  </tr>
                ) : (
                  dashboard.recentInquiries.map((inquiry) => (
                    <tr key={inquiry.id}>
                      <td>
                        {/* 최근 문의에는 답변 완료도 섞여 있으니 전체 탭으로 이동 (기존 그대로) */}
                        <Link className="admin-link-btn" to="/admin/inquiries">
                          {inquiry.title}
                        </Link>
                      </td>
                      <td>{inquiry.loginId ?? inquiry.nickname}</td>
                      <td className="nowrap">{formatDateTime(inquiry.createdAt)}</td>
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
        </div>

        {/* 최근 예매 */}
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <h2>최근 예매</h2>
            {/* 예매 관리 화면이 생기면 Link로 바꾼다 */}
            <span className="admin-link">예매 관리 ›</span>
          </div>

          <div className="admin-table-wrap">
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
                {recentBookings.length === 0 ? (
                  <tr>
                    <td colSpan={4} className="admin-empty">예매 내역이 없습니다.</td>
                  </tr>
                ) : (
                  recentBookings.map((booking) => (
                    <tr key={booking.bookingId}>
                      <td className="nowrap">{booking.bookingNumber}</td>
                      <td>{booking.loginId ?? booking.nickname}</td>
                      <td className="nowrap">{formatWon(booking.finalAmount)}</td>
                      <td>
                        <span className={`status-badge status-${booking.status.toLowerCase()}`}>
                          {BOOKING_STATUS_LABEL[booking.status] ?? booking.status}
                        </span>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </section>
  );
}