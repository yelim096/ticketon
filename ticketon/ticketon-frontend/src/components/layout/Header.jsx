import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../api/store';
import { logout as serverLogout, errorText } from '../../api/api';
import './Header.css';

export default function Header() {
  const [keyword, setKeyword] = useState('');
  const navigate = useNavigate();

  // 로그인 상태: store 의 user (새로고침 시 AppRouter 의 restoreLogin 으로 복원)
  const user = useAuth((s) => s.user);
  const isLoggedIn = !!user;

  // 서버 로그아웃(쿠키·로그인 기록 삭제) 후 홈으로
  const handleLogout = async () => {
    try {
      await serverLogout();
      navigate('/');
    } catch (e) {
      alert(errorText(e));
    }
  };

  const handleSearch = (e) => {
    e.preventDefault();
    if (!keyword.trim()) return;
    navigate(`/performances?q=${encodeURIComponent(keyword)}`);
  };

  return (
    <header className="site-header">
      <div className="header-inner">
        {/* 로고 */}
        <Link to="/" className="header-logo">
          ticket<span>On</span>
        </Link>

        {/* 통합 검색바 */}
        <form className="header-search-form" onSubmit={handleSearch}>
          <input
            type="text"
            placeholder="공연명, 출연진을 검색해보세요"
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <button type="submit">검색</button>
        </form>

        {/* 우측 유저 메뉴 */}
        <div className="header-nav-menu">
          {isLoggedIn ? (
            <>
              <span className="header-user">{user.nickname} 님</span>
              {user.role === 'ADMIN' ? (
                <>
                  <Link to="/admin">대시보드</Link>
		              <Link to="/mypage/edit">내 정보 수정</Link>
                  <Link to="/admin/performances">공연 관리</Link>
                  <Link to="/admin/members">회원 관리</Link>
                  <Link to="/admin/faqs">FAQ 관리</Link>
                  <Link to="/admin/inquiries">문의 관리</Link>
                  <Link to="/admin/sales">매출 통계</Link>
                  <Link to="/admin/bookings">예매 관리</Link>
                </>
              ) : (
                // 일반 회원 메뉴
                <>
                  <Link to="/mypage">마이페이지</Link>
                  <Link to="/support/faq">FAQ</Link>
                  <Link to="/support/inquiries">1:1 문의</Link>
                </>
              )}

              <button type="button" className="btn-text" onClick={handleLogout}>
                로그아웃
              </button>
            </>
          ) : (
            <>
              <Link to="/login">로그인</Link>
              <Link to="/signup" className="signup-link">회원가입</Link>
              {/* 개발 중 테스트용. 배포 시 숨기거나 관리자 주소로만 접근 */}
              <Link to="/admin/login">관리자 로그인</Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}