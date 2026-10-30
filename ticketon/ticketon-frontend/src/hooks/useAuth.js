import { useAuth as useAuthStore } from '../api/store';

/*
로그인 상태 읽기 (호환용) — api/store 의 zustand store 와 같은 값을 돌려준다.
예전에는 context/AuthContext 에서 export 하지 않은 AuthContext 를 import 해서 항상 undefined 였다.
새 코드에서는 api/store 의 useAuth((s) => s.user) 를 바로 쓰면 된다.
*/
export default function useAuth() {
  const user = useAuthStore((s) => s.user);
  const logout = useAuthStore((s) => s.logout);
  return { user, isLoggedIn: !!user, logout, isLoading: false };
}
