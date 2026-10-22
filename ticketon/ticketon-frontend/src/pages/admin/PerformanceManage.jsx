import { useEffect, useState } from 'react';
import { getAdminPerformances, getAdminPerformance } from '../../services/adminService';
import { errorText } from '../../api/api';
import { Link } from 'react-router-dom';

const PAGE_SIZE = 10;

// KOPIS 장르 이름 (DB의 genrenm 값과 같아야 함)
const GENRES = ['', '연극', '뮤지컬', '서양음악(클래식)', '한국음악(국악)', '대중음악', '무용', '대중무용', '서커스/마술', '복합'];

export default function PerformanceManage() {
  // 검색 조건: 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔
  const [form, setForm] = useState({ genre: '', q: '' });
  const [search, setSearch] = useState({ genre: '', q: '' });
  const [page, setPage] = useState(0);

  const [result, setResult] = useState({ content: [], page: { totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [detail, setDetail] = useState(null); // 선택한 공연 상세

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        setResult(await getAdminPerformances({ ...search, page, size: PAGE_SIZE }));
      } catch (e) {
        setError(errorText(e));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, [search, page]);

  // 검색 버튼: 입력값을 조회 조건으로 확정하고 1페이지로
  const handleSearch = (e) => {
    e.preventDefault();
    setSearch({ genre: form.genre, q: form.q.trim() });
    setPage(0);
    setDetail(null);
  };

  const openDetail = async (performanceId) => {
    try {
      setDetail(await getAdminPerformance(performanceId));
    } catch (e) {
      alert(errorText(e));
    }
  };

  const { content: performances, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 공연 관리</p>
      <h1>공연 관리</h1>

      {/* 검색 */}
      <form onSubmit={handleSearch} className="admin-search">
        <select value={form.genre} onChange={(e) => setForm({ ...form, genre: e.target.value })}>
          {GENRES.map((g) => (
            <option key={g} value={g}>
              {g === '' ? '전체 장르' : g}
            </option>
          ))}
        </select>
        <input
          value={form.q}
          onChange={(e) => setForm({ ...form, q: e.target.value })}
          placeholder="공연명 검색"
        />
        <button type="submit">검색</button>
      </form>

      <p>총 {pageInfo.totalElements.toLocaleString()}건</p>

      {loading && <p>불러오는 중...</p>}
      {error && <p>{error}</p>}

      {!loading && !error && (
        <table className="admin-table">
          <thead>
            <tr>
              <th>공연 ID</th>
              <th>공연명</th>
              <th>장르</th>
              <th>공연장</th>
              <th>기간</th>
              <th>상태</th>
            </tr>
          </thead>
          <tbody>
            {performances.length === 0 ? (
              <tr>
                <td colSpan={6}>공연이 없습니다.</td>
              </tr>
            ) : (
              performances.map((p) => (
                <tr key={p.performanceId}>
                  <td>{p.performanceId}</td>
                  <td>
                    <button type="button" onClick={() => openDetail(p.performanceId)}>
                      {p.title}
                    </button>
                  </td>
                  <td>{p.genreName ?? '-'}</td>
                  <td>{p.venueName ?? '-'}</td>
                  <td>
                    {p.startDate ?? '?'} ~ {p.endDate ?? '?'}
                  </td>
                  <td>{p.prfState ?? '-'}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      )}

      {/* 페이지 이동 */}
      {pageInfo.totalPages > 1 && (
        <div>
          <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>
            이전
          </button>
          <span>
            {' '}
            {page + 1} / {pageInfo.totalPages}{' '}
          </span>
          <button type="button" disabled={page + 1 >= pageInfo.totalPages} onClick={() => setPage(page + 1)}>
            다음
          </button>
        </div>
      )}

      {/* 상세 */}
      {detail && (
        <div className="performance-detail">
          <h2>{detail.title}</h2>
          <dl>
            <dt>공연 ID</dt>
            <dd>{detail.performanceId}</dd>
            <dt>장르</dt>
            <dd>{detail.genreName ?? '-'}</dd>
            <dt>공연장</dt>
            <dd>
              {detail.venueName ?? '-'} ({detail.venueId ?? '-'})
            </dd>
            <dt>기간</dt>
            <dd>
              {detail.startDate ?? '?'} ~ {detail.endDate ?? '?'}
            </dd>
            <dt>상태</dt>
            <dd>{detail.prfState ?? '-'}</dd>
          </dl>

          <h3>이미지</h3>
          {detail.images.length === 0 ? (
            <p>등록된 이미지가 없습니다.</p>
          ) : (
            <ul>
              {detail.images.map((img) => (
                <li key={img.imageId}>
                  <p>
                    {img.imageType} · 순서 {img.displayOrder}
                  </p>
                  <img src={img.imageUrl} alt={`${detail.title} ${img.imageType}`} width={160} />
                </li>
              ))}
            </ul>
          )}
          <Link to={`/admin/performances/${detail.performanceId}/schedules`}> 회차 관리</Link>{' '}
          <button type="button" onClick={() => setDetail(null)}>
            닫기
          </button>
        </div>
      )}
    </section>
  );
}
