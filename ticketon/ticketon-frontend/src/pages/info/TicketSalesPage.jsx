
import React from 'react';
import { Link } from 'react-router-dom';
import './TicketSalesPage.css';

const salesSteps = [
  {
    number: '01',
    title: '판매 준비',
    description:
      '공연 정보, 공연장 정보, 일정 및 좌석 정보를 준비합니다.',
  },
  {
    number: '02',
    title: '공연 정보 등록',
    description:
      '공연명, 포스터, 공연 기간, 관람 등급 등 필요한 정보를 등록합니다.',
  },
  {
    number: '03',
    title: '예매 정보 확인',
    description:
      '회차별 일정과 좌석, 예매 관련 안내가 정확한지 확인합니다.',
  },
  {
    number: '04',
    title: '판매 정보 관리',
    description:
      '등록된 공연 정보와 판매 일정을 확인하고 필요한 내용을 관리합니다.',
  },
];

const requiredItems = [
  '공연명 및 공연 소개',
  '공연 포스터 및 관련 이미지',
  '공연장 및 공연 일정',
  '관람 등급 및 관람 유의사항',
  '좌석 및 예매 관련 정보',
];

export default function TicketSalesPage() {
  return (
    <main className="ticket-sales-page">
      <section className="ticket-sales-hero">
        <div className="ticket-sales-container">
          <p className="ticket-sales-eyebrow">TICKET SALES GUIDE</p>
          <h1>
            더 많은 관객과 만나는 시작,
            <br />
            TicketON
          </h1>
          <p className="ticket-sales-hero-description">
            공연 정보를 등록하고 예매 정보를 관리하기 위한
            <br className="ticket-sales-desktop-break" />
            기본 절차를 확인해 보세요.
          </p>
          <span className="ticket-sales-status">
            교육용 프로젝트 · 실제 입점 신청은 지원하지 않습니다.
          </span>
        </div>
      </section>

      <section className="ticket-sales-section">
        <div className="ticket-sales-container">
          <p className="ticket-sales-section-label">HOW IT WORKS</p>
          <h2>판매 진행 절차</h2>
          <p className="ticket-sales-description">
            실제 서비스 운영 시 적용할 수 있는 일반적인 공연 등록 및 관리 절차입니다.
          </p>

          <div className="ticket-sales-steps">
            {salesSteps.map((step) => (
              <article className="ticket-sales-step" key={step.number}>
                <span className="ticket-sales-step-number">
                  {step.number}
                </span>
                <h3>{step.title}</h3>
                <p>{step.description}</p>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className="ticket-sales-requirements-section">
        <div className="ticket-sales-container ticket-sales-requirements">
          <div className="ticket-sales-requirements-heading">
            <p className="ticket-sales-section-label">PREPARATION</p>
            <h2>공연 등록 전 확인사항</h2>
            <p className="ticket-sales-description">
              공연 정보를 정확하게 제공할 수 있도록 아래 항목을 미리 확인해 주세요.
            </p>
          </div>

          <ul className="ticket-sales-checklist">
            {requiredItems.map((item) => (
              <li key={item}>
                <span className="ticket-sales-check-icon" aria-hidden="true">
                  ✓
                </span>
                {item}
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="ticket-sales-notice-section">
        <div className="ticket-sales-container">
          <h2>서비스 이용 안내</h2>
          <p>
            TicketON은 교육 목적으로 제작된 프로젝트입니다.
            현재 실제 판매자 입점, 계약 체결, 티켓 판매 및 정산 신청을
            제공하지 않습니다. 위 절차는 서비스 화면 구성을 위한 일반적인
            안내이며 실제 운영 절차를 의미하지 않습니다.
          </p>
          <Link to="/" className="ticket-sales-home-link">
            TicketON 홈으로
            <span aria-hidden="true">→</span>
          </Link>
        </div>
      </section>
    </main>
  );
}
