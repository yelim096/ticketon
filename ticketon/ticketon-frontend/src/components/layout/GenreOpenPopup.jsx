import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import { closeGenreOpenings, getGenreOpenings, readNotification } from '../../services/notificationService';
import PosterThumb from './PosterThumb';
import './GenreOpenPopup.css';

/*
곧 시작하는 선호 장르 공연 팝업 (화면 왼쪽 아래, 종 아이콘에는 나오지 않음)
- 첫 공연이 D-DAY ~ D-7 인 선호 장르 공연 (서버가 이 요청 때 알림을 만들고, 아직 시작 전인 공연만 최신 4건 내려줌)
- 첫 공연까지 남은 날을 D-3 처럼 표시, 오늘은 D-DAY, D-DAY·D-1 은 빨간색
- 새 알림(안 읽음)이 있으면 펼친 상태로, 다 읽었으면 접힌 상태(작은 버튼)로 시작
- [접기] → 작은 버튼으로 줄이고 새 알림을 모두 읽음 처리 / 작은 버튼을 누르면 다시 펼침
- [보러 가기] → 그 알림 읽음 처리 후 공연 상세로 이동
- 헤더 안에서 그리지만 createPortal 로 body 에 붙인다 → 헤더 CSS(sticky 등) 영향을 받지 않음
*/

/*
 * 첫 공연까지 남은 날 (오늘 0시 기준 날짜 차이) → 'D-1', 'D-3' …
 * 서버가 D-1 ~ D-7 공연만 보내므로 보통 1 ~ 7 이 나온다
 */
const dDayOf = (firstStartAt) => {
  if (!firstStartAt) return null;
  const show = new Date(`${firstStartAt.slice(0, 10)}T00:00:00`);
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.round((show - today) / 86_400_000);
};

export default function GenreOpenPopup() {
  const navigate = useNavigate();
  const [items, setItems] = useState([]);
  const [open, setOpen] = useState(false);

  // 처음 한 번만 불러오기
  useEffect(() => {
    let ignore = false;
    getGenreOpenings()
      .then((list) => {
        if (ignore) return;
        setItems(list);
        setOpen(list.some((n) => !n.read));   // 새 알림이 있을 때만 펼쳐서 시작
      })
      .catch(() => {});   // 팝업을 못 불러와도 화면은 그대로 써야 하므로 무시
    return () => {
      ignore = true;
    };
  }, []);

  const unreadCount = items.filter((n) => !n.read).length;

  // 보러 가기: 이 알림 읽음 → 공연 상세로
  const go = (item) => {
    if (!item.read) {
      setItems((prev) => prev.map((n) => (n.id === item.id ? { ...n, read: true } : n)));
      readNotification(item.id).catch(() => {});
    }
    if (item.link) navigate(item.link);
  };

  // 접기: 새 알림을 모두 읽음으로 (목록에서는 사라지지 않음 → 다시 펼쳐서 볼 수 있음)
  const fold = () => {
    setOpen(false);
    if (unreadCount > 0) {
      setItems((prev) => prev.map((n) => ({ ...n, read: true })));
      closeGenreOpenings().catch(() => {});
    }
  };

  if (items.length === 0) return null;

  // 접힌 상태: 작은 알약 버튼 (누르면 다시 펼침)
  if (!open) {
    return createPortal(
      <button
        type="button"
        className="genre-pop-fold"
        onClick={() => setOpen(true)}
        aria-label={`곧 시작하는 관심 장르 공연 ${items.length}개 펼치기`}
      >
        {unreadCount > 0 && <span className="genre-pop-dot" aria-hidden="true" />}
        관심 장르 공연 <span className="genre-pop-count">{items.length}</span>
      </button>,
      document.body,
    );
  }

  return createPortal(
    <aside className="genre-pop" role="region" aria-label="곧 시작하는 관심 장르 공연 알림">
      <div className="genre-pop-head">
        <strong>
          곧 시작하는 관심 장르 공연 <span className="genre-pop-count">{items.length}</span>
        </strong>
        <button type="button" className="genre-pop-toggle" onClick={fold} aria-label="알림 접기">
          접기 ▾
        </button>
      </div>

      <ul className="genre-pop-list">
        {items.map((item) => (
          <li key={item.id} className={`genre-pop-item${item.read ? '' : ' is-unread'}`}>
            {/* 공연 포스터 (없거나 주소가 깨지면 회색 칸) */}
            <PosterThumb src={item.posterUrl} className="genre-pop-thumb" />
            <div className="genre-pop-body">
              {/* 첫 공연까지 남은 날: 오늘은 D-DAY, D-DAY·D-1 은 빨간색 */}
              {(() => {
                const d = dDayOf(item.firstStartAt);
                if (d == null || d < 0) return null;
                return (
                  <span className={`genre-pop-dday${d <= 1 ? ' is-soon' : ''}`}>
                    {d === 0 ? 'D-DAY' : `D-${d}`}
                  </span>
                );
              })()}
              <p className="genre-pop-message">{item.message}</p>
              <button type="button" className="genre-pop-go" onClick={() => go(item)}>
                보러 가기
              </button>
            </div>
          </li>
        ))}
      </ul>
    </aside>,
    document.body,
  );
}