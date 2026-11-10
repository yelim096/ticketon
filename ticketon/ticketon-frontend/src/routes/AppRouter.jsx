import { useEffect, useState } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { restoreLogin } from '../api/api';

// Main Layout
import MainLayout from '../components/layout/MainLayout';
import SupportLayout from '../pages/support/SupportLayout';
import WishlistPage from '../pages/member/WishlistPage';
import EventsPage from '../pages/event/EventsPage';

// 관리자 전용 레이아웃
import AdminLayout from '../components/layout/AdminLayout';
import CouponManage from '../pages/admin/CouponManage';
import EventManage from '../pages/admin/EventManage';

// 사이트 정보 (회사 소개·약관 등)
import CompanyPage from '../pages/info/CompanyPage';
import TermsPage from '../pages/info/TermsPage';
import PrivacyPage from '../pages/info/PrivacyPage';
import YouthPolicyPage from '../pages/info/YouthPolicyPage';
import TicketSalesPage from '../pages/info/TicketSalesPage';

// 접근 제한 (로그인 회원 / 관리자)
import PrivateRoute from './PrivateRoute';
import AdminRoute from './AdminRoute';

// 2번: 최현이 (공연/공연장/회차)
import MainPage from '../pages/performance/MainPage';
import PerformanceList from '../pages/performance/PerformanceList';
import PerformanceDetail from '../pages/performance/PerformanceDetail';

// 1번: 곽예림 (인증/마이페이지)
import Login from '../pages/auth/Login';
import Signup from '../pages/auth/Signup';
import MyPage from '../pages/member/MyPage';
import MemberEdit from '../pages/member/MemberEdit';
import NotFound from '../components/common/NotFound';
import ErrorPage from '../components/common/ErrorPage';
import ErrorBoundary from '../components/common/ErrorBoundary';
import BootScreen from '../components/common/BootScreen';
import { installFormValidation } from '../components/common/formValidation';

// 3번: 박지민 (좌석/예매)
import SeatSelect from '../pages/seat/SeatSelect';
import BookingConfirm from '../pages/seat/BookingConfirm';

// 4번: 연승혁 (결제/티켓)
import PaymentPage from '../pages/payment/PaymentPage';
import PaymentResult from '../pages/payment/PaymentResult';
import TicketList from '../pages/ticket/TicketList';
import TicketDetail from '../pages/ticket/TicketDetail';

// 5번: 정연서 (관리자·고객센터)
import AdminDashboard from '../pages/admin/AdminDashboard';
import SalesStats from '../pages/admin/SalesStats';
import PerformanceManage from '../pages/admin/PerformanceManage';
import ScheduleManage from '../pages/admin/ScheduleManage';
import BookingManage from '../pages/admin/BookingManage';
import NoticeManage from '../pages/admin/NoticeManage';
import FaqManage from '../pages/admin/FaqManage';
import InquiryManage from '../pages/admin/InquiryManage';

import NoticePage from '../pages/support/NoticePage';
import NoticeDetail from '../pages/support/NoticeDetail';
import InquiryPage from '../pages/support/InquiryPage';
import FaqPage from '../pages/support/FaqPage'
import ScheduleSeats from '../pages/admin/ScheduleSeats';
import SuspiciousBookings from '../pages/admin/SuspiciousBookings';
import TicketCheck from '../pages/admin/TicketCheck';  

