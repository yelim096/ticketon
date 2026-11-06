import { api } from './api';

/*
공통 axios(api.js)를 사용한다. → withCredentials(쿠키) + CSRF 토큰 + 401 자동 refresh 가 적용된다.
백엔드 응답이 공통 형식 { success, code, message, data } 이면 data 를 꺼내고,
아직 감싸지 않은 응답(PaymentResponse 그대로)이면 그대로 쓴다. → 화면 코드는 항상 { data } 로 받는다.
(목업 데이터 mock/mockData.js 는 삭제됨 — 항상 백엔드에 요청한다)
*/
const unwrap = (res) => ({
  ...res,
  data: res.data && typeof res.data === 'object' && 'success' in res.data ? res.data.data : res.data,
});

// 결제 준비 (주문번호·결제 금액 발급)
export const createPayment = (body) => api.post('/payments', body).then(unwrap);

// 결제 승인(결과 처리)
export const confirmPayment = (paymentId, body) =>
  api.post(`/payments/${paymentId}/confirm`, body).then(unwrap);

// 결제 한 건 조회
export const fetchPayment = (paymentId) => api.get(`/payments/${paymentId}`).then(unwrap);

// 결제 요약(예매 정보 + 결제 금액)
export const fetchPaymentSummary = (bookingId) =>
  api.get('/payments/summary', { params: { bookingId } }).then(unwrap);
