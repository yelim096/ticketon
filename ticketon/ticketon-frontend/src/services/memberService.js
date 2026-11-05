import { api } from "../api/api";
import { memberPaths } from "../api/endpoints";

/*
회원 API (내 정보·비밀번호·탈퇴·선호 장르·포인트·마이페이지 예매, 관리자 회원 관리)
반환값은 axios 응답 그대로다 → 화면에서 const { data } = await getMyInfo(); data.data 로 꺼낸다.
*/

// ===== 내 정보 =====
export const getMyInfo = () => api.get(memberPaths.me);

// { name, email, phone, zipCode, address, addressDetail, marketingAgreed } — 빈 값은 삭제
export const updateMyInfo = (body) => api.patch(memberPaths.me, body);

// { currentPassword, newPassword } → 다른 기기는 로그아웃
export const changePassword = (body) => api.patch(memberPaths.myPassword, body);

// 비밀번호 다시 확인 (회원정보 수정 화면에 들어가기 전) — 틀리면 400 PASSWORD_MISMATCH
export const verifyMyPassword = (password) => api.post(memberPaths.myPasswordVerify, { password });

// 탈퇴 (현재 비밀번호 확인)
export const withdraw = (password) => api.post(memberPaths.myWithdrawal, { password });

// ===== 선호 장르 =====
export const getMyPreferences = () => api.get(memberPaths.myPreferences);

// categories: ["MUSICAL", "CONCERT", ...]
export const saveMyPreferences = (categories) =>
    api.put(memberPaths.myPreferences, categories.map((category) => ({ category })));

// ===== 포인트 =====
// params: { page, size, from(선택, 'YYYY-MM-DD') }
export const getMyPoints = (params) => api.get(memberPaths.myPoints, { params });

// ===== 마이페이지 예매 =====
// 공연 정보가 붙은 예매 목록 (마이페이지 API)
export const getMyBookings = () => api.get(memberPaths.myBookings);
export const getMyBookingSummary = (bookingId) => api.get(memberPaths.myBooking(bookingId));
export const getMyBookingSeats = (bookingId) => api.get(memberPaths.myBookingSeats(bookingId));

// 예매 API (마이페이지 API 를 못 쓸 때의 목록, 예매 상세·취소)
export const getBookings = () => api.get(memberPaths.bookings);
export const getBooking = (bookingId) => api.get(memberPaths.booking(bookingId));
export const cancelBooking = (bookingId, reason) =>
    api.post(memberPaths.bookingCancel(bookingId), { reason: reason || null });

// ===== 관리자 회원 관리 =====
// params: { q, status, page, size }
export const searchMembers = (params) => api.get(memberPaths.adminMembers, { params });
export const getMember = (memberId) => api.get(memberPaths.adminMember(memberId));

// { role, status } (이름은 관리자가 바꿀 수 없음) → 권한·상태가 바뀌면 그 회원은 강제 로그아웃
export const updateMember = (memberId, body) => api.put(memberPaths.adminMember(memberId), body);

// 로그인 기기 목록 / 모든 기기 강제 로그아웃
export const getMemberTokens = (memberId) => api.get(memberPaths.adminMemberTokens(memberId));
export const revokeMemberTokens = (memberId) => api.delete(memberPaths.adminMemberTokens(memberId));

// 강제 탈퇴 / 탈퇴 회원 개인정보 즉시 파기
export const withdrawMember = (memberId) => api.post(memberPaths.adminMemberWithdrawal(memberId));
export const purgeMember = (memberId) => api.post(memberPaths.adminMemberPurge(memberId));
