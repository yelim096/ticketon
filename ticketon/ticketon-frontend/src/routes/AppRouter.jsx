import React from 'react';
import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';

// Layout
import MainLayout from '../components/layout/MainLayout';

// 2번: 최현이 (공연/공연장/회차)
import MainPage from '../pages/performance/MainPage';
import PerformanceList from '../pages/performance/PerformanceList';
import PerformanceDetail from '../pages/performance/PerformanceDetail';

// 타 팀원 담당 페이지 (임시 껍데기 또는 연결)
// 1번: 곽예림 (인증/마이페이지)
import Login from '../pages/auth/Login';
import Signup from '../pages/auth/Signup';
import MyPage from '../pages/member/MyPage';

// 3번: 박지민 (좌석/예매)
import SeatSelect from '../pages/seat/SeatSelect';
import BookingConfirm from '../pages/seat/BookingConfirm';

// 4번: 연승혁 (결제/티켓)
import PaymentPage from '../pages/payment/PaymentPage';
import PaymentResult from '../pages/payment/PaymentResult';

// 5번: 정연서 (관리자)
import AdminDashboard from '../pages/admin/AdminDashboard';

export default function AppRouter() {
  return (
    <Router>
      <Routes>
        {/* 공통 레이아웃이 적용되는 영역 */}
        <Route element={<MainLayout />}>
          <Route path="/" element={<MainPage />} />
          <Route path="/performances" element={<PerformanceList />} />
          <Route path="/performances/:id" element={<PerformanceDetail />} />
          
          {/* 인증 및 마이페이지 */}
          <Route path="/login" element={<Login />} />
          <Route path="/signup" element={<Signup />} />
          <Route path="/mypage" element={<MyPage />} />

          {/* 예매 및 결제 영역 */}
          <Route path="/schedules/:scheduleId/seats" element={<SeatSelect />} />
          <Route path="/booking/confirm" element={<BookingConfirm />} />
          <Route path="/payment" element={<PaymentPage />} />
          <Route path="/payment/result" element={<PaymentResult />} />
        </Route>

        {/* 관리자 전용 영역 */}
        <Route path="/admin" element={<AdminDashboard />} />
      </Routes>
    </Router>
  );
}