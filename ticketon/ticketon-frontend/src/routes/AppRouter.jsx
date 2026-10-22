import React, { useEffect, useState } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { restoreLogin } from '../api/api';

// Layout
import MainLayout from '../components/layout/MainLayout';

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

// 3번: 박지민 (좌석/예매)
import SeatSelect from '../pages/seat/SeatSelect';
import BookingConfirm from '../pages/seat/BookingConfirm';

// 4번: 연승혁 (결제/티켓)
import PaymentPage from '../pages/payment/PaymentPage';
import PaymentResult from '../pages/payment/PaymentResult';

// 5번: 정연서 (관리자)
import AdminDashboard from '../pages/admin/AdminDashboard';

export default function AppRouter() {
  // 쿠키로 로그인 상태를 복원한 뒤에 화면을 그린다. (새로고침해도 로그인 유지)
  const [ready, setReady] = useState(false);
  useEffect(() => {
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

          {/* 인증 및 마이페이지 */}
          <Route path="/login" element={<Login key="login" />} />
          <Route path="/admin/login" element={<Login key="admin" admin />} />
          <Route path="/signup" element={<Signup />} />
          <Route path="/mypage" element={<PrivateRoute><MyPage /></PrivateRoute>} />
          <Route path="/mypage/edit" element={<PrivateRoute><MemberEdit /></PrivateRoute>} />

          {/* 관리자 회원 관리 (1번 곽예림) */}
          <Route path="/admin/members" element={<AdminRoute><MyPage admin /></AdminRoute>} />
          <Route path="/admin/members/:memberId" element={<AdminRoute><MemberEdit admin /></AdminRoute>} />

          {/* 예매 및 결제 영역 */}
          <Route path="/schedules/:scheduleId/seats" element={<SeatSelect />} />
          <Route path="/booking/confirm" element={<BookingConfirm />} />
          <Route path="/payment" element={<PaymentPage />} />
          <Route path="/payment/result" element={<PaymentResult />} />
        </Route>

        {/* 관리자 전용 영역 */}
        <Route path="/admin" element={<AdminRoute><AdminDashboard /></AdminRoute>} />

        {/* 없는 주소는 홈으로 */}
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Router>
  );
}
