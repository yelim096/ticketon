import { api } from '../api/api';

// 권종 확정 후 결제 대기 예매 생성 (items: [{ scheduleSeatId, ticketType }])
export const createBooking = (items) => api.post('/bookings', { items });

export const cancelPendingBySeats = (scheduleSeatIds) =>
  api.post('/bookings/pending/cancel', { scheduleSeatIds });
