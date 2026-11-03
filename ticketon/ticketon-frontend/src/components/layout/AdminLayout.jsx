import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import ErrorBoundary from '../common/ErrorBoundary';
import { useAuth } from '../../api/store';
import { logout as serverLogout, errorText } from '../../api/api';
import { getAdminBadges, ADMIN_BADGES_REFRESH } from '../../services/adminService';
import './AdminLayout.css';

// 사이드바 알림 숫자를 다시 불러오는 간격 (1분). 메뉴를 옮길 때와 문의 답변 직후에도 다시 불러옴
const BADGE_REFRESH_MS = 60_000;

const menuGroups = [
  {
    title: '공연 운영',
    items: [
      { label: '공연·전시 관리', to: '/admin/performances', icon: '▣' },
    ],
  },
  {
    title: '예매 운영',
    items: [
      { label: '예매 관리', to: '/admin/bookings', icon: '▤', badge: 'refundPending', badgeTitle: '환불 대기' },
      { label: '입장 확인', to: '/admin/tickets/check', icon: '✓' },
      { label: '의심 예매', to: '/admin/monitoring/suspicious', icon: '⚠' },
      { label: '매출 통계', to: '/admin/sales', icon: '₩' },
      { label: '쿠폰 관리', to: '/admin/coupons', icon: '♧' },
      { label: '이벤트 관리', to: '/admin/events', icon: '🎁' },
    ],
  },
  {
    title: '회원 관리',
    items: [
      { label: '회원 관리', to: '/admin/members', icon: '♙' },
    ],
  },
  {
    title: '고객센터',
    items: [
      { label: '공지사항 관리', to: '/admin/notices', icon: '📢' },
      { label: 'FAQ 관리', to: '/admin/faqs', icon: '?' },
      { label: '문의 관리', to: '/admin/inquiries', icon: '✉', badge: 'waitingInquiries', badgeTitle: '답변 대기' },
    ],
  },
];

export default function AdminLayout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const user = useAuth((s) => s.user);
  const navigate = useNavigate();

  const { pathname } = useLocation();

  // ===== 사이드바 알림 숫자 (답변 대기 문의 · 환불 대기) =====
  // 실패해도 메뉴는 그대로 써야 하므로 오류는 무시하고 숫자만 안 보이게 한다
  const [badges, setBadges] = useState({});

  useEffect(() => {
    let ignore = false;
    const load = () => {
      if (document.hidden) return;   // 다른 탭을 보고 있을 때는 부르지 않음
      getAdminBadges()
        .then((data) => !ignore && setBadges(data ?? {}))
        .catch(() => { });
    };
    load();
    const timer = setInterval(load, BADGE_REFRESH_MS);
    window.addEventListener(ADMIN_BADGES_REFRESH, load);
    document.addEventListener('visibilitychange', load);
    return () => {
      ignore = true;
      clearInterval(timer);
      window.removeEventListener(ADMIN_BADGES_REFRESH, load);
      document.removeEventListener('visibilitychange', load);
    };
  }, [pathname]);   // 메뉴를 옮길 때마다 새로 불러옴

  const handleLogout = async () => {
    try {
      await serverLogout();
      navigate('/');
    } catch (e) {
      alert(errorText(e));
    }
  };

  const closeMobileMenu = () => setMobileOpen(false);

  return (
    <div className={`admin-shell${collapsed ? ' admin-shell--collapsed' : ''}`}>
      {mobileOpen && <button className="admin-sidebar-backdrop" aria-label="메뉴 닫기" onClick={closeMobileMenu} />}

      <aside className={`admin-sidebar${mobileOpen ? ' admin-sidebar--open' : ''}`}>
        <div className="admin-sidebar-brand">
          <NavLink to="/admin" className="admin-brand-link" onClick={closeMobileMenu}>
            <div className="admin-brand">
              <span className="admin-brand-mark"></span>
              <div className="admin-brand-info">
                <span className="admin-brand-name"></span>
                <small>ADMIN</small>
              </div>
            </div>
          </NavLink>
          <button className="admin-mobile-close" onClick={closeMobileMenu} aria-label="메뉴 닫기">×</button>
        </div>

        <nav className="admin-sidebar-nav" aria-label="관리자 메뉴">
          <NavLink to="/admin" end onClick={closeMobileMenu} className={({ isActive }) => `admin-nav-link${isActive ? ' is-active' : ''}`}>
            <span className="admin-nav-icon">⌂</span><span className="admin-nav-label">대시보드</span>
          </NavLink>

          {menuGroups.map((group) => (
            <section className="admin-nav-group" key={group.title}>
              <h2 className="admin-nav-group-title">{group.title}</h2>
              {group.items.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  onClick={closeMobileMenu}
                  title={collapsed ? item.label : undefined}
                  className={({ isActive }) => `admin-nav-link${isActive ? ' is-active' : ''}`}
                >
                  <span className="admin-nav-icon">{item.icon}</span>
                  <span className="admin-nav-label">{item.label}</span>
                  {item.badge && badges[item.badge] > 0 && (
                    <span className="admin-nav-badge" title={`${item.badgeTitle} ${badges[item.badge]}건`}>
                      {badges[item.badge] > 99 ? '99+' : badges[item.badge]}
                    </span>
                  )}
                </NavLink>
              ))}
            </section>
          ))}
        </nav>

        <div className="admin-sidebar-bottom">
          <NavLink to="/" className="admin-nav-link" onClick={closeMobileMenu}>
            <span className="admin-nav-icon">↗</span><span className="admin-nav-label">사용자 사이트</span>
          </NavLink>
          <button className="admin-collapse-button" onClick={() => setCollapsed((value) => !value)}>
            <span className="admin-nav-icon">{collapsed ? '»' : '«'}</span>
            <span className="admin-nav-label">메뉴 접기</span>
          </button>
        </div>
      </aside>

      <div className="admin-main-column">
        <header className="admin-topbar">
          <button className="admin-mobile-menu-button" onClick={() => setMobileOpen(true)} aria-label="관리자 메뉴 열기">☰</button>
          <div className="admin-topbar-title">관리자 페이지</div>
          <div className="admin-topbar-user">
            <span className="admin-topbar-nickname">{user?.nickname || '관리자'}</span>
            <NavLink to="/mypage/edit" className="admin-topbar-profile">내 정보</NavLink>
            <button className="admin-topbar-logout" onClick={handleLogout}>로그아웃</button>
          </div>
        </header>
        <main className="admin-main-content">
          <ErrorBoundary admin>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>
    </div>
  );
}
