import { useEffect, useState } from "react";
import { getSeatCaptcha, verifySeatCaptcha } from "../../services/seatService";


export default function SeatCaptcha({ open, onVerified, onClose }) {
  const [captcha, setCaptcha] = useState(null);
  const [answer, setAnswer] = useState("");
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  async function refreshCaptcha() {
    setLoading(true);
    setErrorMessage("");
    setAnswer("");

    try {
      const response = await getSeatCaptcha();
      const payload = response?.data?.data ?? response?.data;
      setCaptcha(payload);
    } catch (error) {
      setErrorMessage("보안문자를 불러오지 못했습니다. 다시 시도해 주세요.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (open) {
      refreshCaptcha();
    } else {
      setCaptcha(null);
      setAnswer("");
      setErrorMessage("");
    }
    // refreshCaptcha intentionally runs when the modal opens.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  async function handleSubmit(event) {
    event.preventDefault();

    if (!captcha?.captchaId || answer.trim().length !== 6 || loading) return;

    setLoading(true);
    setErrorMessage("");

    try {
      await verifySeatCaptcha({
        captchaId: captcha.captchaId,
        answer: answer.trim(),
      });
      onVerified?.();
    } catch (error) {
      setErrorMessage(
        error?.response?.data?.message ??
          "보안문자가 올바르지 않거나 만료되었습니다. 새로고침 후 다시 입력해 주세요."
      );
      // Wrong answers are consumed by the server, so issue a fresh challenge.
      await refreshCaptcha();
    } finally {
      setLoading(false);
    }
  }

  if (!open) return null;

  return (
    <div className="to-seat-captcha__backdrop" role="presentation">
      <section
        className="to-seat-captcha"
        role="dialog"
        aria-modal="true"
        aria-labelledby="to-seat-captcha__title"
      >
        <button
          type="button"
          className="to-seat-captcha__close"
          aria-label="보안문자 창 닫기"
          onClick={onClose}
        >
          ×
        </button>

        <div className="to-seat-captcha__brand" aria-label="ticketOn">
          ticket<span>On</span>
        </div>
        <h2 id="to-seat-captcha__title" className="to-seat-captcha__title">
          보안문자 입력
        </h2>
        <p className="to-seat-captcha__description">
          안전한 예매를 위해 이미지에 표시된 영문·숫자 6자리를 입력해 주세요.
        </p>

        <div className="to-seat-captcha__image-wrap">
          {captcha?.image ? (
            <img
              className="to-seat-captcha__image"
              src={captcha.image}
              alt="예매 보안문자"
            />
          ) : (
            <div className="to-seat-captcha__image to-seat-captcha__image--loading">
              {loading ? "보안문자 불러오는 중…" : "보안문자를 불러올 수 없습니다."}
            </div>
          )}
          <button
            type="button"
            className="to-seat-captcha__refresh"
            onClick={refreshCaptcha}
            disabled={loading}
            aria-label="새 보안문자 발급"
            title="새 보안문자"
          >
            ↻
          </button>
        </div>

        <form onSubmit={handleSubmit}>
          <label className="to-seat-captcha__label" htmlFor="to-seat-captcha__answer">
            보안문자
          </label>
          <input
            id="to-seat-captcha__answer"
            className="to-seat-captcha__input"
            value={answer}
            onChange={(event) =>
              setAnswer(event.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 6))
            }
            placeholder="영문·숫자 6자리 입력"
            autoComplete="off"
            autoCapitalize="characters"
            maxLength={6}
            required
            autoFocus
          />

          {errorMessage && (
            <p className="to-seat-captcha__error" role="alert">
              {errorMessage}
            </p>
          )}

          <p className="to-seat-captcha__expiry">
            보안문자는 발급 후 3분 동안 유효합니다.
          </p>

          <div className="to-seat-captcha__actions">
            <button
              type="button"
              className="to-seat-captcha__button to-seat-captcha__button--secondary"
              onClick={onClose}
            >
              취소
            </button>
            <button
              type="submit"
              className="to-seat-captcha__button to-seat-captcha__button--primary"
              disabled={loading || answer.trim().length !== 6 || !captcha?.captchaId}
            >
              {loading ? "확인 중…" : "확인"}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
