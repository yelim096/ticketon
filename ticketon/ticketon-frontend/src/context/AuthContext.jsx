import React, { createContext, useContext, useState, useEffect } from 'react';
import axiosInstance from '../api/axiosInstance';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [isLoading, setIsLoading] = useState(true);

  // 앱 초기 실행 시 토큰 존재 여부 확인 및 유저 정보 로드
  useEffect(() => {
    const token = localStorage.getItem('accessToken');
    if (token) {
      // 토큰이 있다면 유저 정보 복원 로직 수행 (필요 시 /api/v1/auth/me 등 호출)
      setUser({ token });
    }
    setIsLoading(false);
  }, []);

  // 로그인 함수
  const login = async (email, password) => {
    try {
      const response = await axiosInstance.post('/auth/login', { email, password });
      const { accessToken, nickname, role } = response.data;

      localStorage.setItem('accessToken', accessToken);
      setUser({ email, nickname, role });
      return true;
    } catch (error) {
      console.error('로그인 실패:', error);
      throw error;
    }
  };

  // 로그아웃 함수
  const logout = () => {
    localStorage.removeItem('accessToken');
    setUser(null);
  };

  return (
    <AuthContext.Provider value={{ user, isLoggedIn: !!user, login, logout, isLoading }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}