export const endpoints = { auth: '/auth', members: '/members', performances: '/performances', schedules: '/schedules', seats: '/seats', bookings: '/bookings', payments: '/payments', tickets: '/tickets', admin: '/admin' };

/*
인증·회원 API 주소 (services/authService.js · services/memberService.js 에서 사용)
id 가 들어가는 주소는 함수로 만든다: memberPaths.adminMember(3) → "/admin/members/3"
*/
const enc = (value) => encodeURIComponent(value);

export const authPaths = {
  csrf: '/auth/csrf',
  login: '/auth/login',
  adminLogin: '/auth/admin/login',
  logout: '/auth/logout',
  refresh: '/auth/refresh',
  signup: '/auth/signup',
  captcha: '/auth/captcha',
  idAvailability: '/auth/id/availability',
  passwordReset: '/auth/password/reset',
  verification: (purpose) => `/auth/verifications/${purpose}`,   // signup | password-reset | email-change | phone-change
  verificationConfirm: '/auth/verifications/confirm',
};

export const memberPaths = {
  me: '/members/me',
  myPassword: '/members/me/password',
  myPasswordVerify: '/members/me/password/verify',
  myWithdrawal: '/members/me/withdrawal',
  myPreferences: '/members/me/preferences',
  myPoints: '/members/me/points',
  myBookings: '/members/me/bookings',
  myBooking: (bookingId) => `/members/me/bookings/${enc(bookingId)}`,
  myBookingSeats: (bookingId) => `/members/me/bookings/${enc(bookingId)}/seats`,
  // 마이페이지에서 함께 쓰는 예매 API
  bookings: '/bookings',
  booking: (bookingId) => `/bookings/${enc(bookingId)}`,
  bookingCancel: (bookingId) => `/bookings/${enc(bookingId)}/cancel`,
  // 관리자 회원 관리
  adminMembers: '/admin/members',
  adminMember: (memberId) => `/admin/members/${enc(memberId)}`,
  adminMemberTokens: (memberId) => `/admin/members/${enc(memberId)}/tokens`,
  adminMemberWithdrawal: (memberId) => `/admin/members/${enc(memberId)}/withdrawal`,
  adminMemberPurge: (memberId) => `/admin/members/${enc(memberId)}/purge`,
};
