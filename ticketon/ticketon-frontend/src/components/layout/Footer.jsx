import React from 'react';
import './Footer.css';

export default function Footer() {
  return (
    <footer className="site-footer">
      <div className="footer-inner">
        <p className="footer-logo">ticketOn</p>
        <p className="footer-info">
          [ticketOn] | 이 사이트는 교육용으로 제작되었습니다. 실제 사용하실 수 없습니다. <br />
          팀장 / 부팀장 : 곽예림, 박지민<br />
          팀원 : 연승혁 정연서 최현이</p>
        <p className="footer-copy">
          Copyright &copy; ticketOn Corp. All rights reserved. 2026.11.12
        </p>
      </div>
    </footer>
  );
}