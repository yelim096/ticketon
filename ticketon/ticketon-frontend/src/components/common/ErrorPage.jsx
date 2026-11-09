import { useEffect } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { errorPageStatus, errorRequestId } from './errorPageStatus';
import './ErrorPage.css';

/*
에러 화면 공통 (티켓 모양) — 404 · 403 · 500 · 서버 연결 실패 · 화면 오류를 모두 같은 디자인으로 보여 준다.

<ErrorPage status="404" />                   없는 주소 (NotFound 가 사용)
<ErrorPage status="404" admin />             관리자 화면 안에서
<ErrorPage status="403" title=… actions=… /> 권한 없음 (관리자가 회원 전용 화면에 들어온 경우 등)
<ErrorPage status="500" requestId="…" />     서버 오류 (요청 번호를 함께 보여 주면 로그에서 찾기 쉽다)
<ErrorPage status="network" onRetry={…} />   서버에 연결할 수 없음
<ErrorPage status="crash" onRetry={…} />     화면 코드 오류 (ErrorBoundary 가 사용)
<ErrorPage fromQuery />                      /error?status=500&requestId=… 처럼 주소로 받은 값 사용
<ErrorPage status="network" standalone />    헤더·푸터 없이 화면 전체 (앱 시작 때 서버에 연결할 수 없는 경우)
<ErrorPage error={axios오류} />              응답(HTTP 상태·code·message·요청 번호)으로 종류와 문구를 자동으로 고른다
                                             404·403 은 서버 안내 문구(messages.properties)를 설명으로, 500 은 오류 코드를 함께 보여 준다

actions: [{ label, to }] 또는 [{ label, onClick }] — 넘기면 기본 버튼 대신 이 버튼들을 보여 준다 (첫 번째가 강조 버튼)
onRetry: '다시 시도' 버튼이 할 일 (실패한 데이터만 다시 불러오기 등). 페이지 새로고침(window.location.reload)은 쓰지 않는다
         — 새로고침하면 앱 전체가 다시 시작되어 로그인 확인·CSRF 토큰 요청이 처음부터 다시 나간다.
         넘기지 않으면 '다시 시도' 대신 '이전 페이지' 버튼을 보여 준다.
*/
const PRESETS = {
  404: {
    code: '404',
    title: '페이지를 찾을 수 없어요',
    desc: '주소가 바뀌었거나 없어진 페이지예요. 입력한 주소를 다시 확인해 주세요.',
    stub: ['NO', 'PAGE'],
  },
  403: {
    code: '403',
    title: '볼 수 없는 화면이에요',
    desc: '이 화면을 이용할 권한이 없습니다. 계정을 확인해 주세요.',
    stub: ['NO', 'ENTRY'],
  },
  500: {
    code: '500',
    title: '잠시 문제가 생겼어요',
    desc: '서버에서 요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요. 문제가 계속되면 고객센터로 알려 주세요.',
    stub: ['SERVER', 'ERROR'],
  },
  network: {
    code: 'OFF',
    title: '서버에 연결할 수 없어요',
    desc: '인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요. 서버 점검 중일 수도 있어요.',
    stub: ['OFF', 'LINE'],
  },
  crash: {
    code: 'ERR',
    title: '화면을 표시하지 못했어요',
    desc: '일시적인 오류로 화면을 그리지 못했어요. 다시 시도하거나 홈으로 이동해 주세요.',
    stub: ['OOPS', 'ERROR'],
  },
  invalid: {
    code: 'INVALID',
    title: '잘못된 접근이에요',
    desc: '유효하지 않은 주소입니다. 처음부터 다시 진행해 주세요.',
    stub: ['NO', 'ACCESS'],
  },
   429: {
    code: '429',
    title: '요청이 너무 많아요',
    desc: '짧은 시간에 너무 많은 요청을 보냈습니다. 잠시 후 다시 시도해 주세요.',
    stub: ['TOO', 'MANY'],
  },
};

