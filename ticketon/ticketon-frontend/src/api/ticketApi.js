import { api } from './api';

// 공통 응답 { success, data } 이면 data 를 꺼내고, 아니면 그대로 쓴다. (paymentApi.js 와 동일)
const unwrap = (res) => ({
  ...res,
  data: res.data && typeof res.data === 'object' && 'success' in res.data ? res.data.data : res.data,
});

export const fetchMyTickets = (params) => api.get('/tickets', { params }).then(unwrap);

export const fetchTicket = (ticketId) => api.get(`/tickets/${ticketId}`).then(unwrap);
