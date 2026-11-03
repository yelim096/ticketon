import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { getNotices } from '../../services/supportService';
import { errorText } from '../../api/api';
import './NoticePage.css';

const PAGE_SIZE = 10;

// '2026-10-26T10:25:00' → '2026.10.26'
const formatDate = (v) => (v ? v.slice(0, 10).replaceAll('-', '.') : '-');

/*
공지사항 목록 (로그인 불필요)
- 상단 고정 공지가 맨 위, 나머지는 최신순 (정렬은 서버에서)
- 제목을 누르면 상세(/support/notices/:id)로 이동
- 지금 보는 페이지는 주소에 저장 (?page=2) → 상세에서 [목록으로]를 누르거나 뒤로 가기·새로고침해도 그 페이지로 돌아옴
  (주소의 page 는 사람이 보는 번호 1, 2, 3… / 서버에 보내는 page 는 0부터라서 1을 뺀다)
※ 사용자 화면 CSS 는 통합 후 진행 → 지금은 기능 코드만
*/
export default function NoticePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const pageParam = Number(searchParams.get('page'));
  const page = Number.isInteger(pageParam) && pageParam > 1 ? pageParam - 1 : 0;   // 이상한 값이면 1페이지
  const setPage = (next) => setSearchParams(next > 0 ? { page: String(next + 1) } : {});
  const [result, setResult] = useState({ content: [], page: { number: 0, totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        setResult(await getNotices({ page, size: PAGE_SIZE }));
      } catch (e) {
        setError(errorText(e));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, [page]);

  if (loading) return <p>불러오는 중...</p>;
  if (error) return <p>공지사항을 불러오지 못했습니다. {error}</p>;

  const { content: notices, page: pageInfo } = result;

  return (
    <section className="notice-page">
      <h1>공지사항</h1>

      {notices.length === 0 ? (
        <p className="notice-empty">등록된 공지사항이 없습니다.</p>
      ) : (
        <table className="notice-table">
          <thead>
            <tr>
              <th>번호</th>
              <th>제목</th>
              <th>작성일</th>
              <th>조회</th>
            </tr>
          </thead>
          <tbody>
            {notices.map((notice) => (
              <tr
                key={notice.id}
                className={notice.pinned ? 'is-pinned' : undefined}
              >
                {/* 고정 공지는 번호 대신 '공지' 표시 */}
                <td>{notice.id}</td>

                {/* 제목 및 고정 배지 */}
                <td>
                  {/* 지금 페이지를 같이 넘겨서 상세의 [목록으로]가 이 페이지로 돌아오게 */}
                  <Link to={`/support/notices/${notice.id}`} state={{ listPage: page + 1 }}>
                    {notice.pinned && (
                      <span className="notice-badge">필독</span>
                    )}
                    {notice.title}
                  </Link>
                </td>

                {/* 작성일 */}
                <td>{formatDate(notice.createdAt)}</td>

                {/* 조회수 */}
                <td>{notice.viewCount.toLocaleString()}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {/* 페이지 이동 */}
      {pageInfo.totalPages > 1 && (
        <nav className="notice-pagination" aria-label="페이지 이동">
          <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>
            이전
          </button>
          <span>
            {page + 1} / {pageInfo.totalPages}
          </span>
          <button type="button" disabled={page + 1 >= pageInfo.totalPages} onClick={() => setPage(page + 1)}>
            다음
          </button>
        </nav>
      )}
    </section>
  );
}