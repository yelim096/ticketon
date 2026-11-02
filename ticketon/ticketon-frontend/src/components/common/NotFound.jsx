import ErrorPage from './ErrorPage';

/*
없는 주소(404) 안내 — AppRouter 의 path="*" 에서 쓴다.
- <NotFound />       : 사용자 화면 (헤더·푸터 안). 홈 / 공연 보기 / 이전 페이지
- <NotFound admin /> : 관리자 화면 (사이드바 안). 대시보드 / 이전 페이지
디자인은 에러 화면 공통(ErrorPage, ErrorPage.css)을 그대로 쓴다.
*/
export default function NotFound({ admin = false }) {
  return <ErrorPage status="404" admin={admin} />;
}
