import { useState } from "react";
import "./Seat.css";

const mockSeats = Array.from({ length: 80 }, (_, index) => {
  const row = Math.floor(index / 10);
  const seatNumber = (index % 10) + 1;

  return {
    id: index + 1,
    section: String.fromCharCode(65 + row),
    rowLabel: String(row + 1),
    seatNumber: String(seatNumber),
    grade: row < 2 ? "VIP" : row < 6 ? "R" : "S",
    price: row < 2 ? 80000 : row < 6 ? 60000 : 40000,
    status: index === 13 || index === 34 ? "BOOKED" : "AVAILABLE",
  };
});

const formatMoney = (amount) => `${amount.toLocaleString("ko-KR")}원`;

function getSeatClassName(seat, selected) {
  const classes = ["to-seat__item", `to-seat__item--${seat.grade.toLowerCase()}`];

  if (seat.status === "AVAILABLE") classes.push("is-available");
  if (seat.status === "BOOKED") classes.push("is-booked");
  if (selected) classes.push("is-selected");

  return classes.join(" ");
}

export default function SeatSelect() {
  const [selectedSeats, setSelectedSeats] = useState([]);
  const [captchaOpen, setCaptchaOpen] = useState(true);
  const [captchaInput, setCaptchaInput] = useState("");

  const totalPrice = selectedSeats.reduce((total, seat) => total + seat.price, 0);

  function toggleSeat(seat) {
    if (captchaOpen || seat.status !== "AVAILABLE") return;

    setSelectedSeats((current) => {
      const alreadySelected = current.some((item) => item.id === seat.id);

      if (alreadySelected) {
        return current.filter((item) => item.id !== seat.id);
      }

      if (current.length >= 4) {
        window.alert("좌석은 최대 4석까지 선택할 수 있습니다.");
        return current;
      }

      return [...current, seat];
    });
  }

  function resetSeats() {
    setSelectedSeats([]);
  }

  function continueBooking() {
    if (selectedSeats.length === 0) {
      window.alert("좌석을 먼저 선택해 주세요.");
      return;
    }

    // TODO: 결제 단계 진입 시 실제 좌석 HOLD API를 연결합니다.
    console.log("선택 좌석 목업:", selectedSeats);
    window.alert("현재는 화면 목업입니다. API 연결 후 다음 단계로 이동합니다.");
  }

  function submitCaptcha() {
    if (captchaInput.trim().length !== 6) return;

    // 현재는 UI 확인용입니다. 실제 보안문자 검증 API와 연결해야 합니다.
    setCaptchaOpen(false);
  }

  return (
    <div className="to-seat-page">
      <header className="to-header to-booking__header">
        <a className="to-header__brand" href="/" aria-label="ticketOn 홈">
          ticket<span>On</span>
        </a>

        <nav className="to-booking__stepper" aria-label="예매 진행 단계">
          <span className="to-booking__step">1 관람일·회차</span>
          <span className="to-booking__step is-active">2 좌석 선택</span>
          <span className="to-booking__step">3 예매 확인·결제</span>
          <span className="to-booking__step">4 예매 완료</span>
        </nav>
      </header>

      <main className="to-seat__container">
        <section className="to-seat__layout" aria-labelledby="to-seat-title">
          <div className="to-seat__heading">
            <h1 id="to-seat-title" className="to-seat__title">좌석 선택</h1>

            <div className="to-seat__legend" aria-label="좌석 상태 범례">
              <span><i className="to-seat__legend-mark is-available" /> 선택 가능</span>
              <span><i className="to-seat__legend-mark is-selected" /> 내가 선택</span>
              <span><i className="to-seat__legend-mark is-booked" /> 판매 완료</span>
            </div>
          </div>

          <div className="to-seat__stage">STAGE</div>

          <div className="to-seat__map">
            {Array.from({ length: 8 }, (_, rowIndex) => {
              const section = String.fromCharCode(65 + rowIndex);
              const rowSeats = mockSeats.filter((seat) => seat.section === section);

              return (
                <div className="to-seat__row" key={section}>
                  <span className="to-seat__grade">
                    {rowIndex < 2 ? "VIP" : rowIndex < 6 ? "R" : "S"}
                  </span>
                  <span className="to-seat__row-label">{section}</span>

                  <div className="to-seat__row-items">
                    {rowSeats.map((seat) => {
                      const isSelected = selectedSeats.some((item) => item.id === seat.id);

                      return (
                        <button
                          key={seat.id}
                          type="button"
                          className={getSeatClassName(seat, isSelected)}
                          aria-label={`${seat.section}열 ${seat.seatNumber}번, ${formatMoney(seat.price)}`}
                          aria-pressed={isSelected}
                          title={`${seat.section}열 ${seat.seatNumber}번 · ${formatMoney(seat.price)}`}
                          disabled={seat.status !== "AVAILABLE" || captchaOpen}
                          onClick={() => toggleSeat(seat)}
                        />
                      );
                    })}
                  </div>
                </div>
              );
            })}
          </div>

          <p className="to-seat__help">
            좌석을 클릭해 선택하세요. 최대 4석까지 선택할 수 있습니다.
          </p>
        </section>

        <aside className="to-booking__summary" aria-label="예매 요약">
          <div className="to-booking__performance">
            <div className="to-booking__poster-placeholder" aria-hidden="true" />
            <div className="to-booking__performance-info">
              <strong>[공연명]</strong>
              <p>YYYY.MM.DD(요일) HH:mm</p>
              <p>[공연장]</p>
            </div>
          </div>

          <div className="to-seat__hold-timer">
            <span>좌석 선택 남은 시간</span>
            <strong>08:00</strong>
          </div>

          <h2 className="to-booking__summary-title">
            선택한 좌석 ({selectedSeats.length})
          </h2>

          <div className="to-booking__seat-list">
            {selectedSeats.length === 0 ? (
              <p className="to-booking__empty">선택한 좌석이 없습니다.</p>
            ) : (
              selectedSeats.map((seat) => (
                <div className="to-booking__seat-item" key={seat.id}>
                  <span>{seat.section}열 {seat.seatNumber}번</span>
                  <strong>{formatMoney(seat.price)}</strong>
                </div>
              ))
            )}
          </div>

          <div className="to-booking__final-price">
            <span>합계</span>
            <strong>{formatMoney(totalPrice)}</strong>
          </div>

          <div className="to-booking__actions">
            <button className="to-button to-button--secondary" type="button" onClick={resetSeats}>
              선택 초기화
            </button>
            <button className="to-button to-button--primary" type="button" onClick={continueBooking}>
              다음 단계
            </button>
          </div>

          <p className="to-booking__notice">
            현재 목업 화면입니다. 실제 좌석 임시 홀드는 결제 단계 진입 시 API와 연결합니다.
          </p>
        </aside>
      </main>

      {captchaOpen && (
        <div className="to-modal__overlay">
          <section
            className="to-auth__captcha-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="to-auth-captcha-title"
          >
            <h2 id="to-auth-captcha-title" className="to-auth__captcha-title">
              보안문자 입력
            </h2>
            <p className="to-auth__captcha-description">
              부정 예매 방지를 위해 보안문자를 정확히 입력해 주세요.
              입력 후 좌석을 선택할 수 있습니다.
            </p>

            <div className="to-auth__captcha-tools">
              <div className="to-auth__captcha-image">
                CAPTCHA 이미지 (영문 6자리)
              </div>
              <button
                type="button"
                className="to-auth__captcha-refresh"
                aria-label="보안문자 새로고침"
                onClick={() => setCaptchaInput("")}
              >
                ↻
              </button>
            </div>

            <label className="to-auth__captcha-label" htmlFor="to-auth-captcha-input">
              보안문자
            </label>
            <input
              id="to-auth-captcha-input"
              className="to-auth__captcha-input"
              value={captchaInput}
              onChange={(event) => setCaptchaInput(event.target.value)}
              placeholder="대소문자 구분 없이 입력"
              maxLength={6}
              autoComplete="off"
            />

            <p className="to-auth__captcha-hint">
              현재는 UI 목업이며 실제 보안문자 검증은 아직 연결되지 않았습니다.
            </p>

            <div className="to-auth__captcha-actions">
              <button
                type="button"
                className="to-button to-button--secondary"
                onClick={() => {
                  setCaptchaInput("");
                  setSelectedSeats([]);
                }}
              >
                다시 입력
              </button>
              <button
                type="button"
                className="to-button to-button--primary"
                disabled={captchaInput.trim().length !== 6}
                onClick={submitCaptcha}
              >
                입력 완료
              </button>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
