import './Pagination.css';

/*
사용자 화면 공용 페이지 이동 (◀ 1 2 3 … 10 ▶)
- page: 현재 페이지 (0부터, Spring Page 와 같음) / totalPages: 전체 페이지 수
- onChange(nextPage): 페이지를 바꿀 때 (0부터)
- 페이지가 많으면 처음·끝과 현재 근처만 보여 주고 사이는 … 으로 줄인다
    전체 7쪽 이하  : 1 2 3 4 5 6 7
    앞쪽(1~4쪽)    : 1 2 3 4 5 … 10
    가운데(6쪽)    : 1 … 5 6 7 … 10
    뒤쪽(7~10쪽)   : 1 … 6 7 8 9 10
*/
const ELLIPSIS = '…';

const pageItems = (page, total) => {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i);
  const last = total - 1;
  if (page <= 3) return [0, 1, 2, 3, 4, ELLIPSIS, last];
  if (page >= last - 3) return [0, ELLIPSIS, last - 4, last - 3, last - 2, last - 1, last];
  return [0, ELLIPSIS, page - 1, page, page + 1, ELLIPSIS, last];
};

export default function Pagination({ page, totalPages, onChange }) {
  if (totalPages < 1) return null;

  const go = (next) => {
    if (next < 0 || next >= totalPages || next === page) return;
    onChange(next);
  };

  return (
    <nav className="to-pagination" aria-label="페이지 이동">
      <button
        type="button"
        className="to-pagination-arrow"
        onClick={() => go(page - 1)}
        disabled={page === 0}
        aria-label="이전 페이지"
      >
        ◀
      </button>

      {pageItems(page, totalPages).map((item, i) =>
        item === ELLIPSIS ? (
          // … 는 누를 수 없는 표시 (스크린리더에서는 읽지 않음)
          <span key={`gap-${i}`} className="to-pagination-gap" aria-hidden="true">
            {ELLIPSIS}
          </span>
        ) : (
          <button
            key={item}
            type="button"
            className="to-pagination-num"
            aria-current={item === page ? 'page' : undefined}
            aria-label={`${item + 1}페이지`}
            onClick={() => go(item)}
          >
            {item + 1}
          </button>
        ),
      )}

      <button
        type="button"
        className="to-pagination-arrow"
        onClick={() => go(page + 1)}
        disabled={page + 1 >= totalPages}
        aria-label="다음 페이지"
      >
        ▶
      </button>
    </nav>
  );
}