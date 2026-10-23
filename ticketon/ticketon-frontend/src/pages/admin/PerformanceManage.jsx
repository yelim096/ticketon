import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { getAdminPerformances, getAdminPerformance } from '../../services/adminService';
import { errorText } from '../../api/api';
import AdminPagination from './AdminPagination';
import './Admin.css';

const PAGE_SIZE = 10;

// KOPIS 장르 이름 (DB의 genrenm 값과 같아야 함)
const GENRES = ['', '연극', '뮤지컬', '서양음악(클래식)', '한국음악(국악)', '대중음악', '무용', '대중무용', '서커스/마술', '복합'];
// KOPIS 공연 상태 (DB의 prfstate 값과 같아야 함)
const STATES = ['', '공연예정', '공연중', '공연완료'];
const EMPTY_SEARCH = { genre: '', state: '', q: '', from: '', to: '' };

export default function PerformanceManage() {
  // 검색 조건: 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔
  const [form, setForm] = useState(EMPTY_SEARCH);
  const [search, setSearch] = useState(EMPTY_SEARCH);
  const [page, setPage] = useState(0);

  const [result, setResult] = useState({ content: [], page: { totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [detail, setDetail] = useState(null); // 선택한 공연 상세

  // 공연 상태 → 뱃지 색 클래스 (공연예정은 기본 모양)
  const STATE_BADGE = {
    공연중: 'status-perf-ongoing',
    공연완료: 'status-perf-done',
  };

  // 페이지를 빠르게 넘길 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록 (다른 관리자 화면과 같은 방식)
  const requestIdRef = useRef(0);

  useEffect(() => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;

    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const data = await getAdminPerformances({ ...search, page, size: PAGE_SIZE });
        if (isLatest()) setResult(data);
      } catch (e) {
        if (isLatest()) setError(errorText(e));
      } finally {
        if (isLatest()) setLoading(false);
      }
    };
    load();
  }, [search, page]);

  // 조회 버튼: 입력값을 조회 조건으로 확정하고 1페이지로
  const handleSearch = (e) => {
    e.preventDefault();
    setSearch({ ...form, q: form.q.trim() });
    setPage(0);
    setDetail(null);
  };

  // 장르·상태는 고르는 즉시 조회 (검색어는 마지막으로 '조회'한 값 그대로 유지)
  const changeFilter = (name, value) => {
    setForm((prev) => ({ ...prev, [name]: value }));
    setSearch((prev) => ({ ...prev, [name]: value }));
    setPage(0);
    setDetail(null);
  };


  // 초기화 버튼
  const handleReset = () => {
    setForm(EMPTY_SEARCH);
    setSearch(EMPTY_SEARCH);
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
      <p className="admin-breadcrumb">관리자 › 공연 › 공연 관리</p>
      <div className="admin-page-header">
        <h1>공연 관리</h1>
      </div>

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <label className="admin-field">
            장르
            <select value={form.genre} onChange={(e) => changeFilter('genre', e.target.value)}>
              {GENRES.map((g) => (
                <option key={g} value={g}>
                  {g === '' ? '전체' : g}
                </option>
              ))}
            </select>
          </label>
          <label className="admin-field">
            상태
            <select value={form.state} onChange={(e) => changeFilter('state', e.target.value)}>
              {STATES.map((s) => (
                <option key={s} value={s}>
                  {s === '' ? '전체' : s}
                </option>
              ))}
            </select>
          </label>
          <div className="admin-field">
          기간
          <div className="admin-date-range">
            <input
              type="date"
              aria-label="기간 시작일"
              value={form.from}
              max={form.to || undefined}
              onChange={(e) => changeFilter('from', e.target.value)}
            />
            <span>~</span>
            <input
              type="date"
              aria-label="기간 종료일"
              value={form.to}
              min={form.from || undefined}
              onChange={(e) => changeFilter('to', e.target.value)}
            />
          </div>
        </div>
          <label className="admin-field admin-field-grow">
            공연명
            <input
              value={form.q}
              onChange={(e) => setForm({ ...form, q: e.target.value })}
              placeholder="공연명 검색"
            />
          </label>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">
            조회
          </button>
          <button type="button" className="admin-btn admin-btn-text admin-btn-lg" onClick={handleReset}>
            초기화
          </button>
        </form>
      </div>

      <div className={detail ? 'admin-split' : undefined}>
        {/* 목록 */}
        <div className="admin-card">
          <div className="admin-card-header">
            <h2 className="admin-card-title">총 {pageInfo.totalElements.toLocaleString()}건</h2>
            <span className="admin-card-hint">줄을 누르면 오른쪽에 상세가 표시됩니다</span> 
          </div>

          {loading && <p className="admin-empty">불러오는 중...</p>}
          {error && <p className="admin-empty admin-error">{error}</p>}

          {!loading && !error && (
            <div className="admin-table-wrap">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>공연 ID</th>
                    <th>공연명</th>
                    <th>장르</th>
                    <th>공연장</th>
                    <th>기간</th>
                    <th className="text-center">상태</th>
                    <th className="text-center">관리</th>
                  </tr>
                </thead>
                <tbody>
                  {performances.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="admin-empty">공연이 없습니다.</td>
                    </tr>
                  ) : (
                    performances.map((p) => (
                      <tr
                        key={p.performanceId}
                        className={`is-clickable ${detail?.performanceId === p.performanceId ? 'is-selected' : ''}`}
                        onClick={() => openDetail(p.performanceId)}
                        // 키보드로도 열 수 있게 (Tab으로 이동 → Enter)
                        tabIndex={0}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') openDetail(p.performanceId);
                        }}
                      >
                        <td className="nowrap">{p.performanceId}</td>
                        <td>{p.title}</td>
                        <td className="nowrap">{p.genreName ?? '-'}</td>
                        <td>{p.venueName ?? '-'}</td>
                        <td className="nowrap">
                          {p.startDate ?? '?'} ~ {p.endDate ?? '?'}
                        </td>
                        <td className="text-center">
                          <span className={`admin-badge ${STATE_BADGE[p.prfState] ?? ''}`}>{p.prfState ?? '-'}</span>
                        </td>
                        <td className="text-center nowrap">
                          {/* 줄 클릭(상세 열기)과 겹치지 않게 이벤트 전달을 막는다 */}
                          <Link
                            className="admin-btn"
                            to={`/admin/performances/${p.performanceId}/schedules`}
                            onClick={(e) => e.stopPropagation()}
                          >
                            회차
                          </Link>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          )}

          <AdminPagination page={page} totalPages={pageInfo.totalPages} onChange={setPage} />
        </div>

        {/* 상세 (오른쪽 패널) */}
        {detail && (
          <aside className="admin-side-panel">
            <h2>{detail.title}</h2>
            <p className="admin-side-meta">{detail.performanceId}</p>

            <dl className="admin-dl">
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

            <h3 className="admin-section-title">이미지</h3>
            {detail.images.length === 0 ? (
              <p className="admin-message">등록된 이미지가 없습니다.</p>
            ) : (
              <ul className="admin-image-list">
                {detail.images.map((img) => (
                  <li key={img.imageId}>
                    <img src={img.imageUrl} alt={`${detail.title} ${img.imageType}`} />
                    <span>
                      {img.imageType} · {img.displayOrder}
                    </span>
                  </li>
                ))}
              </ul>
            )}

            <div className="admin-form-actions">
              <button type="button" className="admin-btn" onClick={() => setDetail(null)}>
                닫기
              </button>
              <Link
                className="admin-btn admin-btn-primary"
                to={`/admin/performances/${detail.performanceId}/schedules`}
              >
                회차 관리
              </Link>
            </div>
          </aside>
        )}
      </div>
    </section>
  );
}