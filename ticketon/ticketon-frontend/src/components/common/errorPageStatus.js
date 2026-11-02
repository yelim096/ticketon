/*
API 오류 도우미 — 백엔드 ErrorCode(HTTP 상태) · messages.properties 메시지를 화면 안내 방식으로 나눈다.

  응답 형식: { success: false, code: "ERROR_CODE", message: "안내 문구", data }
  안내 방식
  ├ 에러 화면(ErrorPage)  : 화면의 주 데이터를 못 불러올 때
  │    404 (NOT_FOUND, MEMBER_NOT_FOUND, PAYMENT_NOT_FOUND …)  → 404 화면
  │    403 (ACCESS_DENIED, MEMBER_SUSPENDED …)                 → 403 화면
  │    5xx (INTERNAL_ERROR, PG_REQUEST_FAILED, VERIFICATION_SEND_FAILED …) → 500 화면 (요청 번호 표시)
  │    응답 없음 · 프록시 오류                                   → 서버 연결 실패 화면
  ├ 입력칸 아래(FieldError): INVALID_INPUT + data { 칸이름: 메시지 }  → fieldErrorsOf()
  ├ 화면 안 문구           : 그 밖의 400·409 (중복·상태 충돌 등)      → errorText() (api.js)
  └ 401                    : api.js 가 토큰 재발급 → 실패하면 로그아웃·로그인 화면
*/

/*
axios 오류 → 에러 화면 종류 (화면 전체를 못 그릴 때만 쓴다)
  응답 없음 → 'network' / 404 → '404' / 403 → '403' / 5xx → '500' / 그 밖(400 등 입력 오류) → null (화면 안 문구로 안내)
*/
export function errorPageStatus(error) {
  if (!error?.response) {
    return error?.isAxiosError ? 'network' : null;
  }
  const code = error.response.status;
  if (code === 404) return '404';
  if (code === 403) return '403';
  // 우리 백엔드는 항상 { success, code } 로 답한다 → 그 형식이 아니면 프록시가 백엔드에 연결하지 못한 것
  if (code >= 500) return error.response.data?.code ? '500' : 'network';
  return null;
}

/* 서버 응답 헤더의 요청 번호 (RequestIdFilter 의 X-Request-Id) */
export function errorRequestId(error) {
  return error?.response?.headers?.['x-request-id'] ?? null;
}

/*
INVALID_INPUT 응답의 칸별 메시지 { title: "제목을 입력해 주세요.", ... }
그 밖의 오류는 빈 객체 → 화면 안 문구(errorText)로 안내
*/
export function fieldErrorsOf(error) {
  const body = error?.response?.data;
  const fields = body?.data;
  if (body?.code !== 'INVALID_INPUT' || !fields || typeof fields !== 'object' || Array.isArray(fields)) {
    return {};
  }
  return fields;
}
