import React, { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../../api/store';
import { logout as serverLogout, errorText } from '../../api/api';
import './AdminLayout.css';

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
      { label: '예매 관리', to: '/admin/bookings', icon: '▤' },
      { label: '매출 통계', to: '/admin/sales', icon: '₩' },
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
      { label: '문의 관리', to: '/admin/inquiries', icon: '✉' },
    ],
  },
];

export default function AdminLayout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const user = useAuth((s) => s.user);
  const navigate = useNavigate();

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
          <Outlet />
        </main>
      </div>
    </div>
  );
}
