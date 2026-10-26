 import { api } from '../api/api';

//==== FAQ관리 ====
//전체목록(숨김포함)
export const getAdminFaqs = async () => {
    const { data } = await api.get('/admin/faqs');
    return data.data;
};

//등록
export const createFaq = async (faq) => {
    const { data } = await api.post('/admin/faqs', faq);
    return data.data;
};

//수정
export const updateFaq = async (id, faq) => {
    await api.put(`/admin/faqs/${id}`, faq);
};

// 숨김처리
export const hideFaq = async(id) => {
    await api.patch(`/admin/faqs/${id}/hide`);
};

//다시 노출
export const showFaq = async(id) => {
    await api.patch(`/admin/faqs/${id}/show`);
};

// ==== 1:1 문의 관리 ====
export const getAdminInquiries = async ({ status = '', q = '', page = 0, size = 10 } = {}) => {
  const params = { page, size };
  if (status) params.status = status;
  if (q) params.q = q;   // 제목·내용·아이디·닉네임·이메일 검색 (비우면 전체)
  const { data } = await api.get('/admin/inquiries', { params });
  return data.data; // { content: [...], page: { size, number, totalElements, totalPages } }
};

// 답변 등록 및 수정
export const answerInquiry = async(id, answer) => {
    await api.put(`/admin/inquiries/${id}/answer`, { answer });
}

//==== 대시보드 ====
// 대시보드 요약
export const getDashboard = async () => {
  const { data } = await api.get('/admin/dashboard');
  return data.data;
};

// ==== 매출 통계 ====
// 기간(결제일)·단위(DAY/MONTH)별 매출 요약·추이·공연 순위·비중
export const getSalesStats = async ({ from = '', to = '', unit = 'DAY', top = 5 } = {}) => {
  const params = { unit, top };
  if (from) params.from = from;
  if (to) params.to = to;
  const { data } = await api.get('/admin/stats/sales', { params });
  return data.data;
};

// ===== 공연 관리 =====
// 공연 목록 (장르·상태·공연명·기간 검색)

export const getAdminPerformances = async ({ genre = '', state = '', q = '', from = '', to = '', page = 0, size = 10 } = {}) => {
  const params = { genre, state, q, page, size };
  // 날짜는 고른 경우에만 보낸다 (빈 문자열을 보내면 서버에서 날짜 변환 오류)
  if (from) params.from = from;
  if (to) params.to = to;
  const { data } = await api.get('/admin/performances', { params });
  return data.data; // { content: [...], page: { ... } }
};
// 공연 상세 
export const getAdminPerformance = async (id) => {
  const { data } = await api.get(`/admin/performances/${id}`);
  return data.data;
};

// ===== 회차 관리 =====
// 공연의 회차 목록
export const getAdminSchedules = async (performanceId) => {
  const { data } = await api.get(`/admin/performances/${performanceId}/schedules`);
  return data.data; // [ { scheduleId, startAt, endAt, bookingOpenAt, bookingCloseAt, status, ... } ]
};

// 회차 등록
export const createSchedule = async (performanceId, schedule) => {
  const { data } = await api.post(`/admin/performances/${performanceId}/schedules`, schedule);
  return data.data;
};

// 회차 시간 수정
export const updateSchedule = async (scheduleId, schedule) => {
  const { data } = await api.put(`/admin/schedules/${scheduleId}`, schedule);
  return data.data;
};

// 회차 취소
export const cancelSchedule = async (scheduleId) => {
  const { data } = await api.patch(`/admin/schedules/${scheduleId}/cancel`);
  return data.data;
};

// ===== 예매 관리 =====
// 예매 목록 (기간·예매 상태·결제 상태·검색어). 값이 비어 있는 조건은 보내지 않는다
export const getAdminBookings = async ({ from = '', to = '', status = '', paymentStatus = '', q = '', page = 0, size = 10 } = {}) => {
  const params = { q, page, size };
  if (from) params.from = from;
  if (to) params.to = to;
  if (status) params.status = status;
  if (paymentStatus) params.paymentStatus = paymentStatus;
  const { data } = await api.get('/admin/bookings', { params });
  return data.data; // { content: [...], page: { ... } }
};

// 예매 상세
export const getAdminBooking = async (bookingId) => {
  const { data } = await api.get(`/admin/bookings/${bookingId}`);
  return data.data;
};

// 공연장 목록 (공연 등록 select)
export const getAdminVenues = async () => {
  const { data } = await api.get('/admin/venues');
  return data.data; // [{ venueId, name, area }]
};

// 공연 등록 → 새 공연 ID (예: 'TO000001')
export const createAdminPerformance = async (performance) => {
  const { data } = await api.post('/admin/performances', performance);
  return data.data;
};


// ==== 공지사항 관리 ====
// 목록 (숨김 포함). status: ACTIVE|HIDDEN (비우면 전체), q: 제목·내용 검색
export const getAdminNotices = async ({ status = '', q = '', page = 0, size = 10 } = {}) => {
  const params = { page, size };
  if (status) params.status = status;
  if (q) params.q = q;
  const { data } = await api.get('/admin/notices', { params });
  return data.data; // { content: [...], page: { size, number, totalElements, totalPages } }
};

// 등록 → 새 공지 ID
export const createNotice = async (notice) => {
  const { data } = await api.post('/admin/notices', notice);
  return data.data;
};

// 수정
export const updateNotice = async (id, notice) => {
  await api.put(`/admin/notices/${id}`, notice);
};

// 숨김 / 다시 노출
export const hideNotice = async (id) => {
  await api.patch(`/admin/notices/${id}/hide`);
};

export const showNotice = async (id) => {
  await api.patch(`/admin/notices/${id}/show`);
};