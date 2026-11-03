import { useEffect, useRef, useState } from 'react';
import { errorText, formatDateTime } from '../../api/api';
import {
  getAdminNotices,
  createNotice,
  updateNotice,
  hideNotice,
  showNotice,
} from '../../services/adminService';
import AdminPagination from './AdminPagination';
import './Admin.css';

const PAGE_SIZE = 10;
const TITLE_MAX = 200;    // 백엔드 NoticeRequest.title @Size(max = 200) 과 같게
const CONTENT_MAX = 5000; // 백엔드 NoticeRequest.content @Size(max = 5000) 과 같게

const EMPTY_FORM = { title: '', content: '', pinned: false };

const STATUS_OPTIONS = [
  { value: '', label: '전체' },
  { value: 'ACTIVE', label: '노출' },
  { value: 'HIDDEN', label: '숨김' },
];

// 검증 실패(400) 응답의 첫 번째 필드 메시지 (FAQ 관리와 같은 방식)
const firstFieldError = (e) => {
  const fields = e.response?.data?.data;
  return fields && typeof fields === 'object' && !Array.isArray(fields)
    ? Object.values(fields)[0]
    : null;
};

export default function NoticeManage() {
  // 검색: 상태는 고르면 바로, 검색어는 [검색]을 눌렀을 때 반영 (입력값 keyword / 조회값 search)
  const [status, setStatus] = useState('');
  const [keyword, setKeyword] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);

  const [result, setResult] = useState({ content: [], page: { number: 0, totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingId, setEditingId] = useState(null); // null이면 등록, 숫자면 수정
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  // 조건을 빠르게 바꿀 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록 (문의 관리와 같은 방식)
  const requestIdRef = useRef(0);

  const loadNotices = async (nextStatus = status, nextSearch = search, nextPage = page) => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;
    try {
      setLoading(true);
      setError('');
      const data = await getAdminNotices({ status: nextStatus, q: nextSearch, page: nextPage, size: PAGE_SIZE });
      if (!isLatest()) return;

      // 숨김·노출을 바꿔 마지막 페이지가 비면 (상태 필터를 걸어 둔 경우) 앞 페이지로
      if (data.content.length === 0 && nextPage > 0) {
        setPage(nextPage - 1);
        return;
      }
      setResult(data);
    } catch (e) {
      if (isLatest()) setError('공지 목록을 불러오지 못했습니다. ' + errorText(e));
    } finally {
      if (isLatest()) setLoading(false);
    }
  };

  useEffect(() => {
    loadNotices(status, search, page);
  }, [status, search, page]);

  // ===== 검색 =====
  const changeStatus = (value) => {
    setStatus(value);
    setPage(0);
  };

  const handleSearch = (e) => {
    e.preventDefault();
    setSearch(keyword.trim());
    setPage(0);
  };

  const handleReset = () => {
    setStatus('');
    setKeyword('');
    setSearch('');
    setPage(0);
  };

  // ===== 폼 열기 / 닫기 =====
  // 폼을 열 때의 값 (닫기 전에 "고친 내용이 있는지" 비교용)
  const formOriginRef = useRef(EMPTY_FORM);

  const openCreateForm = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    formOriginRef.current = EMPTY_FORM;
    setIsFormOpen(true);
  };

  const openEditForm = (notice) => {
    const values = { title: notice.title, content: notice.content, pinned: notice.pinned };
    setEditingId(notice.id);
    setForm(values);
    formOriginRef.current = values;
    setIsFormOpen(true);
  };

  // [취소]: 열 때와 달라진 내용이 있으면 한 번 물어본다 (저장 후 닫힐 때는 묻지 않음)
  const closeForm = () => {
    if (saving) return;
    const edited = JSON.stringify(form) !== JSON.stringify(formOriginRef.current);
    if (edited && !window.confirm('작성 중인 내용이 저장되지 않았습니다. 닫으면 사라져요. 닫을까요?')) return;
    setIsFormOpen(false);
  };

  const handleChange = (e) => {
    const { name, value, type, checked } = e.target;
    setForm((prev) => ({ ...prev, [name]: type === 'checkbox' ? checked : value }));
  };

  // ===== 등록 / 수정 저장 =====
  const handleSubmit = async (e) => {
    e.preventDefault();
    if (saving) return;

    const payload = { title: form.title.trim(), content: form.content.trim(), pinned: form.pinned };
    if (!payload.title || !payload.content) {
      alert('제목과 내용을 모두 입력해 주세요.');
      return;
    }

    try {
      setSaving(true);
      if (editingId === null) {
        await createNotice(payload);
      } else {
        await updateNotice(editingId, payload);
      }
      setSaving(false);
      setIsFormOpen(false);

      // 새 공지는 첫 페이지에 보이므로 1페이지로 (이미 1페이지면 바로 다시 불러오기)
      if (editingId === null && page !== 0) {
        setPage(0);
      } else {
        await loadNotices();
      }
    } catch (e) {
      alert('저장에 실패했습니다. ' + (firstFieldError(e) ?? errorText(e)));
    } finally {
      setSaving(false);
    }
  };

  // ===== 숨김 / 노출 전환 =====
  const handleToggleStatus = async (notice) => {
    const isActive = notice.status === 'ACTIVE';
    const message = isActive
      ? '이 공지를 숨기시겠습니까? 사용자 화면에서 보이지 않게 됩니다.'
      : '이 공지를 다시 노출하시겠습니까?';
    if (!window.confirm(message)) return;

    try {
      if (isActive) {
        await hideNotice(notice.id);
      } else {
        await showNotice(notice.id);
      }
      await loadNotices();
    } catch (e) {
      alert('상태 변경에 실패했습니다. ' + errorText(e));
    }
  };

  const { content: notices, page: pageInfo } = result;
  const isFiltered = status || search;

  // ===== 화면 =====
  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 고객센터 › 공지사항 관리</p>
      <div className="admin-page-header">
        <h1>공지사항 관리</h1>
        <button type="button" className="admin-btn admin-btn-primary admin-btn-lg" onClick={openCreateForm}>
          + 공지 등록
        </button>
      </div>

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <label className="admin-field">
            상태
            <select value={status} onChange={(e) => changeStatus(e.target.value)}>
              {STATUS_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </label>
          <label className="admin-field admin-field-grow">
            제목 / 내용
            <input
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
              placeholder="검색어 입력"
              maxLength={100}
            />
          </label>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">
            검색
          </button>
          <button type="button" className="admin-btn admin-btn-text admin-btn-lg" onClick={handleReset}>
            초기화
          </button>
        </form>
      </div>

      {/* 목록 */}
      <div className="admin-card">
        <div className="admin-card-header">
          <h2 className="admin-card-title">
            총 {pageInfo.totalElements.toLocaleString()}건
            {search && <small> · '{search}' 검색 결과</small>}
          </h2>
          <span className="admin-card-hint">상단 고정 공지가 사용자 목록 맨 위에 표시됩니다</span>
        </div>

        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}

        {!loading && !error && (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th className="text-center" style={{ width: '4rem' }}>번호</th>
                  <th>제목</th>
                  <th style={{ width: '7rem' }}>작성자</th>
                  <th className="text-right" style={{ width: '5rem' }}>조회</th>
                  <th style={{ width: '9rem' }}>작성일</th>
                  <th className="text-center" style={{ width: '5rem' }}>상태</th>
                  <th className="text-center" style={{ width: '9rem' }}>관리</th>
                </tr>
              </thead>
              <tbody>
                {notices.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="admin-empty">
                      {isFiltered ? '조건에 맞는 공지가 없습니다.' : '등록된 공지가 없습니다.'}
                    </td>
                  </tr>
                ) : (
                  notices.map((notice) => (
                    <tr key={notice.id} className={notice.status === 'HIDDEN' ? 'is-hidden' : ''}>
                      <td className="text-center">{notice.id}</td>
                      <td>
                        {notice.pinned && <span className="admin-badge badge-pinned">고정</span>}
                        {notice.title}
                      </td>
                      <td>{notice.writerNickname}</td>
                      <td className="text-right">{notice.viewCount.toLocaleString()}</td>
                      <td className="nowrap">{formatDateTime(notice.createdAt)}</td>
                      <td className="text-center">
                        <span className={`admin-badge ${notice.status === 'ACTIVE' ? 'badge-active' : 'badge-hidden'}`}>
                          {notice.status === 'ACTIVE' ? '노출' : '숨김'}
                        </span>
                      </td>
                      <td className="text-center nowrap">
                        <button type="button" className="admin-btn" onClick={() => openEditForm(notice)}>
                          수정
                        </button>
                        <button type="button" className="admin-btn" onClick={() => handleToggleStatus(notice)}>
                          {notice.status === 'ACTIVE' ? '숨김' : '노출'}
                        </button>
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

      {/* 등록·수정 폼 (모달, FAQ 관리와 같은 방식)
          바깥(어두운 배경)을 눌러도 닫히지 않는다 → [취소] 버튼으로만 닫힘
          (글을 쓰다가 드래그로 선택할 때 마우스를 바깥에서 떼면 "바깥 클릭"이 되어 닫히던 문제) */}
      {isFormOpen && (
        <div className="admin-modal-backdrop">
          <div className="admin-modal">
            <h2>{editingId === null ? '공지 등록' : '공지 수정'}</h2>

            <form onSubmit={handleSubmit} className="admin-form">
              <label>
                제목
                <input name="title" value={form.title} onChange={handleChange} maxLength={TITLE_MAX} />
              </label>

              <label>
                내용
                <textarea
                  name="content"
                  value={form.content}
                  onChange={handleChange}
                  rows={10}
                  maxLength={CONTENT_MAX}
                />
                <span className="admin-form-help">
                  {form.content.length.toLocaleString()} / {CONTENT_MAX.toLocaleString()}자 · 줄바꿈은 그대로 표시됩니다
                </span>
              </label>

              <label className="admin-check">
                <input type="checkbox" name="pinned" checked={form.pinned} onChange={handleChange} />
                상단 고정 (사용자 공지 목록 맨 위에 표시)
              </label>

              <div className="admin-form-actions">
                <button type="button" className="admin-btn" onClick={closeForm} disabled={saving}>
                  취소
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={saving}>
                  {saving ? '저장 중...' : editingId === null ? '등록' : '저장'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
}