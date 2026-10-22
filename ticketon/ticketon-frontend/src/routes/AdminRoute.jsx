import { Navigate } from 'react-router-dom';
import { useAuth } from '../api/store';

// Layout
import MainLayout from '../components/layout/MainLayout';


/*
관리자(ADMIN)만 children 을 보여준다.
<AdminRoute><AdminDashboard /></AdminRoute>
- 로그인 전 → /admin/login
- 일반 회원이면 → 홈
*/
export default function AdminRoute({ children }) {
  const user = useAuth((s) => s.user);
  if (!user) return <Navigate to="/admin/login" replace />;
  if (user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return children;
}
