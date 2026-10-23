import { Navigate } from 'react-router-dom';
import { useAuth } from '../api/store';

/*
관리자(ADMIN)만 children 을 보여준다.
<AdminRoute><AdminDashboard /></AdminRoute>
- 로그인 전 → /login (회원·관리자 공용 로그인)
- 일반 회원이면 → 홈
*/
export default function AdminRoute({ children }) {
  const user = useAuth((s) => s.user);
  if (!user) return <Navigate to="/login" replace />;
  if (user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return children;
}
