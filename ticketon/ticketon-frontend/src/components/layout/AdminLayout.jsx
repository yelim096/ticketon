
import { useEffect, useState } from 'react';
import {
  NavLink,
  Outlet,
  useLocation,
  useNavigate,
} from 'react-router-dom';

import {
  House,
  Clapperboard,
  TicketCheck,
  ScanLine,
  ShieldAlert,
  ChartNoAxesCombined,
  TicketPercent,
  Gift,
  UsersRound,
  Megaphone,
  CircleHelp,
  MessagesSquare,
  ExternalLink,
  ChevronLeft,
  ChevronRight,
} from 'lucide-react';

import ErrorBoundary from '../common/ErrorBoundary';
import { useAuth } from '../../api/store';
import { logout as serverLogout, errorText } from '../../api/api';
import {
  getAdminBadges,
  ADMIN_BADGES_REFRESH,
} from '../../services/adminService';

import './AdminLayout.css';

// 사이드바 알림 숫자 새로고침 간격 (1분)
const BADGE_REFRESH_MS = 60_000;

// 아이콘 공통 설정
const ICON_SIZE = 20;
const ICON_STROKE = 2;

// 관리자 메뉴 구성
const menuGroups = [
  {
    title: '공연 운영',
    items: [
      {
        label: '공연·전시 관리',
        to: '/admin/performances',
        icon: Clapperboard,
      },
    ],
  },
  {
    title: '예매 운영',
    items: [
      {
        label: '예매 관리',
        to: '/admin/bookings',
        icon: TicketCheck,
        badge: 'refundPending',
        badgeTitle: '환불 대기',
      },
      {
        label: '입장 확인',
        to: '/admin/tickets/check',
        icon: ScanLine,
      },
      {
        label: '의심 예매',
        to: '/admin/monitoring/suspicious',
        icon: ShieldAlert,
      },
      {
        label: '매출 통계',
        to: '/admin/sales',
        icon: ChartNoAxesCombined,
      },
      {
        label: '쿠폰 관리',
        to: '/admin/coupons',
        icon: TicketPercent,
      },
      {
        label: '이벤트 관리',
        to: '/admin/events',
        icon: Gift,
      },
    ],
  },
  {
    title: '회원 관리',
    items: [
      {
        label: '회원 관리',
        to: '/admin/members',
        icon: UsersRound,
      },
    ],
  },
  {
    title: '고객센터',
    items: [
      {
        label: '공지사항 관리',
        to: '/admin/notices',
        icon: Megaphone,
      },
      {
        label: 'FAQ 관리',
        to: '/admin/faqs',
        icon: CircleHelp,
      },
      {
        label: '문의 관리',
        to: '/admin/inquiries',
        icon: MessagesSquare,
        badge: 'waitingInquiries',
        badgeTitle: '답변 대기',
      },
    ],
  },
];

// 공통 아이콘 컴포넌트
function MenuIcon({ icon: Icon }) {
  return (
    <span className="admin-nav-icon">
      <Icon
        size={ICON_SIZE}
        strokeWidth={ICON_STROKE}
        color="currentColor"
        aria-hidden="true"
      />
    </span>
  );
}

