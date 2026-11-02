/*
회원 정보 보관 정책 (백엔드 MemberLifecycleService · app.member.withdrawn-retention-days 와 같은 값)
- 탈퇴해도 회원정보는 1년간 보관한 뒤 파기한다.
- 즉시 파기는 고객센터(1:1 문의)나 이메일로 요청 → 관리자가 회원 상세에서 바로 파기한다.
SUPPORT_EMAIL 은 실제 고객센터 메일 주소로 바꿔서 쓴다.
*/
export const WITHDRAWN_RETENTION_TEXT = "1년";
export const SUPPORT_EMAIL = "support@ticketon.co.kr";
export const SUPPORT_INQUIRY_PATH = "/support/inquiries";
