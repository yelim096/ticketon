import { api } from './api';
import { mockSummary } from '../mock/mockData';

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';
const delay = (data, ms = 300) => new Promise((r) => setTimeout(() => r({ data }), ms));

/*
공통 axios(api.js)를 사용한다. → withCredentials(쿠키) + CSRF 토큰 + 401 자동 refresh 가 적용된다.
백엔드 응답이 공통 형식 { success, code, message, data } 이면 data 를 꺼내고,
아직 감싸지 않은 응답(PaymentResponse 그대로)이면 그대로 쓴다. → 화면 코드는 항상 { data } 로 받는다.
*/
const unwrap = (res) => ({
  ...res,
  data: res.data && typeof res.data === 'object' && 'success' in res.data ? res.data.data : res.data,
});

const readMockPayments = () => {
  try { return JSON.parse(sessionStorage.getItem('ticketon-mock-payments') || '{}'); }
  catch { return {}; }
};
const writeMockPayments = (payments) => sessionStorage.setItem('ticketon-mock-payments', JSON.stringify(payments));

// VITE_USE_MOCK=true일 때는 백엔드나 포트원에 요청하지 않고 브라우저 세션에만 저장한다.
export const createPayment = (body, amount) => {
  if (!USE_MOCK) return api.post('/payments', body).then(unwrap);
  const paymentId = `mock-${Date.now()}`;
  const payment = {
    paymentId,
    orderId: `TO-TEST-${Date.now()}`,
    amount: Math.max(0, Number(amount ?? mockSummary.totalAmount - mockSummary.discountAmount + mockSummary.bookingFee)),
    paymentMethod: body.paymentMethod,
    status: 'READY',
    isMock: true,
  };
  const payments = readMockPayments();
  payments[paymentId] = payment;
  writeMockPayments(payments);
  return delay(payment);
};

// 결제 승인(결과 처리)
export const confirmPayment = (paymentId, body) => {
  if (!USE_MOCK) {
    let resultData = api.post(`/payments/${paymentId}/confirm`, body).then(unwrap);
    console.log('resultData: ', resultData);
    return resultData;
  }
  const payments = readMockPayments();
  const payment = payments[paymentId];
  if (!payment) return Promise.reject(new Error('테스트 결제 정보를 찾을 수 없습니다.'));

  const paidPayment = { ...payment, status: 'PAID', paymentKey: body.paymentKey };
  payments[paymentId] = paidPayment;
  writeMockPayments(payments);

  const tickets = mockSummary.seats.map((seat, index) => ({
    ticketId: `${paymentId}-${index + 1}`,
    performanceTitle: mockSummary.performanceTitle,
    startAt: mockSummary.startAt,
    venueName: mockSummary.venueName,
    seatLabel: seat,
    seatGrade: seat.split(' ')[0],
    ticketNumber: `TO-TEST-${paymentId.slice(-8)}-${String(index + 1).padStart(2, '0')}`,
    qrToken: `ticketon-${paymentId}-${index + 1}`,
    status: 'ISSUED',
  }));
  const storedTickets = (() => {
    try { return JSON.parse(sessionStorage.getItem('ticketon-mock-tickets') || '[]'); }
    catch { return []; }
  })();
  sessionStorage.setItem('ticketon-mock-tickets', JSON.stringify([...tickets, ...storedTickets]));
  return delay(paidPayment);
};

export const fetchPayment = (paymentId) => {
  if (!USE_MOCK) return api.get(`/payments/${paymentId}`).then(unwrap);
  const payment = readMockPayments()[paymentId];
  return payment ? delay(payment) : Promise.reject(new Error('테스트 결제 정보를 찾을 수 없습니다.'));
};

// 결제 요약(예매 정보 + 결제 금액)
export const fetchPaymentSummary = (bookingId) =>
  USE_MOCK
    ? delay(mockSummary)
    : api.get('/payments/summary', { params: { bookingId } }).then(unwrap);
