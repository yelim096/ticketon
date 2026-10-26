
import React from 'react';
import './YouthPolicyPage.css';

export default function YouthPolicyPage() {
  return (
    <main className="youth-policy-page">
      <section className="youth-policy-hero">
        <div className="youth-policy-container">
          <p className="youth-policy-eyebrow">YOUTH PROTECTION</p>
          <h1>청소년 보호정책</h1>
          <p>
            TicketON은 청소년이 안전하게 서비스를 이용할 수 있는
            환경을 지향합니다.
          </p>
        </div>
      </section>

      <section className="youth-policy-content-section">
        <div className="youth-policy-container">
          <div className="youth-policy-notice">
            <strong>교육용 프로젝트 안내</strong>
            <p>
              본 페이지는 교육용 프로젝트를 위한 안내 초안입니다.
              실제 서비스 운영 시에는 제공 콘텐츠, 연령 제한 기능,
              신고 처리 절차 및 관련 법령에 맞게 내용을 확정해야 합니다.
            </p>
          </div>

          <article className="youth-policy-article">
            <h2>1. 청소년 보호의 기본 원칙</h2>
            <p>
              TicketON은 청소년이 공연 및 문화 콘텐츠 정보를 이용하는 과정에서
              유해한 정보에 노출될 위험을 줄이고, 안전한 이용 환경을 조성하기
              위해 노력합니다.
            </p>
          </article>

          <article className="youth-policy-article">
            <h2>2. 유해 정보에 대한 대응</h2>
            <p>
              서비스에서 청소년에게 부적절할 수 있는 콘텐츠를 제공하는 경우,
              콘텐츠의 특성과 관련 법령에 따라 연령 정보 안내 및 필요한
              접근 제한 조치를 검토합니다.
            </p>
            <ul>
              <li>공연별 관람 연령 및 이용 안내 확인</li>
              <li>청소년에게 부적절한 정보에 대한 신고 접수</li>
              <li>신고된 콘텐츠에 대한 확인 및 필요한 조치</li>
            </ul>
          </article>

          <article className="youth-policy-article">
            <h2>3. 관람 연령 및 이용자 안내</h2>
            <p>
              공연의 관람 가능 연령은 각 공연의 상세 정보와 주최 측 안내를
              기준으로 확인해야 합니다. 이용자는 예매 전 관람 연령과
              관람 조건을 확인해야 합니다.
            </p>
            <p>
              연령 제한이 적용되는 콘텐츠가 있다면 실제 서비스에서
              해당 제한과 확인 절차를 명확히 안내해야 합니다.
            </p>
          </article>

          <article className="youth-policy-article">
            <h2>4. 신고 및 문의</h2>
            <p>
              서비스 이용 중 청소년 보호와 관련된 문제를 발견한 경우
              고객센터를 통해 문의하거나 신고할 수 있도록 안내합니다.
            </p>
            <p>
              신고 접수 방법과 처리 절차는 실제 운영 중인 고객센터 기능에
              맞춰 제공해야 합니다.
            </p>
          </article>

          <article className="youth-policy-article">
            <h2>5. 보호정책의 개선</h2>
            <p>
              서비스 운영 환경이나 관련 법령이 변경되는 경우 보호정책을
              검토하고 필요한 내용을 수정합니다. 정책 변경 시에는 이용자가
              변경 사항을 확인할 수 있도록 안내합니다.
            </p>
          </article>

          <div className="youth-policy-contact">
            <div>
              <span className="youth-policy-contact-label">관련 문의</span>
              <h2>안전한 서비스 이용을 위해</h2>
              <p>
                청소년 보호와 관련된 문의는 고객센터를 통해 확인해 주세요.
              </p>
            </div>
            <a href="/support/faq" className="youth-policy-contact-link">
              고객센터 바로가기
            </a>
          </div>

          <div className="youth-policy-footer-note">
            <span>시행일</span>
            <strong>실제 서비스 적용 전 확정 필요</strong>
          </div>
        </div>
      </section>
    </main>
  );
}
