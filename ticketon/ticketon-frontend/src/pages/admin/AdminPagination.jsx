/*
관리자 목록 공용 페이지 이동 버튼 (시안: ‹ 1 2 3 4 5 ›)
- page: 현재 페이지 (0부터 시작, Spring Page 와 같음)
- totalPages: 전체 페이지 수
- onChange(nextPage): 페이지를 바꿀 때 호출
현재 페이지를 가운데에 두고 최대 5개 번호를 보여준다.
*/
const MAX_BUTTONS = 5;

export default function AdminPagination({ page, totalPages, onChange }) {
  if (totalPages <= 1) return null;

  // 보여줄 첫 번호: 현재 페이지가 가운데 오도록, 단 0보다 작거나 끝을 넘지 않게
  const start = Math.max(0, Math.min(page - Math.floor(MAX_BUTTONS / 2), totalPages - MAX_BUTTONS));
  const count = Math.min(MAX_BUTTONS, totalPages);
  const pages = Array.from({ length: count }, (_, i) => start + i);

  return (
    <nav className="admin-pagination" aria-label="페이지 이동">
      <button type="button" disabled={page === 0} onClick={() => onChange(page - 1)} aria-label="이전 페이지">
        ‹
      </button>
      {pages.map((p) => (
        <button
          key={p}
          type="button"
          aria-current={p === page ? 'page' : undefined}
          onClick={() => onChange(p)}
        >
          {p + 1}
        </button>
      ))}
      <button
        type="button"
        disabled={page + 1 >= totalPages}
        onClick={() => onChange(page + 1)}
        aria-label="다음 페이지"
      >
        ›
      </button>
    </nav>
  );
}