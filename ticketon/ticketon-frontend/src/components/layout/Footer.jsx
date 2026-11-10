import React from 'react';
import { Link } from 'react-router-dom';
import './Footer.css';
import ticketOnLogo from '../../assets/logo/ticketon-logo-dark.png';

export default function Footer() {
  const scrollToTop = () => {
    window.scrollTo({
      top: 0,
      behavior: 'smooth',
    });
  };

  return (
    <footer className="site-footer">
      <div className="footer-inner">
        <div className="footer-top">
          <Link to="/" className="footer-logo" aria-label="TicketON 홈">
            <img src={ticketOnLogo} alt="TicketON" />
          </Link>

          <nav className="footer-links" aria-label="푸터 메뉴">
            <Link to="/company" onClick={() => window.scrollTo(0, 0)}>
              회사소개
            </Link>

            <Link to="/terms" onClick={() => window.scrollTo(0, 0)}>
              이용약관
            </Link>

            <Link
              to="/privacy"
              className="footer-link-strong"
              onClick={() => window.scrollTo(0, 0)}
            >
              개인정보 처리방침
            </Link>

            <Link to="/youth-policy" onClick={() => window.scrollTo(0, 0)}>
              청소년 보호정책
            </Link>

            <Link to="/support/faq" onClick={() => window.scrollTo(0, 0)}>
              고객센터
            </Link>

            <Link to="/ticket-sales" onClick={() => window.scrollTo(0, 0)}>
              티켓판매안내
            </Link>
            
            <Link to="/admin/login" onClick={() => window.scrollTo(0, 0)}>
              관리자 로그인
            </Link>
          </nav>
        </div>

        <div className="footer-divider" />

        <div className="footer-info">
          <p className="footer-notice">
            [TicketON] 이 사이트는 교육용으로 제작되었습니다.
            실제 예매 및 결제 서비스를 이용할 수 없습니다.
          </p>

          <p>
            <strong>팀장 / 부팀장</strong>
            <span>곽예림, 박지민</span>
          </p>

          <p>
            <strong>팀원</strong>
            <span>연승혁, 정연서, 최현이</span>
          </p>
        </div>

        <div className="footer-bottom">
          <p className="footer-copy">
            Copyright &copy; TicketON Corp. All rights reserved.
          </p>
          <p className="footer-year">2026.11.12</p>
        </div>
      </div>
    </footer>
  );
}