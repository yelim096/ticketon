import { request } from '../api/axiosInstance';
import axiosInstance from "../api/axiosInstance";

// 보안문자 발급
export const getSeatCaptcha = () =>
  axiosInstance.get("/seats/captcha");

// 보안문자 정답 검증
export const verifySeatCaptcha = (captchaId, answer) =>
  axiosInstance.post("/seats/captcha/verify", {
    captchaId,
    answer,
  });

export const getSeats = (scheduleId) => request(`/schedules/${scheduleId}/seats`);