export default function ErrorPage({
  status = '404',
  admin = false,
  title,
  description,
  requestId,
  actions,
  onRetry,
  fromQuery = false,
  standalone = false,
  error,
}) {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const [params] = useSearchParams();

  // error 를 넘기면 응답으로 종류를 정한다 (400·409 처럼 화면 안 문구로 안내할 오류면 500 화면으로)
  const kind = String(fromQuery ? params.get('status') || '500' : error ? errorPageStatus(error) || '500' : status);
  const preset = PRESETS[kind] ?? PRESETS[500];
  const body = error?.response?.data;
  const shownRequestId = requestId ?? (error ? errorRequestId(error) : null) ?? (fromQuery ? params.get('requestId') : null);
  // 서버 오류 코드: 500 계열·연결 실패에서만 보여 준다 (문의할 때 알려 주면 원인을 찾기 쉽다)
  const shownCode = (kind === '500' || kind === 'network') ? body?.code ?? (fromQuery ? params.get('code') : null) : null;
  // 404·403 은 서버가 상황에 맞는 문구를 주므로(예: "회원을 찾을 수 없습니다.") 설명으로 쓴다
  const serverMessage = (kind === '404' || kind === '403') ? body?.message : null;
  const heading = title ?? preset.title;

  useEffect(() => {
    const previous = document.title;
    document.title = `${heading} | TicketON`;
    return () => {
      document.title = previous;
    };
  }, [heading]);

  // 바로 이 페이지로 들어왔으면(이전 기록 없음) "이전 페이지"는 홈으로
  const goBack = () => {
    if (window.history.length > 1) {
      navigate(-1);
    } else {
      navigate(admin ? '/admin' : '/', { replace: true });
    }
  };
  const home = admin ? { label: '대시보드로', to: '/admin' } : { label: '홈으로', to: '/' };

  // 상황별 기본 버튼: 404·403 = 이동, 서버·화면 오류 = 다시 시도
  const buttons = actions ?? (kind === '404' || kind === '403'
    ? [home, ...(admin ? [] : [{ label: '공연 보러 가기', to: '/performances' }]), { label: '이전 페이지', onClick: goBack, text: true }]
    : onRetry
      ? [{ label: '다시 시도', onClick: onRetry }, home]
      : [home, { label: '이전 페이지', onClick: goBack, text: true }]);

  return (
    <section
      className={`error-page${admin ? ' error-page--admin' : ''}${standalone ? ' error-page--standalone' : ''}`}
      aria-labelledby="error-page-title"
    >
      <div className="error-page__ticket">
        <div className="error-page__main">
          <p className={`error-page__code${preset.code.length > 3 || /\D/.test(preset.code) ? ' error-page__code--word' : ''}`} aria-hidden="true">
            {preset.code}
          </p>
          <h1 id="error-page-title" className="error-page__title">{heading}</h1>
          <p className="error-page__desc">{description ?? serverMessage ?? preset.desc}</p>
          {kind === '404' && (
            <p className="error-page__meta">
              요청한 주소 <code>{pathname}</code>
            </p>
          )}
          {shownCode && (
            <p className="error-page__meta">
              오류 코드 <code>{shownCode}</code>
            </p>
          )}
          {shownRequestId && (
            <p className="error-page__meta">
              요청 번호 <code>{shownRequestId}</code>
            </p>
          )}
          <div className="error-page__actions">
            {buttons.map((b, i) => {
              const cls = `error-page__btn${i === 0 ? ' error-page__btn--primary' : ''}${b.text ? ' error-page__btn--text' : ''}`;
              return b.to ? (
                <Link key={b.label} className={cls} to={b.to}>{b.label}</Link>
              ) : (
                <button key={b.label} type="button" className={cls} onClick={b.onClick}>{b.label}</button>
              );
            })}
          </div>
        </div>
        <div className="error-page__stub" aria-hidden="true">
          <span>{preset.stub[0]}</span>
          <span>{preset.stub[1]}</span>
        </div>
      </div>
    </section>
  );
}

