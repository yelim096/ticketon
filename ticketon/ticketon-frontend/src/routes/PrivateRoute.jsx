import { Navigate } from 'react-router-dom';
import { useAuth } from '../api/store';

/*
로그인한 일반 회원(USER)만 children 을 보여준다.
<PrivateRoute><MyPage /></PrivateRoute>
<PrivateRoute allowAdmin><MemberEdit /></PrivateRoute>  → 관리자(ADMIN)도 허용 (내 정보 수정 등)
- 로그인 전 → /login
- 권한이 다르면 → 홈
*/
export default function PrivateRoute({ children, allowAdmin = false }) {
  const user = useAuth((s) => s.user);
  if (!user) return <Navigate to="/login" replace />;
  if (user.role !== 'USER' && !(allowAdmin && user.role === 'ADMIN')) return <Navigate to="/" replace />;
  return children;
}
