import React from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import './SupportLayout.css';

export default function SupportLayout() {
  const location = useLocation();

  const isNotice = location.pathname.startsWith('/support/notices');
  const isFaq = location.pathname === '/support/faq';
  const isInquiry = location.pathname.startsWith('/support/inquiries');

  const pageTitle = isNotice
    ? '공지사항'
    : isFaq
      ? '자주 묻는 질문'
      : isInquiry
        ? '1:1 문의'
        : '고객센터';

  return (
    <section className="support-layout">
      <aside className="support-sidebar">
        <h2 className="support-sidebar-title">고객센터</h2>

        <div className="support-menu-group">
          <p className="support-menu-label">안내</p>

          <NavLink
            to="/support/notices"
            className={({ isActive }) =>
              `support-menu-link ${isNotice && isActive ? 'active' : ''}`
            }
          >
            <i className="bi bi-megaphone-fill support-menu-icon" aria-hidden="true"></i>
            <span>공지사항</span>
          </NavLink>

          <NavLink
            to="/support/faq"
            className={({ isActive }) =>
              `support-menu-link ${isActive ? 'active' : ''}`
            }
          >
            <i className="bi bi-question-circle-fill support-menu-icon" aria-hidden="true"></i>
            <span>자주 묻는 질문</span>
          </NavLink>
        </div>

        <div className="support-menu-group">
          <p className="support-menu-label">문의</p>

          <NavLink
            to="/support/inquiries"
            className={({ isActive }) =>
              `support-menu-link ${isActive ? 'active' : ''}`
            }
          >
            <i className="bi bi-chat-dots-fill support-menu-icon" aria-hidden="true"></i>
            <span>1:1 문의</span>
          </NavLink>
        </div>
      </aside>

      <main className="support-content">
        <h1 className="support-content-title">{pageTitle}</h1>
        <div className="support-content-body">
          <Outlet />
        </div>
      </main>
    </section>
  );
}