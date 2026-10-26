
import React from 'react';
import './PrivacyPage.css';

export default function PrivacyPage() {
  return (
    <main className="privacy-page">
      <section className="privacy-hero">
        <div className="privacy-container">
          <p className="privacy-eyebrow">PRIVACY POLICY</p>
          <h1>개인정보 처리방침</h1>
          <p>
            TicketON은 개인정보 보호의 중요성을 인식하고,
            개인정보 처리에 관한 사항을 안내합니다.
          </p>
        </div>
      </section>

      <section className="privacy-content-section">
        <div className="privacy-container">
          <div className="privacy-notice">
            <strong>교육용 프로젝트 안내</strong>
            <p>
              본 페이지는 교육용 프로젝트를 위한 초안입니다.
              실제 서비스 적용 전에는 실제 개인정보 처리 현황과
              관련 법령을 확인하여 내용을 확정해야 합니다.
            </p>
          </div>

          <article className="privacy-article">
            <h2>1. 개인정보 처리 목적</h2>
            <p>
              서비스는 회원 관리, 로그인 및 본인 확인, 예매 관련 기능 제공,
              고객 문의 처리와 서비스 개선을 위해 필요한 개인정보를
              처리할 수 있습니다.
            </p>
            <p>
              실제 처리 목적은 현재 구현된 기능과 개인정보 처리 업무에
              따라 구체적으로 확정합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>2. 처리하는 개인정보 항목</h2>
            <p>
              회원가입, 로그인, 예매 및 문의 기능에서 실제로 수집하거나
              생성하는 항목을 기준으로 공개해야 합니다.
            </p>
            <ul>
              <li>회원가입 및 계정 관리에 필요한 정보</li>
              <li>예매 및 서비스 이용 과정에서 생성되는 정보</li>
              <li>문의 접수 및 답변 처리에 필요한 정보</li>
            </ul>
            <p>
              구체적인 항목은 실제 데이터베이스와 프론트엔드 입력 항목을
              확인한 후 확정해야 합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>3. 개인정보의 처리 및 보유 기간</h2>
            <p>
              개인정보는 처리 목적에 필요한 기간 동안 보유하며,
              목적 달성 또는 보유 기간 만료 등 해당 정보의 파기 사유가
              발생하면 관련 법령과 절차에 따라 처리합니다.
            </p>
            <p>
              법령에 따라 보존해야 하는 정보가 있다면 해당 정보의 항목과
              법적 근거, 보존 기간을 별도로 명시해야 합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>4. 개인정보의 제3자 제공</h2>
            <p>
              개인정보를 제3자에게 제공하는 경우에는 실제 제공 대상,
              제공 목적, 제공 항목 및 법적 근거를 확인하여 안내합니다.
            </p>
            <p>
              제3자 제공이 없다면 실제 처리 현황을 확인한 뒤
              해당 사실을 명확히 기재합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>5. 개인정보 처리 업무의 위탁</h2>
            <p>
              외부 업체에 개인정보 처리 업무를 위탁하는 경우에는
              위탁 업무의 내용과 수탁자를 안내해야 합니다.
            </p>
            <p>
              실제 위탁 여부와 대상 업체는 서비스 운영 현황에 따라
              확정합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>6. 개인정보의 파기</h2>
            <p>
              개인정보의 보유 기간이 끝나거나 처리 목적이 달성되어
              개인정보가 더 이상 필요하지 않게 되면 관련 법령과 내부
              절차에 따라 파기합니다.
            </p>
            <p>
              전자 파일과 종이 문서 등 실제 보관 형태에 맞는 파기 절차를
              마련해야 합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>7. 정보주체의 권리와 행사 방법</h2>
            <p>
              정보주체는 관련 법령에 따라 자신의 개인정보에 대한 열람,
              정정, 삭제 및 처리 정지 등을 요청할 수 있습니다.
            </p>
            <p>
              요청 방법과 담당 부서는 실제 서비스의 회원 정보 관리 기능과
              개인정보 보호 담당 체계에 맞춰 안내해야 합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>8. 개인정보의 안전성 확보 조치</h2>
            <p>
              개인정보의 안전한 처리를 위해 접근 권한 관리, 인증 정보 보호,
              접근 통제 및 필요한 기술적·관리적 보호 조치를 마련해야 합니다.
            </p>
            <p>
              실제로 적용한 조치만 개인정보 처리방침에 기재해야 합니다.
            </p>
          </article>

          <article className="privacy-article">
            <h2>9. 개인정보 보호 담당 안내</h2>
            <p>
              실제 서비스 운영 시 개인정보 보호 관련 문의를 접수할 담당자
              또는 담당 부서와 연락처를 명시해야 합니다.
            </p>
            <p>
              교육용 프로젝트에서는 담당자와 연락처를 임의로 만들어
              기재하지 않습니다.
            </p>
          </article>

          <div className="privacy-footer-note">
            <span>시행일</span>
            <strong>실제 서비스 적용 전 확정 필요</strong>
          </div>
        </div>
      </section>
    </main>
  );
}
