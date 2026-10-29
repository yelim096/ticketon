import { api } from "../api/api";

// 좌석 보안문자 발급
export const getSeatCaptcha = () =>
  api.get("/seats/captcha");

// 좌석 보안문자 정답 검증
export const verifySeatCaptcha = (captchaId, answer) =>
  api.post("/seats/captcha/verify", {
    captchaId,
    answer,
  });

// 공연 회차별 좌석 조회
export const getSeats = (scheduleId) =>
  api.get(`/schedules/${scheduleId}/seats`);

// 선택한 좌석 임시 선점
export const holdSeats = (scheduleSeatIds) =>
  api.post("/seats/hold", {
    scheduleSeatIds,
  });

// 내가 임시 선점한 좌석 조회
export const getMySeatHolds = () =>
  api.get("/seats/hold/me");

// 내가 임시 선점한 좌석 해제
export const releaseSeats = (scheduleSeatIds) =>
  api.delete("/seats/hold", {
    data: { scheduleSeatIds },
  });

  // 좌석 보안문자 인증 상태 조회
export const getSeatCaptchaStatus = () =>
  api.get("/seats/captcha/status");