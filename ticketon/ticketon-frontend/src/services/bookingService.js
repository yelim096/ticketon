import { api } from '../api/api';

// 내 예매 목록 조회
export const getBookings = () => api.get('/bookings');

// 임시 선점한 좌석으로 결제 대기(PENDING) 예매 생성
export const createBooking = (scheduleSeatIds) =>
  api.post('/bookings', { scheduleSeatIds });
