import { useEffect } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import './NotFound.css';

/*
없는 주소(404) 안내 — AppRouter 의 path="*" 에서 쓴다.
- <NotFound />       : 사용자 화면 (헤더·푸터 안). 홈 / 공연 보기 / 이전 페이지
- <NotFound admin /> : 관리자 화면 (사이드바 안). 대시보드 / 이전 페이지
예전에는 없는 주소를 조용히 홈으로 보내서, 잘못 들어온 건지 알 수 없었다.
*/
export default function NotFound({ admin = false }) {
  const { pathname } = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    const previous = document.title;
    document.title = '페이지를 찾을 수 없습니다 | TicketON';
    return () => {
      document.title = previous;
    };
  }, []);

  // 바로 이 페이지로 들어왔으면(이전 기록 없음) "이전 페이지"는 홈으로
  const goBack = () => {
    if (window.history.length > 1) {
      navigate(-1);
    } else {
      navigate(admin ? '/admin' : '/', { replace: true });
    }
  };

  return (
    <section className={`not-found${admin ? ' not-found--admin' : ''}`} aria-labelledby="not-found-title">
      <div className="not-found__ticket">
        <div className="not-found__main">
          <p className="not-found__code" aria-hidden="true">404</p>
          <h1 id="not-found-title" className="not-found__title">페이지를 찾을 수 없어요</h1>
          <p className="not-found__desc">
            주소가 바뀌었거나 없어진 페이지예요. 입력한 주소를 다시 확인해 주세요.
          </p>
          <p className="not-found__path">
            요청한 주소 <code>{pathname}</code>
          </p>
          <div className="not-found__actions">
            {admin ? (
              <Link className="not-found__btn not-found__btn--primary" to="/admin">대시보드로</Link>
            ) : (
              <>
                <Link className="not-found__btn not-found__btn--primary" to="/">홈으로</Link>
                <Link className="not-found__btn" to="/performances">공연 보러 가기</Link>
              </>
            )}
            <button type="button" className="not-found__btn not-found__btn--text" onClick={goBack}>
              이전 페이지
            </button>
          </div>
        </div>
        <div className="not-found__stub" aria-hidden="true">
          <span>NO</span>
          <span>PAGE</span>
        </div>
      </div>
    </section>
  );
}
