import React, { useEffect, useState } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { restoreLogin } from '../api/api';

// Main Layout
import MainLayout from '../components/layout/MainLayout';
import SupportLayout from '../pages/support/SupportLayout';

// 관리자 전용 레이아웃
import AdminLayout from '../components/layout/AdminLayout';

// 사이트 정보
import CompanyPage from '../pages/info/CompanyPage';
import TermsPage from '../pages/info/TermsPage';
import PrivacyPage from '../pages/info/PrivacyPage';
import YouthPolicyPage from '../pages/info/YouthPolicyPage';
import TicketSalesPage from '../pages/info/TicketSalesPage';
import NotFound from '../components/common/NotFound';

// 접근 제한
import PrivateRoute from './PrivateRoute';
import AdminRoute from './AdminRoute';

// 공연
import MainPage from '../pages/performance/MainPage';
import PerformanceList from '../pages/performance/PerformanceList';
import PerformanceDetail from '../pages/performance/PerformanceDetail';

// 인증 및 마이페이지
import Login from '../pages/auth/Login';
import Signup from '../pages/auth/Signup';
import MyPage from '../pages/member/MyPage';
import MemberEdit from '../pages/member/MemberEdit';
import WishlistPage from '../pages/member/WishlistPage';

// 좌석 및 예매
import SeatSelect from '../pages/seat/SeatSelect';
import BookingConfirm from '../pages/seat/BookingConfirm';

// 결제 및 티켓
import PaymentPage from '../pages/payment/PaymentPage';
import PaymentResult from '../pages/payment/PaymentResult';
import TicketList from '../pages/ticket/TicketList';
import TicketDetail from '../pages/ticket/TicketDetail';

// 관리자 및 고객센터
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
import FaqPage from '../pages/support/FaqPage';
import TicketCheck from '../pages/admin/TicketCheck';

export default function AppRouter() {
    // 쿠키로 로그인 상태를 복원한 뒤 화면을 그린다.
    const [ready, setReady] = useState(false);

    useEffect(() => {
        restoreLogin().finally(() => setReady(true));
    }, []);

    if (!ready) return null;

    return (
        <Router>
            <Routes>
                {/* 공통 레이아웃 */}
                <Route element={<MainLayout />}>
                    <Route path="/" element={<MainPage />} />
                    <Route path="/performances" element={<PerformanceList />} />
                    <Route path="/performances/:id" element={<PerformanceDetail />} />

                    {/* 사이트 정보 */}
                    <Route path="/company" element={<CompanyPage />} />
                    <Route path="/terms" element={<TermsPage />} />
                    <Route path="/privacy" element={<PrivacyPage />} />
                    <Route path="/youth-policy" element={<YouthPolicyPage />} />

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

                    {/* 인증 및 마이페이지 */}
                    <Route path="/login" element={<Login />} />
                    <Route path="/admin/login" element={<Navigate to="/login" replace />} />
                    <Route path="/signup" element={<Signup />} />

                    <Route
                        path="/mypage"
                        element={
                            <PrivateRoute>
                                <MyPage />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/mypage/wishlist"
                        element={
                            <PrivateRoute>
                                <WishlistPage />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/mypage/bookings/:bookingId"
                        element={
                            <PrivateRoute>
                                <MyPage booking />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/mypage/edit"
                        element={
                            <PrivateRoute allowAdmin>
                                <MemberEdit />
                            </PrivateRoute>
                        }
                    />

                    {/* 예매 및 결제 */}
                    <Route
                        path="/schedules/:scheduleId/seats"
                        element={
                            <PrivateRoute>
                                <SeatSelect />
                            </PrivateRoute>
                        }
                    />
                    <Route path="/booking/confirm" element={<BookingConfirm />} />
                    <Route
                        path="/booking/:bookingId"
                        element={
                            <PrivateRoute>
                                <BookingConfirm />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/payments/:bookingId"
                        element={
                            <PrivateRoute>
                                <PaymentPage />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/payment/result"
                        element={
                            <PrivateRoute>
                                <PaymentResult />
                            </PrivateRoute>
                        }
                    />

                    {/* 티켓 */}
                    <Route
                        path="/tickets"
                        element={
                            <PrivateRoute>
                                <TicketList />
                            </PrivateRoute>
                        }
                    />
                    <Route
                        path="/tickets/:id"
                        element={
                            <PrivateRoute>
                                <TicketDetail />
                            </PrivateRoute>
                        }
                    />

                    {/* 고객센터 */}
                    <Route path="/support/notices" element={<NoticePage />} />
                    <Route path="/support/notices/:id" element={<NoticeDetail />} />
                    <Route path="/support/faq" element={<FaqPage />} />
                    <Route
                        path="/support/inquiries"
                        element={
                            <PrivateRoute>
                                <InquiryPage />
                            </PrivateRoute>
                        }
                    />

                    {/* 위에 없는 주소 */}
                    <Route path="*" element={<NotFound />} />
                </Route>

                {/* 관리자 사이트 */}
                <Route
                    path="/admin"
                    element={
                        <AdminRoute>
                            <AdminLayout />
                        </AdminRoute>
                    }
                >
                    <Route path="members" element={<MyPage admin />} />
                    <Route path="members/:memberId" element={<MemberEdit admin />} />

                    <Route index element={<AdminDashboard />} />
                    <Route path="sales" element={<SalesStats />} />
                    <Route path="performances" element={<PerformanceManage />} />
                    <Route
                        path="performances/:performanceId/schedules"
                        element={<ScheduleManage />}
                    />
                    <Route path="bookings" element={<BookingManage />} />
                    <Route path="tickets/check" element={<TicketCheck />} />
                    <Route path="notices" element={<NoticeManage />} />
                    <Route path="faqs" element={<FaqManage />} />
                    <Route path="inquiries" element={<InquiryManage />} />

                    <Route path="*" element={<NotFound admin />} />
                </Route>
            </Routes>
        </Router>
    );
}