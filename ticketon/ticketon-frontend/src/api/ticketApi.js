import { api } from './api';

// 공통 응답 { success, data } 이면 data 를 꺼내고, 아니면 그대로 쓴다. (paymentApi.js 와 동일)
// (목업 데이터 mock/mockData.js 는 삭제됨 — 항상 백엔드에 요청한다)
const unwrap = (res) => ({
  ...res,
  data: res.data && typeof res.data === 'object' && 'success' in res.data ? res.data.data : res.data,
});

// 내 티켓 목록
export const fetchMyTickets = (params) => api.get('/tickets', { params }).then(unwrap);

// 티켓 한 장 상세
export const fetchTicket = (ticketId) => api.get(`/tickets/${ticketId}`).then(unwrap);