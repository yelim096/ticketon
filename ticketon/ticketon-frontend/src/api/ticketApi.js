import { api } from './api';
import { mockTickets } from '../mock/mockData';

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';
const delay = (data, ms = 300) => new Promise((r) => setTimeout(() => r({ data }), ms));

// 공통 응답 { success, data } 이면 data 를 꺼내고, 아니면 그대로 쓴다. (paymentApi.js 와 동일)
const unwrap = (res) => ({
  ...res,
  data: res.data && typeof res.data === 'object' && 'success' in res.data ? res.data.data : res.data,
});

export const fetchMyTickets = (params) =>
  USE_MOCK
    ? delay([...(readMockTickets()), ...mockTickets])
    : api.get('/tickets', { params }).then(unwrap);

function readMockTickets() {
  try { return JSON.parse(sessionStorage.getItem('ticketon-mock-tickets') || '[]'); }
  catch { return []; }
}

export const fetchTicket = (ticketId) => {
  if (!USE_MOCK) return api.get(`/tickets/${ticketId}`).then(unwrap);
  const found = [...readMockTickets(), ...mockTickets].find((ticket) => String(ticket.ticketId) === String(ticketId));
  return found ? delay(found) : Promise.reject(new Error('not found'));
};
