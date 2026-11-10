/*
관리자 목록 공용 페이지 이동 버튼 (시안: ‹ 1 2 3 4 5 ›)
- page: 현재 페이지 (0부터 시작, Spring Page 와 같음)
- totalPages: 전체 페이지 수
- onChange(nextPage): 페이지를 바꿀 때 호출
- 1페이지뿐이어도 보여 준다 (‹ 1 ›, 화살표 비활성). 목록이 비어 있을 때(0쪽)만 숨김
- 페이지가 많으면 처음·끝과 현재 근처만 보여 주고 사이는 … 으로 줄인다 (사용자 화면 Pagination 과 같은 규칙)
    7쪽 이하 : 1 2 3 4 5 6 7
    앞쪽     : 1 2 3 4 5 … 10
    가운데   : 1 … 5 6 7 … 10
    뒤쪽     : 1 … 6 7 8 9 10
*/
const ELLIPSIS = '…';

const pageItems = (page, total) => {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i);
  const last = total - 1;
  if (page <= 3) return [0, 1, 2, 3, 4, ELLIPSIS, last];
  if (page >= last - 3) return [0, ELLIPSIS, last - 4, last - 3, last - 2, last - 1, last];
  return [0, ELLIPSIS, page - 1, page, page + 1, ELLIPSIS, last];
};

export default function AdminPagination({ page, totalPages, onChange }) {
  if (totalPages < 1) return null;

  const go = (next) => {
    if (next < 0 || next >= totalPages || next === page) return;
    onChange(next);
  };

  return (
    <nav className="admin-pagination" aria-label="페이지 이동">
      <button type="button" disabled={page === 0} onClick={() => go(page - 1)} aria-label="이전 페이지">
        ‹
      </button>
      {pageItems(page, totalPages).map((p, i) =>
        p === ELLIPSIS ? (
          <span key={`gap-${i}`} className="admin-pagination-gap" aria-hidden="true">
            {ELLIPSIS}
          </span>
        ) : (
          <button
            key={p}
            type="button"
            aria-current={p === page ? 'page' : undefined}
            aria-label={`${p + 1}페이지`}
            onClick={() => go(p)}
          >
            {p + 1}
          </button>
        ),
      )}
      <button
        type="button"
        disabled={page + 1 >= totalPages}
        onClick={() => go(page + 1)}
        aria-label="다음 페이지"
      >
        ›
      </button>
    </nav>
  );
}