export default function AppRouter() {
  // 쿠키로 로그인 상태를 복원한 뒤에 화면을 그린다. (새로고침해도 로그인 유지)
  const [ready, setReady] = useState(false);
  const [serverError, setServerError] = useState(null); // "network" | "500" — 서버에 연결할 수 없을 때
  const [attempt, setAttempt] = useState(0); // '다시 시도' 횟수 → 바뀌면 로그인 확인을 다시 한다

  useEffect(() => {
    // 브라우저 기본 입력 검사 말풍선 대신 칸 아래 공통 안내 (모든 폼)
    installFormValidation();
  }, []);

  useEffect(() => {
    // 로그인 전이면 비로그인 상태로 시작 (restoreLogin 안에서 처리)
    restoreLogin()
      .then((problem) => setServerError(problem))
      .finally(() => setReady(true));
  }, [attempt]);

  // 다시 시도: 페이지 새로고침 없이 로그인 확인만 다시 한다
  const retryRestore = () => {
    setServerError(null);
    setReady(false);
    setAttempt((n) => n + 1);
  };

  // 로그인 확인 중: 빈 화면 대신 확인 중 표시 (빠르면 보이지 않게 잠깐 뒤에 나타난다)
  if (!ready) return <BootScreen />;

  // 백엔드가 꺼져 있거나 오류면 빈 화면·깨진 화면 대신 에러 화면 (다시 시도 = 로그인 확인만 다시)
  if (serverError) {
    return (
      <Router>
        <ErrorPage status={serverError} standalone actions={[{ label: '다시 시도', onClick: retryRestore }]} />
      </Router>
    );
  }

  return (
    <Router>
      {/* 레이아웃(헤더 등)에서 난 예외도 하얀 화면 대신 에러 화면으로 (본문은 레이아웃 안 ErrorBoundary 가 먼저 잡는다) */}
      <ErrorBoundary>
        <Routes>
          {/* 공통 레이아웃(헤더·푸터)이 적용되는 영역 */}
          <Route element={<MainLayout />}>
            <Route path="/" element={<MainPage />} />
            <Route path="/performances" element={<PerformanceList />} />
            <Route path="/performances/:id" element={<PerformanceDetail />} />
            <Route path="/events" element={<EventsPage />} />
            <Route path="/events/:eventId" element={<EventsPage />} />

            {/* 사이트 정보 */}
            <Route path="/company" element={<CompanyPage />} />
            <Route path="/terms" element={<TermsPage />} />
            <Route path="/privacy" element={<PrivacyPage />} />
            <Route path="/youth-policy" element={<YouthPolicyPage />} />
            <Route path="/ticket-sales" element={<TicketSalesPage />} />
            {/* 고객센터 공통 레이아웃 */}
            <Route path="support" element={<SupportLayout />}>
              <Route index element={<Navigate to="notices" replace />} />

              <Route path="notices" element={<NoticePage />} />
              <Route path="notices/:id" element={<NoticeDetail />} />
              <Route path="faq" element={<FaqPage />} />

              <Route
                path="inquiries"
                element={
                  <PrivateRoute>
                    <InquiryPage />
                  </PrivateRoute>
                }
              />
            </Route>

          {/* 인증 및 마이페이지 (1번 곽예림) */}
          {/* 회원·관리자 로그인 화면 분리 (같은 디자인, key 로 화면을 오갈 때 입력값을 새로 시작) */}
          <Route path="/login" element={<Login key="member" />} />
          <Route path="/admin/login" element={<Login key="admin" admin />} />
          <Route path="/signup" element={<Signup />} />
          <Route path="/mypage" element={<PrivateRoute><MyPage /></PrivateRoute>} />
          <Route path="/mypage/bookings/:bookingId" element={<PrivateRoute><MyPage booking /></PrivateRoute>} />
          <Route path="/mypage/edit" element={<PrivateRoute allowAdmin><MemberEdit /></PrivateRoute>} />
          <Route path="/mypage/wishlist" element={<PrivateRoute><WishlistPage /></PrivateRoute>} />

                    {/* 예매 및 결제 (3번 박지민, 4번 연승혁) */}
          <Route path="/schedules/:scheduleId/seats" element={<PrivateRoute><SeatSelect /></PrivateRoute>} />
          <Route path="/booking/confirm" element={<PrivateRoute><BookingConfirm /></PrivateRoute>} />
          <Route path="/payments/:bookingId" element={<PrivateRoute><PaymentPage /></PrivateRoute>} />
          <Route path="/payment/result" element={<PrivateRoute><PaymentResult /></PrivateRoute>} />

          {/* 티켓 (4번 연승혁) */}
          <Route path="/tickets" element={<PrivateRoute><TicketList /></PrivateRoute>} />
          <Route path="/tickets/:id" element={<PrivateRoute><TicketDetail /></PrivateRoute>} />

          {/* 고객센터 (5번 정연서) */}
          <Route path="/support/notices" element={<NoticePage />} />
          <Route path="/support/notices/:id" element={<NoticeDetail />} />
          <Route path="/support/faq" element={<FaqPage />} />
          <Route path="/support/inquiries" element={<PrivateRoute><InquiryPage /></PrivateRoute>} />

          {/* 에러 화면: /error?status=500&requestId=… (서버 오류로 화면을 그릴 수 없을 때 이동) */}
          <Route path="/error" element={<ErrorPage fromQuery />} />

          {/* 위에 없는 주소 → 404 안내 (헤더·푸터는 그대로) */}
          <Route path="*" element={<NotFound />} />
        </Route>

      
          {/* 관리자 사이트: 관리자 전용 사이드바 레이아웃 (AdminRoute 한 번으로 아래 전부 보호) */}
          <Route path="/admin" element={<AdminRoute><AdminLayout /></AdminRoute>}>
            {/* 관리자 회원 관리 (1번 곽예림) */}
            <Route path="members" element={<MyPage admin />} />
            <Route path="members/:memberId" element={<MemberEdit admin />} />

            {/* 관리자 (5번 정연서) */}
            <Route index element={<AdminDashboard />} />
            <Route path="sales" element={<SalesStats />} />
            <Route path="performances" element={<PerformanceManage />} />
            <Route path="performances/:performanceId/schedules" element={<ScheduleManage />} />
            <Route path="schedules/:scheduleId/seats" element={<ScheduleSeats />} />
            <Route path="bookings" element={<BookingManage />} />
            <Route path="tickets/check" element={<TicketCheck />} />
            <Route path="monitoring/suspicious" element={<SuspiciousBookings />} />
            <Route path="coupons" element={<CouponManage />} />
            <Route path="notices" element={<NoticeManage />} />
            <Route path="faqs" element={<FaqManage />} />
            <Route path="inquiries" element={<InquiryManage />} />
            <Route path="events" element={<EventManage />} />

            {/* /admin/ 아래 없는 주소 → 관리자 화면 안에서 404 안내 */}
            <Route path="*" element={<NotFound admin />} />
          </Route>
        </Routes>
      </ErrorBoundary>
    </Router>
  );
}