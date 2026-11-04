
import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../../api/store';
import { logout as serverLogout, errorText } from '../../api/api';
import ticketonLogoDark from '../../assets/logo/ticketon-logo-dark.png';
import ticketonLogoWhite from '../../assets/logo/ticketon-logo.png';
import NotificationBell from './NotificationBell';
import GenreOpenPopup from './GenreOpenPopup';
import './Header.css';

export default function Header() {
  const [keyword, setKeyword] = useState('');
  const [isScrolled, setIsScrolled] = useState(false);
  const [showTopButton, setShowTopButton] = useState(false);

  const navigate = useNavigate();
  const location = useLocation();

  const user = useAuth((s) => s.user);
  const isLoggedIn = !!user;

  const isHome = location.pathname === '/';

  // 화면 이동 또는 로그인 상태 변경 시 검색어 초기화
  useEffect(() => {
    setKeyword('');
  }, [location.pathname, isLoggedIn]);

  // 스크롤 위치에 따라 헤더 디자인 변경
  useEffect(() => {
    const handleScroll = () => {
      const scrollY = window.scrollY;

      // 스크롤 위치가 300px을 넘으면 TOP 버튼 표시
      setShowTopButton(scrollY > 300);

      const banner = document.querySelector('.main-banner-image');

      if (!banner) {
        setIsScrolled(false);
        return;
      }

      // 메인 배너의 문서 기준 끝 위치
      const bannerBottom =
        banner.getBoundingClientRect().bottom + window.scrollY;

      // 배너 끝까지 스크롤하면 헤더 표시
      setIsScrolled(scrollY >= bannerBottom);
    };

    handleScroll();

    window.addEventListener('scroll', handleScroll, { passive: true });
    window.addEventListener('resize', handleScroll);

    return () => {
      window.removeEventListener('scroll', handleScroll);
      window.removeEventListener('resize', handleScroll);
    };
  }, []);

  // 서버 로그아웃
  const handleLogout = async () => {
    try {
      await serverLogout();

      // 로그아웃 시 검색어 초기화
      setKeyword('');

      navigate('/');
    } catch (e) {
      alert(errorText(e));
    }
  };

  // 통합 검색
  const handleSearch = (e) => {
    e.preventDefault();

    const trimmedKeyword = keyword.trim();

    if (!trimmedKeyword) return;

    navigate(`/performances?q=${encodeURIComponent(trimmedKeyword)}`);
  };

  return (
    <>
      <header
        className={`site-header ${isHome ? 'home-header' : ''
          } ${isHome && isScrolled ? 'is-scrolled' : ''}`}
      >
        <div className="header-inner">
          {/* 로고 + 회원 정보 */}
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            <Link to="/" className="header-logo" aria-label="TicketON 홈">
              <img
                src={isHome && !isScrolled ? ticketonLogoDark : ticketonLogoWhite}
                alt="TicketON"
              />
            </Link>

            {isLoggedIn && (
              <>
                <span className="header-user">{user.nickname} 님</span>

                {/* 회원 알림 (관리자 계정은 회원 알림이 없어서 숨김)
                    - 종 아이콘: 일반 알림 / 왼쪽 아래 팝업: 선호 장르 새 공연 */}
                {user.role !== 'ADMIN' && (
                  <>
                    <NotificationBell />
                    <GenreOpenPopup />
                  </>
                )}
              </>
            )}
          </div>

          {/* 우측 유저 메뉴 */}
          <nav className="header-nav-menu" aria-label="사용자 메뉴">
            {/* 모든 방문자에게 공통 노출 */}
            <Link to="/events">이벤트</Link>
            <Link to="/support/faq">고객센터</Link>

            {isLoggedIn ? (
              <>
                {user.role === 'ADMIN' ? (
                  <>
                    <Link to="/admin">대시보드</Link>
                    <Link to="/mypage/edit">내 정보 수정</Link>
                  </>
                ) : (
                  <>
                    <Link to="/mypage">마이페이지</Link>
                  </>
                )}

                <button
                  type="button"
                  className="btn-text"
                  onClick={handleLogout}
                >
                  로그아웃
                </button>
              </>
            ) : (
              <>
                <Link to="/login">로그인</Link>
                <Link to="/signup" className="signup-link">
                  회원가입
                </Link>
              </>
            )}
          </nav>

          {/* 통합 검색바 */}
          <form className="header-search-form" onSubmit={handleSearch}>
            <input
              type="text"
              placeholder="공연명, 출연진을 검색해보세요"
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              aria-label="공연명 또는 출연진 검색"
            />

            <button type="submit">검색</button>
          </form>
        </div>
      </header>

      {/* TOP 버튼 */}
      {showTopButton && (
        <button
          type="button"
          className="top-button"
          onClick={() =>
            window.scrollTo({
              top: 0,
              behavior: 'smooth',
            })
          }
          aria-label="페이지 최상단으로 이동"
          title="맨 위로"
        >
          <span className="top-button-arrow">▲</span>
          <span className="top-button-text">TOP</span>
        </button>
      )}
    </>
  );
}
