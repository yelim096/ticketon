import { api } from '../api/api';

// 권종 확정 후 결제 대기 예매 생성 (items: [{ scheduleSeatId, ticketType }])
export const createBooking = (items) => api.post('/bookings', { items });

export const cancelPendingBySeats = (scheduleSeatIds) =>
  api.post('/bookings/pending/cancel', { scheduleSeatIds });

// 같은 회차에 내 결제 대기 예매가 있으면 반환, 없으면 null
export const getMyPendingBooking = (scheduleId) =>
  api
    .get('/bookings/pending/me', { params: { scheduleId } })
    .then((res) => (res.status === 204 ? null : res.data));

// 예매 취소 (결제 대기 예매면 선점도 함께 풀림)
export const cancelBooking = (bookingId, reason) =>
  api.post(`/bookings/${bookingId}/cancel`, { reason });