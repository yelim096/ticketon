import React from 'react';
import './CompanyPage.css';

export default function CompanyPage() {
    return (
        <main className="company-page">
            <section className="company-hero">
                {/* 좌우 은은한 극장 암전/레드 엣지 효과 */}
                <div className="curtain curtain-left"></div>
                <div className="curtain curtain-right"></div>
                
                <div className="company-container">
                    <p className="company-eyebrow">ABOUT TICKETON</p>
                    <h1>
                        공연을 만나는 순간,
                        <br />
                        TicketON
                    </h1>
                    <p className="company-hero-description">
                        다양한 공연과 문화 콘텐츠를 쉽고 편리하게 탐색하고,
                        <br className="company-desktop-break" />
                        원하는 공연을 만날 수 있도록 돕는 예매 서비스 프로젝트입니다.
                    </p>
                </div>
            </section>

            <section className="company-section">
                <div className="company-container">
                    <p className="company-section-label">OUR SERVICE</p>
                    <h2>TicketON을 소개합니다</h2>
                    <p className="company-description">
                        TicketON은 공연 정보를 확인하고 예매 과정을 경험할 수 있도록
                        제작한 교육용 웹 프로젝트입니다. 사용자가 공연을 탐색하고,
                        상세 정보를 확인하며, 좌석 선택부터 예매와 결제 흐름까지
                        경험할 수 있는 서비스를 목표로 합니다.
                    </p>

                    <div className="company-feature-grid">
                        <article className="company-feature">
                            <span className="company-feature-number">01</span>
                            <h3>공연 탐색</h3>
                            <p>
                                다양한 공연 정보를 확인하고 관심 있는 공연을 찾아볼 수 있습니다.
                            </p>
                        </article>

                        <article className="company-feature">
                            <span className="company-feature-number">02</span>
                            <h3>예매 과정</h3>
                            <p>
                                공연 회차와 좌석을 선택하는 예매 과정을 경험할 수 있습니다.
                            </p>
                        </article>

                        <article className="company-feature">
                            <span className="company-feature-number">03</span>
                            <h3>마이페이지</h3>
                            <p>
                                회원 정보와 예매 관련 기능을 확인할 수 있도록 구성했습니다.
                            </p>
                        </article>
                    </div>
                </div>
            </section>

            <section className="company-team-section">
                <div className="company-container">
                    <p className="company-section-label">OUR TEAM</p>
                    <h2>함께 만든 TicketON</h2>
                    <p className="company-description">
                        팀원들이 역할을 나누어 기획과 디자인, 프론트엔드 및 백엔드
                        기능을 구현한 협업 프로젝트입니다.
                    </p>

                    <div className="company-team-card">
                        <div>
                            <span>팀장</span>
                            <strong>곽예림</strong>
                        </div>
                        <div>
                            <span>부팀장</span>
                            <strong>박지민</strong>
                        </div>
                        <div>
                            <span>팀원</span>
                            <strong>연승혁</strong>
                        </div>
                        <div>
                            <span>팀원</span>
                            <strong>정연서</strong>
                        </div>
                        <div>
                            <span>팀원</span>
                            <strong>최현이</strong>
                        </div>
                    </div>
                </div>
            </section>

            <section className="company-notice-section">
                <div className="company-container">
                    <h2>교육용 프로젝트 안내</h2>
                    <p>
                        TicketON은 교육 목적으로 제작된 프로젝트이며,
                        실제 상용 예매 서비스가 아닙니다.
                        실제 티켓 구매 및 결제 서비스로 이용할 수 없습니다.
                    </p>
                </div>
            </section>
        </main>
    );
}