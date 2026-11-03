import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { errorText, formatDateTime } from '../../api/api';
import {
  getNotifications,
  getUnreadNotificationCount,
  readAllNotifications,
  readNotification,
} from '../../services/notificationService';
import PosterThumb from './PosterThumb';
import './NotificationBell.css';

/*
헤더 알림 (종 아이콘 + 안 읽은 개수 + 드롭다운 목록)
- 로그인한 회원에게만 Header 가 이 컴포넌트를 그린다
- 안 읽은 개수: 처음 + 1분마다 + 화면 이동할 때 + 다른 탭에서 돌아왔을 때 다시 불러옴 (관리자 사이드바 숫자와 같은 방식)
- 알림을 누르면 읽음 처리 후 그 알림의 화면(link)으로 이동
*/

const REFRESH_MS = 60_000;
const PAGE_SIZE = 10;

export default function NotificationBell() {
  const navigate = useNavigate();
  const { pathname } = useLocation();

  const [unread, setUnread] = useState(0);
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const boxRef = useRef(null);

  // ----- 안 읽은 개수 -----
  const loadUnread = useCallback(() => {
    if (document.hidden) return;   // 다른 탭을 보고 있으면 부르지 않음
    getUnreadNotificationCount()
      .then(setUnread)
      .catch(() => {});            // 숫자를 못 불러와도 헤더는 그대로 써야 하므로 무시
  }, []);

  useEffect(() => {
    loadUnread();
    const timer = setInterval(loadUnread, REFRESH_MS);
    document.addEventListener('visibilitychange', loadUnread);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', loadUnread);
    };
  }, [loadUnread, pathname]);   // 화면을 옮길 때마다 새로 불러옴

  // 화면을 옮기면 드롭다운 닫기
  useEffect(() => setOpen(false), [pathname]);

  // ----- 목록 -----
  const loadPage = async (nextPage) => {
    try {
      setLoading(true);
      setError('');
      const data = await getNotifications({ page: nextPage, size: PAGE_SIZE });
      setItems((prev) => (nextPage === 0 ? data.content : [...prev, ...data.content]));
      setPage(nextPage);
      setHasMore(nextPage + 1 < (data.page?.totalPages ?? 0));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  };

  const toggle = () => {
    const next = !open;
    setOpen(next);
    if (next) {
      loadPage(0);     // 열 때마다 최신 목록
      loadUnread();
    }
  };

  // 바깥을 누르거나 Esc 를 누르면 닫기
  useEffect(() => {
    if (!open) return undefined;
    const onClick = (e) => {
      if (boxRef.current && !boxRef.current.contains(e.target)) setOpen(false);
    };
    const onKey = (e) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onClick);
      document.removeEventListener('keydown', onKey);
    };
  }, [open]);

  // ----- 읽음 -----
  const handleClick = async (item) => {
    if (!item.read) {
      // 화면부터 바로 바꾸고(빠르게 보이게), 서버 요청은 실패해도 이동은 그대로
      setItems((prev) => prev.map((n) => (n.id === item.id ? { ...n, read: true } : n)));
      setUnread((n) => Math.max(n - 1, 0));
      readNotification(item.id).catch(() => {});
    }
    setOpen(false);
    if (item.link) navigate(item.link);
  };

  const handleReadAll = async () => {
    try {
      await readAllNotifications();
      setItems((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnread(0);
    } catch (e) {
      alert(errorText(e));
    }
  };

  return (
    <div className="notif" ref={boxRef}>
      <button
        type="button"
        className="notif-button"
        onClick={toggle}
        aria-label={unread > 0 ? `알림 ${unread}개 안 읽음` : '알림'}
        aria-expanded={open}
        aria-haspopup="true"
      >
        <svg className="notif-icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M18 16v-5a6 6 0 0 0-12 0v5l-2 2h16l-2-2Z" />
          <path d="M10 20a2 2 0 0 0 4 0" />
        </svg>
        {unread > 0 && <span className="notif-badge">{unread > 99 ? '99+' : unread}</span>}
      </button>

      {open && (
        <div className="notif-panel" role="dialog" aria-label="알림 목록">
          <div className="notif-head">
            <strong>알림</strong>
            <button type="button" className="notif-read-all" onClick={handleReadAll} disabled={unread === 0}>
              모두 읽음
            </button>
          </div>

          {error && <p className="notif-empty notif-error">{error}</p>}
          {!error && !loading && items.length === 0 && <p className="notif-empty">새 알림이 없어요.</p>}

          {items.length > 0 && (
            <ul className="notif-list">
              {items.map((item) => (
                <li key={item.id}>
                  <button
                    type="button"
                    className={`notif-item${item.read ? '' : ' is-unread'}`}
                    onClick={() => handleClick(item)}
                  >
                  {/* 공연 관련 알림이면 왼쪽에 작은 포스터 */}
                    {item.posterUrl && <PosterThumb src={item.posterUrl} className="notif-item-thumb" />}
                    <span className="notif-item-text">
                      <span className="notif-item-title">{item.title}</span>
                      <span className="notif-item-message">{item.message}</span>
                      <span className="notif-item-date">{formatDateTime(item.createdAt)}</span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}

          {loading && <p className="notif-empty">불러오는 중...</p>}
          {hasMore && !loading && (
            <button type="button" className="notif-more" onClick={() => loadPage(page + 1)}>
              더 보기
            </button>
          )}
        </div>
      )}
    </div>
  );
}