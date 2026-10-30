import { createContext } from 'react';
import { useAuth } from '../api/store';

/*
로그인 상태 Context (호환용)
- 실제 로그인 상태는 zustand store(api/store.js)가 관리한다. (JWT 는 HttpOnly 쿠키라 자바스크립트가 볼 수 없다)
- 예전에는 localStorage 의 accessToken 으로 따로 상태를 만들어, store 와 로그인 여부가 어긋날 수 있었다.
  이제 Provider 는 store 값을 그대로 내려준다. 화면에서는 api/store 의 useAuth 를 쓰면 된다.
  (hooks/useAuth.js 도 같은 store 값을 돌려준다)
*/
const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const user = useAuth((s) => s.user);
  const logout = useAuth((s) => s.logout);

  return (
    <AuthContext.Provider value={{ user, isLoggedIn: !!user, logout, isLoading: false }}>
      {children}
    </AuthContext.Provider>
  );
}
