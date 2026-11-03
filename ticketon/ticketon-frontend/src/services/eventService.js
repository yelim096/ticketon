import { api } from '../api/api';

// 회원 이벤트 목록
// GET /api/events
export const getMemberEvents = async () => {
    const { data } = await api.get('/events');
    return data.data;
};

// 회원 이벤트 상세
// GET /api/events/{eventId}
export const getMemberEvent = async (eventId) => {
    const { data } = await api.get(`/events/${eventId}`);
    return data.data;
};

// 쿠폰 발급
// POST /api/coupons/{couponId}/issue
export const issueEventCoupon = async (couponId) => {
    const { data } = await api.post(`/coupons/${couponId}/issue`);
    return data.data;
};