export default function AdminLayout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);

  const user = useAuth((s) => s.user);
  const navigate = useNavigate();
  const { pathname } = useLocation();

  // 사이드바 알림 숫자
  const [badges, setBadges] = useState({});

  useEffect(() => {
    let ignore = false;

    const load = () => {
      if (document.hidden) return;

      getAdminBadges()
        .then((data) => {
          if (!ignore) {
            setBadges(data ?? {});
          }
        })
        .catch(() => {});
    };

    load();

    const timer = setInterval(load, BADGE_REFRESH_MS);

    window.addEventListener(ADMIN_BADGES_REFRESH, load);
    document.addEventListener('visibilitychange', load);

    return () => {
      ignore = true;
      clearInterval(timer);

      window.removeEventListener(
        ADMIN_BADGES_REFRESH,
        load
      );

      document.removeEventListener(
        'visibilitychange',
        load
      );
    };
  }, [pathname]);

  // 로그아웃
  const handleLogout = async () => {
    try {
      await serverLogout();
      navigate('/admin/login');
    } catch (e) {
      alert(errorText(e));
    }
  };

  // 모바일 메뉴 닫기
  const closeMobileMenu = () => {
    setMobileOpen(false);
  };

  return (
    <div
      className={`admin-shell${
        collapsed ? ' admin-shell--collapsed' : ''
      }`}
    >
      {/* 모바일 사이드바 배경 */}
      {mobileOpen && (
        <button
          className="admin-sidebar-backdrop"
          aria-label="메뉴 닫기"
          onClick={closeMobileMenu}
        />
      )}

      {/* 사이드바 */}
      <aside
        className={`admin-sidebar${
          mobileOpen ? ' admin-sidebar--open' : ''
        }`}
      >
        {/* 로고 영역 */}
        <div className="admin-sidebar-brand">
          <NavLink
            to="/admin"
            className="admin-brand-link"
            onClick={closeMobileMenu}
          >
            <div className="admin-brand">
              <span className="admin-brand-mark" />

              <div className="admin-brand-info">
                <span className="admin-brand-name" />
                <small>ADMIN</small>
              </div>
            </div>
          </NavLink>

          <button
            className="admin-mobile-close"
            onClick={closeMobileMenu}
            aria-label="메뉴 닫기"
          >
            ×
          </button>
        </div>

        {/* 사이드바 메뉴 */}
        <nav
          className="admin-sidebar-nav"
          aria-label="관리자 메뉴"
        >
          {/* 대시보드 */}
          <NavLink
            to="/admin"
            end
            onClick={closeMobileMenu}
            className={({ isActive }) =>
              `admin-nav-link${
                isActive ? ' is-active' : ''
              }`
            }
          >
            <MenuIcon icon={House} />

            <span className="admin-nav-label">
              대시보드
            </span>
          </NavLink>

          {/* 메뉴 그룹 */}
          {menuGroups.map((group) => (
            <section
              className="admin-nav-group"
              key={group.title}
            >
              <h2 className="admin-nav-group-title">
                {group.title}
              </h2>

              {group.items.map((item) => {
                const Icon = item.icon;

                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    onClick={closeMobileMenu}
                    title={
                      collapsed
                        ? item.label
                        : undefined
                    }
                    className={({ isActive }) =>
                      `admin-nav-link${
                        isActive ? ' is-active' : ''
                      }`
                    }
                  >
                    <MenuIcon icon={Icon} />

                    <span className="admin-nav-label">
                      {item.label}
                    </span>

                    {/* 알림 숫자 */}
                    {item.badge &&
                      badges[item.badge] > 0 && (
                        <span
                          className="admin-nav-badge"
                          title={`${item.badgeTitle} ${
                            badges[item.badge]
                          }건`}
                        >
                          {badges[item.badge] > 99
                            ? '99+'
                            : badges[item.badge]}
                        </span>
                      )}
                  </NavLink>
                );
              })}
            </section>
          ))}
        </nav>

        {/* 사이드바 하단 */}
        <div className="admin-sidebar-bottom">
          <NavLink
            to="/"
            className="admin-nav-link"
            onClick={closeMobileMenu}
          >
            <MenuIcon icon={ExternalLink} />

            <span className="admin-nav-label">
              사용자 사이트
            </span>
          </NavLink>

          {/* 메뉴 접기 */}
          <button
            className="admin-collapse-button"
            onClick={() =>
              setCollapsed((value) => !value)
            }
          >
            <span className="admin-nav-icon">
              {collapsed ? (
                <ChevronRight
                  size={ICON_SIZE}
                  color="currentColor"
                />
              ) : (
                <ChevronLeft
                  size={ICON_SIZE}
                  color="currentColor"
                />
              )}
            </span>

            <span className="admin-nav-label">
              메뉴 접기
            </span>
          </button>
        </div>
      </aside>

      {/* 메인 콘텐츠 */}
      <div className="admin-main-column">
        {/* 상단바 */}
        <header className="admin-topbar">
          <button
            className="admin-mobile-menu-button"
            onClick={() => setMobileOpen(true)}
            aria-label="관리자 메뉴 열기"
          >
            ☰
          </button>

          <div className="admin-topbar-title">
            관리자 페이지
          </div>

          <div className="admin-topbar-user">
            <span className="admin-topbar-name">
              {user?.name || '관리자'}
            </span>

            <NavLink
              to="/mypage/edit"
              className="admin-topbar-profile"
            >
              내 정보
            </NavLink>

            <button
              className="admin-topbar-logout"
              onClick={handleLogout}
            >
              로그아웃
            </button>
          </div>
        </header>

        {/* 페이지 콘텐츠 */}
        <main className="admin-main-content">
          <ErrorBoundary admin>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>
    </div>
  );
}
