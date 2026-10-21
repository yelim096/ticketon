import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import './Header.css';

export default function Header() {
  const [keyword, setKeyword] = useState('');
  const navigate = useNavigate();

  // 임시 로그인 상태 (추후 AuthContext와 연동)
  const isLoggedIn = false; 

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
              <Link to="/mypage">마이페이지</Link>
              <button className="btn-text">로그아웃</button>
            </>
          ) : (
            <>
              <Link to="/login">로그인</Link>
              <Link to="/signup" className="signup-link">회원가입</Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}