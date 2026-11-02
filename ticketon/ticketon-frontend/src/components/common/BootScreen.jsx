import './BootScreen.css';

/*
앱 시작 시 로그인 상태를 확인하는 동안 보여 주는 화면 (AppRouter 의 restoreLogin 대기)
금방 끝나면 깜빡이지 않도록 0.4초 뒤에 나타난다.
*/
export default function BootScreen() {
  return (
    <div className="boot-screen" role="status" aria-live="polite">
      <span className="boot-screen__spinner" aria-hidden="true" />
      <p className="boot-screen__text">로그인 정보를 확인하고 있어요</p>
    </div>
  );
}
