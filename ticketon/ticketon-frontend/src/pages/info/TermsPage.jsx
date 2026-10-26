
import React from 'react';
import './TermsPage.css';

export default function TermsPage() {
  return (
    <main className="terms-page">
      <section className="terms-hero">
        <div className="terms-container">
          <p className="terms-eyebrow">TERMS OF SERVICE</p>
          <h1>이용약관</h1>
          <p>TicketON 서비스 이용에 관한 기본적인 사항을 안내합니다.</p>
        </div>
      </section>

      <section className="terms-content-section">
        <div className="terms-container">
          <div className="terms-notice">
            <strong>교육용 프로젝트 안내</strong>
            <p>
              본 페이지는 교육용 프로젝트의 화면 구현을 위한 예시입니다.
              실제 서비스에 적용하기 전 운영 정책과 법률 검토에 맞게
              약관 내용을 확정해야 합니다.
            </p>
          </div>

          <article className="terms-article">
            <h2>제1조 목적</h2>
            <p>
              이 약관은 TicketON 서비스의 이용과 관련하여 서비스 제공자와
              이용자 간의 기본적인 사항 및 권리와 의무를 정하는 것을
              목적으로 합니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제2조 용어의 정의</h2>
            <p>
              ① 서비스란 TicketON에서 제공하는 공연 정보 조회 및 예매 관련
              기능을 말합니다.
            </p>
            <p>
              ② 이용자란 서비스에 접속하여 이 약관에 따라 서비스를 이용하는
              회원 및 비회원을 말합니다.
            </p>
            <p>
              ③ 회원이란 서비스에 가입하고 계정을 부여받아 서비스를
              이용하는 사람을 말합니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제3조 약관의 게시와 변경</h2>
            <p>
              서비스 운영자는 관련 법령을 준수하는 범위에서 약관을 변경할 수
              있으며, 변경 시 적용 일자와 변경 내용을 서비스 내에 안내합니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제4조 서비스의 제공</h2>
            <p>서비스는 다음 기능을 제공하는 것을 목적으로 합니다.</p>
            <ul>
              <li>공연 및 문화 콘텐츠 정보 조회</li>
              <li>공연 회차 및 좌석 선택 기능</li>
              <li>회원 정보 및 예매 내역 관련 기능</li>
              <li>그 밖에 프로젝트에서 구현한 관련 기능</li>
            </ul>
          </article>

          <article className="terms-article">
            <h2>제5조 회원의 의무</h2>
            <p>
              이용자는 관련 법령과 서비스 내 안내 사항을 준수해야 하며,
              타인의 정보를 무단으로 사용하거나 서비스의 정상적인 운영을
              방해해서는 안 됩니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제6조 서비스 이용의 제한</h2>
            <p>
              서비스 운영자는 시스템 점검, 기술적 장애 또는 그 밖의 필요한
              사유가 있는 경우 서비스 제공을 일시적으로 제한할 수 있습니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제7조 프로젝트의 특성</h2>
            <p>
              TicketON은 교육용 프로젝트입니다. 실제 티켓 판매, 결제 승인
              또는 실물 티켓 발급을 보장하는 상용 서비스가 아닙니다.
            </p>
          </article>

          <article className="terms-article">
            <h2>제8조 책임의 범위</h2>
            <p>
              실제 서비스 운영에 적용되는 책임 범위와 분쟁 처리 절차는
              서비스의 운영 형태 및 관련 법령에 따라 별도로 검토하고
              확정해야 합니다.
            </p>
          </article>

          <div className="terms-footer-note">
            <span>시행일</span>
            <strong>실제 서비스 적용 전 확정 필요</strong>
          </div>
        </div>
      </section>
    </main>
  );
}
