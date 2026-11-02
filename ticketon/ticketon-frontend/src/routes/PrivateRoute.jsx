import { Navigate } from 'react-router-dom';
import { useAuth } from '../api/store';
import ErrorPage from '../components/common/ErrorPage';

/*
로그인한 일반 회원(USER)만 children 을 보여준다.
<PrivateRoute><MyPage /></PrivateRoute>
<PrivateRoute allowAdmin><MemberEdit /></PrivateRoute>  → 관리자(ADMIN)도 허용 (내 정보 수정 등)
- 로그인 전 → /login
- 관리자가 회원 전용 화면(좌석 선택·결제·내 티켓·마이페이지)에 들어오면 → 홈으로 보내지 않고 안내
*/
export default function PrivateRoute({ children, allowAdmin = false }) {
  const user = useAuth((s) => s.user);
  if (!user) return <Navigate to="/login" replace />;
  if (user.role === 'ADMIN' && !allowAdmin) return <AdminOnlyNotice />;
  if (user.role !== 'USER' && !(allowAdmin && user.role === 'ADMIN')) return <Navigate to="/" replace />;
  return children;
}

/* 관리자 계정으로 회원 전용 화면에 들어왔을 때 (에러 화면 공통 디자인) */
function AdminOnlyNotice() {
  return (
    <ErrorPage
      status="403"
      title="회원 전용 화면이에요"
      description="관리자 계정으로는 예매·결제·티켓 화면을 이용할 수 없습니다. 예매는 일반 회원 계정으로 로그인해 주세요."
      actions={[
        { label: '관리자 대시보드', to: '/admin' },
        { label: '공연 목록', to: '/performances' },
      ]}
    />
  );
}
