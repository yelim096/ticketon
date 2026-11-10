import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { getDashboard } from '../../services/adminService';
import { api, errorText, formatDateTime } from '../../api/api';
import { TrendChart, GenreChart } from './DashboardCharts';
import DashboardOperations from './DashboardOperations';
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

const formatRate = (rate) => {
  if (rate === null || rate === undefined) return '-';

  const sign = rate > 0 ? '+' : '';
  return `${sign}${rate.toFixed(1)}%`;
};

const formatWon = (amount) =>
  `${Number(amount ?? 0).toLocaleString()}원`;

// 오늘 날짜 'YYYY-MM-DD' (내 컴퓨터 시간 기준 — toISOString 은 UTC 라 오전 9시 전에 어제가 나와서 직접 만든다)
const todayText = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

export default function AdminDashboard() {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [kopisSyncing, setKopisSyncing] = useState(false);
  const [kopisResult, setKopisResult] = useState(null);
  const [kopisJobId, setKopisJobId] = useState(null);

  const navigate = useNavigate();

  const pollingRef = useRef(false);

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

  useEffect(() => {
    if (!kopisJobId) return;

    let cancelled = false;
    let timeoutId;

    const pollStatus = async () => {
      if (cancelled || pollingRef.current) return;

      pollingRef.current = true;

      try {
        const response = await api.get(
          `/kopis/sync/status/${encodeURIComponent(kopisJobId)}`
        );

        if (cancelled) return;

        const job = response.data;

        if (job.status === 'SUCCEEDED') {
          setKopisResult({
            type: 'success',
            message:
              `${job.message} 공연완료 변경: ${job.completedUpdated ?? 0}건, ` +
              `공연 상세 처리 성공: ${job.processedCount ?? 0}건`,
          });

          setKopisSyncing(false);
          setKopisJobId(null);
          return;
        }

        if (job.status === 'FAILED') {
          setKopisResult({
            type: 'error',
            message: job.message ?? '동기화 작업에 실패했습니다.',
          });

          setKopisSyncing(false);
          setKopisJobId(null);
          return;
        }

        setKopisResult({
          type: 'success',
          message:
            job.message ??
            (job.status === 'QUEUED'
              ? '동기화 작업을 준비하고 있습니다.'
              : 'KOPIS 동기화 진행 중...'),
        });
      } catch (e) {
        if (!cancelled) {
          setKopisResult({
            type: 'error',
            message: `작업 상태를 조회하지 못했습니다. ${errorText(e)}`,
          });

          setKopisSyncing(false);
          setKopisJobId(null);
        }

        return;
      } finally {
        pollingRef.current = false;
      }

      if (!cancelled) {
        timeoutId = window.setTimeout(pollStatus, 2500);
      }
    };

    pollStatus();

    return () => {
      cancelled = true;
      window.clearTimeout(timeoutId);
    };
  }, [kopisJobId]);

  const handleKopisSync = async () => {
    const confirmed = window.confirm(
      'KOPIS 공연예정(01)과 공연중(02) 데이터를 통합 동기화할까요?\n\n' +
      '종료일이 지난 공연은 공연완료 상태로 갱신됩니다.'
    );

    if (!confirmed) return;

    try {
      setKopisSyncing(true);
      setKopisResult(null);

      const response = await api.post('/kopis/sync');
      const job = response.data;

      if (!job?.jobId) {
        throw new Error(job?.message ?? '동기화 작업 ID를 받지 못했습니다.');
      }

      setKopisJobId(job.jobId);
      setKopisResult({
        type: 'success',
        message: '동기화 작업을 시작했습니다. 완료될 때까지 상태를 확인합니다.',
      });
    } catch (e) {
      const job = e.response?.data;

      setKopisResult({
        type: 'error',
        message: job?.message ?? errorText(e),
      });

      setKopisSyncing(false);
    }
  };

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
        <p className="admin-message admin-error">
          대시보드를 불러오지 못했습니다. {error}
        </p>
      </section>
    );
  }

  const today = todayText();

  // 요약 카드: 누르면 그 숫자의 상세 목록으로 이동
  //   subTo 가 있으면 아래 작은 글자(환불 대기 등)도 따로 누를 수 있다
  const cards = [
    {
      label: '오늘 매출 (환불 제외)',
      value: formatWon(dashboard.todayPaymentAmount),
      sub: `전일 대비 ${formatRate(dashboard.paymentChangeRate)}`,
      to: '/admin/sales',
      hint: '매출 통계 보기',
    },
    {
      label: '오늘 예매 확정',
      value: `${dashboard.todayBookingCount.toLocaleString()}건`,
      sub: `전일 대비 ${formatRate(dashboard.bookingChangeRate)}`,
      // 대시보드와 같은 기준: 오늘 만든 예매 중 확정
      to: `/admin/bookings?status=CONFIRMED&from=${today}&to=${today}`,
      hint: '오늘 확정된 예매 목록 보기',
    },
    {
      label: '오늘 취소',
      value: `${dashboard.cancelRequestCount.toLocaleString()}건`,
      // 예매 관리 날짜 검색은 "예매일" 기준이라 날짜를 붙이면 어제 예매 → 오늘 취소 건이 빠짐 → 취소 목록 전체(최신순)
      to: '/admin/bookings?status=CANCELLED',
      hint: '취소된 예매 목록 보기',
      sub: `환불 대기 ${dashboard.cancelPendingCount.toLocaleString()}건`,
      // 환불 대기 = 예매 취소 + 결제는 아직 완료 상태 (대시보드와 같은 기준)
      subTo: '/admin/bookings?status=CANCELLED&paymentStatus=PAID',
      subHint: '환불 대기 예매 목록 보기',
    },
    {
      label: '신규 가입',
      value: `${dashboard.todaySignupCount.toLocaleString()}명`,
      sub: `누적 ${dashboard.totalMemberCount.toLocaleString()}명`,
      to: '/admin/members',
      hint: '회원 관리 보기',
    },
  ];

  const recentBookings = dashboard.recentBookings ?? [];
  const recentInquiries = dashboard.recentInquiries ?? [];

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 대시보드</p>

      <div className="admin-page-header">
        <h1>대시보드</h1>

        <div className="admin-page-actions">
          <button
            type="button"
            className="admin-btn admin-btn-primary admin-btn-lg"
            onClick={handleKopisSync}
            disabled={kopisSyncing}
          >
            {kopisSyncing
              ? '동기화 중...'
              : 'KOPIS 통합 동기화'}
          </button>

          <Link className="admin-link" to="/admin/sales">
            기간별 매출 통계 ›
          </Link>
        </div>
      </div>

      {kopisResult && (
        <p
          className={`admin-message ${kopisResult.type === 'error' ? 'admin-error' : ''
            }`}
          role="status"
          aria-live="polite"
          style={{
            color:
              kopisResult.type === 'success'
                ? '#26734d'
                : undefined,
          }}
        >
          {kopisResult.message}
        </p>
      )}

      <ul className="dashboard-cards">
        {cards.map((card) => (
          <li key={card.label} className="dashboard-card is-link">
            {/* 카드 전체가 눌리는 링크 (CSS ::after 로 카드 전체를 덮음) */}
            <Link
              className="dashboard-card-link"
              to={card.to}
              aria-label={`${card.label} ${card.value}, ${card.sub} — ${card.hint}`}
            >
              <span className="dashboard-card-label">{card.label}</span>
            </Link>
            <strong className="dashboard-card-value">{card.value}</strong>
            {card.subTo ? (
              // 카드 안의 작은 링크 (카드 링크보다 위에 떠서 따로 눌림)
              <Link className="dashboard-card-sub dashboard-card-sublink" to={card.subTo} aria-label={`${card.sub} — ${card.subHint}`}>
                {card.sub} ›
              </Link>
            ) : (
              <span className="dashboard-card-sub">{card.sub}</span>
            )}
            <span className="dashboard-card-arrow" aria-hidden="true">›</span>
          </li>
        ))}
      </ul>

      {/* 오늘 운영: 처리할 일 + 오늘·내일 회차 판매율·입장률 + 확인이 필요한 회차 */}
      <DashboardOperations dashboard={dashboard} />

      <div className="dashboard-charts">
        <div className="dashboard-panel">
          <TrendChart stats={dashboard.dailyStats ?? []} />
        </div>
        <div className="dashboard-panel">
          <GenreChart stats={dashboard.genreStats ?? []} />
        </div>
      </div>

      <div className="dashboard-tables">
        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <h2>
              1:1 문의{' '}
              <small>
                (답변 대기 {dashboard.waitingInquiryCount}건)
              </small>
            </h2>
            <Link
              className="admin-link"
              to="/admin/inquiries?status=WAITING"
            >
              문의 관리 ›
            </Link>
          </div>

          <div className="admin-table-wrap">
            <table className="admin-table">
              <caption className="sr-only">최근 1:1 문의 목록 (제목을 누르면 답변 화면으로 이동)</caption>
              <thead>
                <tr>
                  <th>제목</th>
                  <th>회원</th>
                  <th>문의일시</th>
                  <th>상태</th>
                </tr>
              </thead>
              <tbody>
                {recentInquiries.length === 0 ? (
                  <tr>
                    <td colSpan={4} className="admin-empty">
                      문의가 없습니다.
                    </td>
                  </tr>
                ) : (
                  recentInquiries.map((inquiry) => {
                    const statusText = INQUIRY_STATUS_LABEL[inquiry.status] ?? inquiry.status;
                    const writer = inquiry.loginId ?? inquiry.name;
                    const to = `/admin/inquiries?inquiryId=${inquiry.id}`;
                    return (
                      // 행 어디를 눌러도 이동 (마우스). 키보드·스크린리더는 아래 제목 링크로 이동
                      <tr key={inquiry.id} className="is-clickable" onClick={() => navigate(to)}>
                        <td>
                          <Link
                            className="admin-link-btn"
                            to={to}
                            aria-label={`${inquiry.title}, ${writer} 회원, ${statusText} — 문의 열기`}
                            onClick={(e) => e.stopPropagation()}
                          >
                            {inquiry.title}
                          </Link>
                        </td>
                        <td>{writer}</td>
                        <td className="nowrap">{formatDateTime(inquiry.createdAt)}</td>
                        <td>
                          <span className={`status-badge status-${inquiry.status.toLowerCase()}`}>
                            {statusText}
                          </span>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="dashboard-panel">
          <div className="dashboard-panel-header">
            <h2>최근 예매</h2>
            <Link className="admin-link" to="/admin/bookings">
              예매 관리 ›
            </Link>
          </div>

          <div className="admin-table-wrap">
            <table className="admin-table">
              <caption className="sr-only">최근 예매 목록 (예매번호를 누르면 예매 상세로 이동)</caption>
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
                    <td colSpan={4} className="admin-empty">
                      예매 내역이 없습니다.
                    </td>
                  </tr>
                ) : (
                  recentBookings.map((booking) => {
                    const statusText = BOOKING_STATUS_LABEL[booking.status] ?? booking.status;
                    const member = booking.loginId ?? booking.name;
                    // 예매 관리는 ?bookingId= 가 있으면 들어오자마자 그 예매 상세를 연다
                    const to = `/admin/bookings?bookingId=${booking.bookingId}`;
                    return (
                      // 행 어디를 눌러도 이동 (마우스). 키보드·스크린리더는 예매번호 링크로 이동
                      <tr key={booking.bookingId} className="is-clickable" onClick={() => navigate(to)}>
                        <td className="nowrap">
                          <Link
                            className="admin-link-btn"
                            to={to}
                            aria-label={`예매번호 ${booking.bookingNumber}, ${member} 회원, ${formatWon(
                              booking.finalAmount,
                            )}, ${statusText} — 예매 상세 열기`}
                            onClick={(e) => e.stopPropagation()}
                          >
                            {booking.bookingNumber}
                          </Link>
                        </td>
                        <td>{member}</td>
                        <td className="nowrap">{formatWon(booking.finalAmount)}</td>
                        <td>
                          <span className={`status-badge status-${booking.status.toLowerCase()}`}>
                            {statusText}
                          </span>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </section>
  );
}
