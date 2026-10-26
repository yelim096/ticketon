import React, { useEffect, useState } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { restoreLogin } from '../api/api';

// Main Layout
import MainLayout from '../components/layout/MainLayout';

// 관리자 전용 레이아웃
import AdminLayout from '../components/layout/AdminLayout';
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
import AdminLayout from '../components/layout/AdminLayout';  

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
import PerformanceManage from '../pages/admin/PerformanceManage';
import FaqManage from '../pages/admin/FaqManage';
import InquiryManage from '../pages/admin/InquiryManage';
import FaqPage from '../pages/support/FaqPage';
import InquiryPage from '../pages/support/InquiryPage';
import BookingManage from '../pages/admin/BookingManage';

import SalesStats from '../pages/admin/SalesStats';
import ScheduleManage from '../pages/admin/ScheduleManage';
import NoticeManage from '../pages/admin/NoticeManage';
import NoticePage from '../pages/support/NoticePage';
import NoticeDetail from '../pages/support/NoticeDetail';


export default function AppRouter() {
  // 쿠키로 로그인 상태를 복원한 뒤에 화면을 그린다. (새로고침해도 로그인 유지)
  const [ready, setReady] = useState(false);
  useEffect(() => {
    // 로그인 전이면 비로그인 상태로 시작 (restoreLogin 안에서 처리, 서버 연결 문제만 콘솔에 표시)
    restoreLogin().finally(() => setReady(true));
  }, []);

  if (!ready) return null;

  return (
    <Router>
      <Routes>
        {/* 공통 레이아웃이 적용되는 영역 */}
        <Route element={<MainLayout />}>
          <Route path="/" element={<MainPage />} />
          <Route path="/performances" element={<PerformanceList />} />
          <Route path="/performances/:id" element={<PerformanceDetail />} />
          <Route path="/company" element={<CompanyPage />} />
          <Route path="/terms" element={<TermsPage />} />
          <Route path="/privacy" element={<PrivacyPage />} />
          <Route path="/youth-policy" element={<YouthPolicyPage />} />
          <Route path="/ticket-sales" element={<TicketSalesPage />} />

          {/* 인증 및 마이페이지 */}
          <Route path="/login" element={<Login />} />
          <Route path="/admin/login" element={<Navigate to="/login" replace />} />
          <Route path="/signup" element={<Signup />} />
          <Route path="/mypage" element={<PrivateRoute><MyPage /></PrivateRoute>} />
          <Route path="/mypage/edit" element={<PrivateRoute allowAdmin><MemberEdit /></PrivateRoute>} />

          {/* 관리자 회원 관리 (1번 곽예림) */}
          <Route path="/admin/members" element={<AdminRoute><MyPage admin /></AdminRoute>} />
          <Route path="/admin/members/:memberId" element={<AdminRoute><MemberEdit admin /></AdminRoute>} />

          {/* 예매 및 결제 영역 */}
          <Route path="/schedules/:scheduleId/seats" element={<PrivateRoute><SeatSelect /></PrivateRoute>} />

          <Route path="/booking/confirm" element={<BookingConfirm />} />
          <Route path="/booking/:bookingId" element={<PrivateRoute><BookingConfirm /></PrivateRoute>} />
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
          <Route path="/support/notices" element={<NoticePage />} />
          <Route path="/support/notices/:id" element={<NoticeDetail />} />

          {/* 관리자 (관리자 전용 레이아웃이 생기면 이 묶음을 그대로 옮긴다) */}
          <Route path="/admin" element={<AdminRoute><AdminDashboard /></AdminRoute>} />
          <Route path="/admin/performances" element={<AdminRoute><PerformanceManage /></AdminRoute>} />
          <Route path="/admin/performances/:performanceId/schedules" element={<AdminRoute><ScheduleManage /></AdminRoute>} />
          <Route path="/admin/faqs" element={<AdminRoute><FaqManage /></AdminRoute>} />
          <Route path="/admin/inquiries" element={<AdminRoute><InquiryManage /></AdminRoute>} />

          <Route path="/admin/sales" element={<AdminRoute><SalesStats /></AdminRoute>} />
          <Route path="/admin/bookings" element={<AdminRoute><BookingManage /></AdminRoute>} />
        </Route>

        {/* 관리자 전용 영역 */}
        {/* 관리자 사이트: 관리자 전용 사이드바 레이아웃 */}
        <Route path="/admin" element={<AdminRoute><AdminLayout /></AdminRoute>}>
          {/* 관리자 회원 관리 (1번 곽예림) */}
          <Route path="/admin/members" element={<AdminRoute><MyPage admin /></AdminRoute>} />
          <Route path="/admin/members/:memberId" element={<AdminRoute><MemberEdit admin /></AdminRoute>} />
          <Route path="members" element={<MyPage admin />} />
          <Route path="members/:memberId" element={<MemberEdit admin />} />

          {/* (5번 정연서) */}
          <Route index element={<AdminDashboard />} />
          <Route path="/admin/sales" element={<AdminRoute><SalesStats /></AdminRoute>} /> 
          <Route path="performances" element={<PerformanceManage />} />
          <Route path="performances/:performanceId/schedules" element={<ScheduleManage />} />

          <Route path="notices" element={<NoticeManage />} />
          <Route path="faqs" element={<FaqManage />} />
          <Route path="inquiries" element={<InquiryManage />} />
          <Route path="bookings" element={<BookingManage />} />
        </Route>
        {/* 없는 주소는 홈으로 */}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Router>
  );
}