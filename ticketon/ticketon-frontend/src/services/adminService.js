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
  if (q) params.q = q;   // 제목·내용·아이디·이름·이메일 검색 (비우면 전체)
  const { data } = await api.get('/admin/inquiries', { params });
  return data.data; // { content: [...], page: { size, number, totalElements, totalPages } }
};

// 답변 등록 및 수정
export const answerInquiry = async(id, answer) => {
    await api.put(`/admin/inquiries/${id}/answer`, { answer });
}

// 문의 1건 상세 (대시보드 "최근 문의"에서 바로 열 때)
export const getAdminInquiry = async (id) => {
  const { data } = await api.get(`/admin/inquiries/${id}`);
  return data.data;
};

//==== 대시보드 ====
// 대시보드 요약
export const getDashboard = async () => {
  const { data } = await api.get('/admin/dashboard');
  return data.data;
};

// 대시보드 "오늘 운영" → { pendingPaymentCount, refundRemainingCount, noSeatScheduleCount,
//   schedules: [{ scheduleId, performanceId, performanceTitle, venueName, startAt, endAt, totalSeats, bookedSeats,
//                 heldSeats, blockedSeats, availableSeats, issuedTickets, enteredTickets }],
//   attentionSchedules: [{ scheduleId, performanceId, performanceTitle, startAt, type, count }] }
export const getDashboardOperations = async () => {
  const { data } = await api.get('/admin/dashboard/operations');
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

// 회차 일괄 등록 (요일·시간 규칙). dryRun: true 면 미리보기만 (저장 안 함)
// → { dryRun, createdCount, skippedCount, created: [{ scheduleId, startAt, endAt, bookingOpenAt, bookingCloseAt }], skipped: [{ startAt, reason }] }
export const createSchedulesBulk = async (performanceId, request) => {
  const { data } = await api.post(`/admin/performances/${performanceId}/schedules/bulk`, request);
  return data.data;
};

// 회차 시간 수정
export const updateSchedule = async (scheduleId, schedule) => {
  const { data } = await api.put(`/admin/schedules/${scheduleId}`, schedule);
  return data.data;
};

// 회차 수정 폼용: 이 회차 좌석의 등급별 좌석 수 + 지금 가격 (getSeatPrices 와 같은 모양, autoPrice = 지금 가격)
export const getScheduleSeatPrices = async (scheduleId) => {
  const { data } = await api.get(`/admin/schedules/${scheduleId}/seat-prices`);
  return data.data;
};

// 회차 취소
export const cancelSchedule = async (scheduleId) => {
  const { data } = await api.patch(`/admin/schedules/${scheduleId}/cancel`);
  return data.data;
};

// 회차 취소 전 확인 → { scheduleId, status, confirmedCount, refundAmount, pendingCount, usedTicketBookings }
export const getScheduleCancelPreview = async (scheduleId) => {
  const { data } = await api.get(`/admin/schedules/${scheduleId}/cancel-preview`);
  return data.data;
};

// 회차 취소 + 일괄 환불: 예매마다 PG 환불을 차례로 요청해서 오래 걸릴 수 있음
// → 기본 10초 대신 이 요청만 5분까지 기다린다
export const cancelScheduleWithRefund = async (scheduleId, reason) => {
  const { data } = await api.post(
    `/admin/schedules/${scheduleId}/cancel-with-refund`,
    { reason },
    { timeout: 300000 },
  );
  return data.data;
};

// ===== 예매 관리 =====
// 예매 목록 (기간·예매 상태·결제 상태·검색어). 값이 비어 있는 조건은 보내지 않는다
// memberId: 회원 한 명의 예매만 (회원 상세 → 예매 내역)
export const getAdminBookings = async ({ from = '', to = '', status = '', paymentStatus = '', q = '', memberId = '', page = 0, size = 10 } = {}) => {
  const params = { q, page, size };
  if (memberId) params.memberId = memberId;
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

// 공연시설 안의 세부 공연장(홀) 목록 (공연 등록 두 번째 select)
export const getAdminVenuePlaces = async (venueId) => {
  const { data } = await api.get(`/admin/venues/${encodeURIComponent(venueId)}/places`);
  return data.data; // [{ placeId, name, seatCount }]
};

// 홀(세부 공연장)의 좌석 등급 + 좌석 수 → [{ grade, seatCount }] (좌석 정보 없는 홀이면 [])
export const getAdminPlaceGrades = async (placeId) => {
  const { data } = await api.get(`/admin/venues/places/${encodeURIComponent(placeId)}/grades`);
  return data.data;
};

// 공연 등록 → 새 공연 ID (예: 'TO000001')
export const createAdminPerformance = async (performance) => {
  const { data } = await api.post('/admin/performances', performance);
  return data.data;
};

// 회차 등록 폼용: 좌석 만들 홀 + 등급별 좌석 수 + 가격 안내에서 읽은 가격
// → { placeId, placeName, priceGuidance, totalSeats, grades: [{ grade, seatCount, autoPrice }] }  (좌석 정보 없는 공연장이면 placeId: null)
export const getSeatPrices = async (performanceId) => {
  const { data } = await api.get(`/admin/performances/${performanceId}/seat-prices`);
  return data.data;
};

// 공연 수정 (관리자가 등록한 TO... 공연만) → 수정된 공연 상세
export const updateAdminPerformance = async (id, performance) => {
  const { data } = await api.put(`/admin/performances/${id}`, performance);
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

// 공연 삭제 (관리자가 등록한 TO... 공연 + 예매 내역 없음) → { performanceId, deletedSchedules }
export const deleteAdminPerformance = async (id) => {
  const { data } = await api.delete(`/admin/performances/${id}`);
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

// 관리자 예매 취소·환불 → 바뀐 예매 상세를 그대로 돌려받음
// cancelFee 는 비우면 0원(전액 환불)
export const cancelAdminBooking = async (bookingId, { reason, cancelFee = 0 }) => {
  const { data } = await api.post(`/admin/bookings/${bookingId}/cancel`, { reason, cancelFee });
  return data.data;
};

// 환불 대기 정리 (예매 취소 + 결제 PAID) → 바뀐 예매 상세
//   pgRefund: true = 포트원에 환불 다시 요청 / false = 이미 직접 환불함 (상태만 REFUNDED)
export const resolveRefundPending = async (bookingId, { reason, pgRefund }) => {
  const { data } = await api.post(`/admin/bookings/${bookingId}/refund-resolve`, { reason, pgRefund });
  return data.data;
};

// ==== 회원 포인트 (회원 상세 화면의 포인트 카드) ====
// 현재 잔액 + 이력 → { memberId, pointBalance, histories: { content: [...], page: {...} } }
export const getAdminMemberPoints = async (memberId, { page = 0, size = 5 } = {}) => {
  const { data } = await api.get(`/admin/members/${memberId}/points`, { params: { page, size } });
  return data.data;
};

// 지급 / 회수 → 새로 생긴 이력 한 줄 { amount, balanceAfter, ... }
export const grantPoint = async (memberId, { amount, reason }) => {
  const { data } = await api.post(`/admin/members/${memberId}/points/grant`, { amount, reason });
  return data.data;
};

export const revokePoint = async (memberId, { amount, reason }) => {
  const { data } = await api.post(`/admin/members/${memberId}/points/revoke`, { amount, reason });
  return data.data;
};

// ==== 엑셀(CSV) 다운로드 ====
// 서버가 만든 CSV 파일을 받아서 브라우저 다운로드로 저장한다.
// 실패하면 서버는 JSON 오류를 보내는데, 파일로 받으려고 blob 으로 요청했으므로 다시 JSON 으로 바꿔서 errorText 가 읽을 수 있게 한다
const downloadCsv = async (url, params, fileName) => {
  try {
    const res = await api.get(url, { params, responseType: 'blob' });
    const href = URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = href;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(href);
  } catch (e) {
    if (e.response?.data instanceof Blob) {
      try {
        e.response.data = JSON.parse(await e.response.data.text());
      } catch {
        /* JSON 이 아니면 그대로 둔다 */
      }
    }
    throw e;
  }
};

// 파일 이름: 접두어_시작일_종료일.csv (기간이 없으면 접두어_오늘.csv) — 서버와 같은 규칙
const csvName = (prefix, from, to) => {
  if (from || to) return `${prefix}_${from || ''}_${to || ''}.csv`;
  const d = new Date();
  const today = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  return `${prefix}_${today}.csv`;
};

// 예매 목록 CSV — 목록 화면과 같은 검색 조건. memberLabel(아이디)이 있으면 파일 이름에 붙임
export const downloadBookingsCsv = async ({ from = '', to = '', status = '', paymentStatus = '', q = '', memberId = '', memberLabel = '' } = {}) => {
  const params = { q };
  if (memberId) params.memberId = memberId;
  if (from) params.from = from;
  if (to) params.to = to;
  if (status) params.status = status;
  if (paymentStatus) params.paymentStatus = paymentStatus;
  const tag = memberLabel.replace(/[^A-Za-z0-9_-]/g, '');   // 파일 이름에 못 쓰는 글자는 뺌
  const prefix = memberId ? `ticketon_bookings_${tag || memberId}` : 'ticketon_bookings';
  await downloadCsv('/admin/bookings/export', params, csvName(prefix, from, to));
};

// 매출 통계 CSV — 화면과 같은 기간·단위
export const downloadSalesCsv = async ({ from = '', to = '', unit = 'DAY' } = {}) => {
  const params = { unit };
  if (from) params.from = from;
  if (to) params.to = to;
  await downloadCsv('/admin/stats/sales/export', params, csvName('ticketon_sales', from, to));
};

// ==== 회원 상세 요약 ====
// → { memberId, totalBookings, confirmedBookings, cancelledBookings, netPaidAmount, lastBookingAt, inquiryCount, waitingInquiryCount }
export const getAdminMemberSummary = async (memberId) => {
  const { data } = await api.get(`/admin/members/${memberId}/summary`);
  return data.data;
};

// ==== 사이드바 알림 숫자 ====
// → { waitingInquiries, refundPending }
export const getAdminBadges = async () => {
  const { data } = await api.get('/admin/dashboard/badges');
  return data.data;
};

// 숫자가 바뀌는 작업(문의 답변 등) 뒤에 부르면 사이드바가 바로 다시 불러온다 (AdminLayout 이 이 이벤트를 듣고 있음)
export const ADMIN_BADGES_REFRESH = 'admin-badges:refresh';
export const refreshAdminBadges = () => window.dispatchEvent(new Event(ADMIN_BADGES_REFRESH));

// ==== 검표 (현장 입장 확인) ====
// QR 값 또는 티켓 번호로 조회 (입장 처리 X)
// → { ticketId, ticketNumber, ticketStatus, usedAt, bookingNumber, bookingStatus, memberLoginId, memberNickname,
//     performanceTitle, scheduleId, startAt, scheduleStatus, venueName, seatLabel, seatGrade, wheelchair, checkable, blockReason }
export const checkAdminTicket = async (code) => {
  const { data } = await api.get('/admin/tickets/check', { params: { code } });
  return data.data;
};

// 회차별 티켓 명단 (입장·미입장, 취소 제외) → [검표 조회와 같은 모양 { ticketId, seatLabel, memberNickname, ticketStatus, usedAt, checkable, ... }]
export const getScheduleTickets = async (scheduleId) => {
  const { data } = await api.get(`/admin/tickets/schedules/${scheduleId}`);
  return data.data;
};

// 입장 처리 → 처리 후 티켓 정보 (ticketStatus: 'USED', usedAt)
export const checkInAdminTicket = async (ticketId) => {
  const { data } = await api.post(`/admin/tickets/${ticketId}/check-in`);
  return data.data;
};

// 오늘 회차별 입장 현황 → [{ scheduleId, performanceTitle, venueName, startAt, enteredCount, issuedCount }]
export const getTodayEntries = async () => {
  const { data } = await api.get('/admin/tickets/today');
  return data.data;
};

// ===== 회차 좌석 현황 · 판매 중지 =====
// 좌석 현황 → { scheduleId, performanceId, performanceTitle, venueName, placeName, startAt, scheduleStatus, editable,
//               seats: [{ scheduleSeatId, floor, section, rowLabel, seatNumber, seatGrade, price, wheelchair,
//                         status, holdExpiresAt, posX, posY, bookingId }] }
export const getScheduleSeats = async (scheduleId) => {
  const { data } = await api.get(`/admin/schedules/${scheduleId}/seats`);
  return data.data;
};

// 판매 중지(AVAILABLE → BLOCKED, 사유 필수) → { requested, changed, skipped }
export const blockScheduleSeats = async (scheduleId, scheduleSeatIds, reason) => {
  const { data } = await api.post(`/admin/schedules/${scheduleId}/seats/block`, { scheduleSeatIds, reason });
  return data.data;
};

// 판매 재개(BLOCKED → AVAILABLE) → { requested, changed, skipped }
export const unblockScheduleSeats = async (scheduleId, scheduleSeatIds) => {
  const { data } = await api.post(`/admin/schedules/${scheduleId}/seats/unblock`, { scheduleSeatIds });
  return data.data;
};

// ==== 예매 보상 포인트 (예매 상세) ====
// 이 예매에 지급한 보상 이력 → [{ pointHistoryId, type, amount, balanceAfter, description, bookingId, createdAt }]
export const getBookingCompensations = async (bookingId) => {
  const { data } = await api.get(`/admin/bookings/${bookingId}/compensations`);
  return data.data;
};

// 보상 지급 → 저장된 이력 한 줄. 이미 보상한 예매면 409 COMPENSATION_ALREADY_GIVEN (additional: true 로 다시 보내면 추가 지급)
export const compensateBooking = async (bookingId, { amount, reason, additional = false }) => {
  const { data } = await api.post(`/admin/bookings/${bookingId}/compensations`, { amount, reason, additional });
  return data.data;
};

// ==== 의심 예매 모니터링 ====
// from·to 를 비우면 최근 7일 (최대 31일)
// → { from, to,
//     rules:   [{ type, label, threshold, description }],
//     members: [{ memberId, loginId, nickname, memberStatus, bookingCount, confirmedCount, memberCancelCount,
//                 expiredCount, maxBurstCount,
//                 lastBookingAt, reasons: ['MANY_BOOKINGS' | 'REPEAT_CANCEL' | 'BURST'] }] }
export const getSuspiciousMembers = async ({ from = '', to = '' } = {}) => {
  const params = {};
  if (from) params.from = from;
  if (to) params.to = to;
  const { data } = await api.get('/admin/monitoring/suspicious', { params });
  return data.data;
};


/*
 * 관리자 쿠폰 관리
 */

// 쿠폰 전체 조회
export const getAdminCoupons = async () => {
  const { data } = await api.get('/admin/coupons');
  return data.data;
};

// 쿠폰 상세 조회
export const getAdminCoupon = async (couponId) => {
  const { data } = await api.get(`/admin/coupons/${couponId}`);
  return data.data;
};

// 이벤트별 쿠폰 조회
export const getAdminCouponByEvent = async (eventId) => {
  const { data } = await api.get(`/admin/coupons/event/${eventId}`);
  return data.data;
};

// 쿠폰 등록
export const createAdminCoupon = async (couponData) => {
  const { data } = await api.post('/admin/coupons', couponData);
  return data.data;
};

// 쿠폰 수정
export const updateAdminCoupon = async (couponId, couponData) => {
  const { data } = await api.put(`/admin/coupons/${couponId}`, couponData);
  return data.data;
};

// 쿠폰 비활성화
export const deactivateAdminCoupon = async (couponId) => {
  const { data } = await api.patch(`/admin/coupons/${couponId}/deactivate`);
  return data.data;
};

// 관리자 직접 쿠폰 발급
export const issueAdminCoupon = async (couponId, memberInfo) => {
    const { data } = await api.post(
        `/admin/coupons/${couponId}/issue`,
        {
            loginId: memberInfo.loginId,
            nickname: memberInfo.nickname,
        }
    );

    return data.data;
};
// ==================== 이벤트 관리 ====================

export const getAdminEvents = async () => {
    const { data } = await api.get('/admin/events');
    return data.data;
};

export const getAdminEvent = async (eventId) => {
    const { data } = await api.get(`/admin/events/${eventId}`);
    return data.data;
};

export const createAdminEvent = async (eventData) => {
    const { data } = await api.post('/admin/events', eventData);
    return data.data;
};

export const updateAdminEvent = async (eventId, eventData) => {
    const { data } = await api.put(`/admin/events/${eventId}`, eventData);
    return data.data;
};

// 이벤트 이미지 업로드
export const uploadAdminEventImage = async (file) => {
    const formData = new FormData();
    formData.append('file', file);

    const { data } = await api.post('/admin/events/image', formData);

    return data.data.imageUrl;
};

// 이벤트 이미지 정리
export const deleteAdminEventImage = async (imageUrl) => {
    const { data } = await api.delete('/admin/events/image', {
        params: { imageUrl },
    });

    return data.data;
};

// 공연 이미지 파일 업로드
export const uploadAdminPerformanceImage = async (performanceId, imageType, file) => {
    const formData = new FormData();
    formData.append('file', file);

    const { data } = await api.post(
        `/admin/performances/${performanceId}/images`,
        formData,
        {
            params: { imageType }
        }
    );

    return data.data;
};

// 공연 외부 이미지 URL 등록
export const addAdminPerformanceImageUrl = async (performanceId, imageType, imageUrl) => {
    const { data } = await api.post(
        `/admin/performances/${performanceId}/images/url`,
        {
            imageType,
            imageUrl
        }
    );

    return data.data;
};

// 공연 이미지 목록 조회
export const getAdminPerformanceImages = async (performanceId, imageType) => {
    const { data } = await api.get(
        `/admin/performances/${performanceId}/images`,
        {
            params: { imageType }
        }
    );

    return data.data;
};

// 공연 이미지 삭제
export const deleteAdminPerformanceImage = async (performanceId, imageId) => {
    const { data } = await api.delete(
        `/admin/performances/${performanceId}/images/${imageId}`
    );

    return data.data;
};

// INTRO 이미지 순서 변경
export const updateAdminPerformanceImageOrder = async (
    performanceId,
    imageId,
    displayOrder
) => {
    const { data } = await api.put(
        `/admin/performances/${performanceId}/images/${imageId}/order`,
        { displayOrder }
    );

    return data.data;
};