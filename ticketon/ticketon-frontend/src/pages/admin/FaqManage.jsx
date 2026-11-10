import { useEffect, useRef, useState } from 'react';
import { errorText } from '../../api/api';
import AdminPagination from './AdminPagination';
import {
  getAdminFaqs,
  createFaq,
  updateFaq,
  hideFaq,
  showFaq,
} from '../../services/adminService';
import './Admin.css';

// 폼의 빈 상태 (등록할 때 사용)
const EMPTY_FORM = { category: '', question: '', answer: '', sortOrder: 0 };
const PAGE_SIZE = 10;   // 한 페이지 FAQ 수 (목록은 한 번에 받고 화면에서 나눔)

const ANSWER_MAX = 5000; // 백엔드 FaqRequest.answer @Size(max = 5000) 과 같게

// FAQ 카테고리 목록 (등록·수정 select와 검색 select에 같이 사용)
// → 사용자 FAQ 화면(FaqPage)의 탭은 DB에 있는 카테고리로 만들어지므로 여기 이름과 같게 써야 탭이 하나로 묶인다
const FAQ_CATEGORIES = ['예매', '결제', '취소/환불', '회원', '티켓', '기타'];

const STATUS_OPTIONS = [
  { value: '', label: '전체' },
  { value: 'ACTIVE', label: '노출' },
  { value: 'HIDDEN', label: '숨김' },
];

// 검색 조건의 빈 상태
const EMPTY_FILTER = { category: '', status: '', q: '' };

const firstFieldError = (e) => {
  const fields = e.response?.data?.data;
  return fields && typeof fields === 'object' && !Array.isArray(fields)
    ? Object.values(fields)[0]
    : null;
};

export default function FaqManage() {
  const [faqs, setFaqs] = useState([]);          // FAQ 목록
  const [loading, setLoading] = useState(true);  // 불러오는 중인지
  const [error, setError] = useState('');        // 에러 메시지

  const [isFormOpen, setIsFormOpen] = useState(false); // 폼 열림 여부
  const [editingId, setEditingId] = useState(null);    // null이면 등록, 숫자면 수정
  const [form, setForm] = useState(EMPTY_FORM);        // 폼 입력값
  const [saving, setSaving] = useState(false);         // 저장 중인지 (중복 클릭 방지)

  // 검색: 카테고리·상태는 고르면 바로 반영, 질문 검색어는 [조회]를 눌렀을 때 반영
  const [filter, setFilter] = useState(EMPTY_FILTER);  // 실제로 적용된 조건
  const [keyword, setKeyword] = useState('');          // 입력 중인 검색어
  const [page, setPage] = useState(0);   // 지금 보는 페이지 (0부터)

  // ===== 목록 불러오기 =====
  const loadFaqs = async () => {
    try {
      setLoading(true);
      setError('');
      // 정렬(순서 → id)은 서버(FaqService.getAllFaqs)에서 해서 내려준다
      setFaqs(await getAdminFaqs());
    } catch (e) {
      setError('FAQ 목록을 불러오지 못했습니다. ' + errorText(e));
    } finally {
      setLoading(false);
    }
  };

  // 화면이 처음 열릴 때 한 번 실행
  useEffect(() => {
    loadFaqs();
  }, []);

  // 폼을 열 때의 값 (닫기 전에 "고친 내용이 있는지" 비교용)
  const formOriginRef = useRef(EMPTY_FORM);

  const openCreateForm = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    formOriginRef.current = EMPTY_FORM;
    setIsFormOpen(true);
  };

  const openEditForm = (faq) => {
    const values = {
      category: faq.category,
      question: faq.question,
      answer: faq.answer,
      sortOrder: faq.sortOrder,
    };
    setEditingId(faq.id);
    setForm(values);
    formOriginRef.current = values;
    setIsFormOpen(true);
  };

  // [닫기]: 열 때와 달라진 내용이 있으면 한 번 물어본다 (저장 후 닫힐 때는 묻지 않음)
  const closeForm = () => {
    if (saving) return;
    const edited = JSON.stringify(form) !== JSON.stringify(formOriginRef.current);
    if (edited && !window.confirm('작성 중인 내용이 저장되지 않았습니다. 닫으면 사라져요. 닫을까요?')) return;
    setIsFormOpen(false);
  };

  // 입력칸이 바뀔 때마다 form 상태 갱신
  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({
      ...prev,
      [name]: name === 'sortOrder' ? Number(value) : value,
    }));
  };

  // ===== 등록 / 수정 저장 =====
  const handleSubmit = async (e) => {
    e.preventDefault(); // 폼 제출 시 페이지 새로고침 방지
    if (saving) return;

    const payload = {
      category: form.category.trim(),
      question: form.question.trim(),
      answer: form.answer.trim(),
      sortOrder: form.sortOrder,
    };

    if (!payload.category || !payload.question || !payload.answer) {
      alert('카테고리를 선택하고 질문, 답변을 모두 입력해 주세요.');
      return;
    }

    try {
      setSaving(true);
      if (editingId === null) {
        await createFaq(payload);
      } else {
        await updateFaq(editingId, payload);
      }
      setSaving(false);
      setIsFormOpen(false);
      await loadFaqs(); // 저장 후 목록 새로고침
    } catch (e) {
      alert('저장에 실패했습니다. ' + (firstFieldError(e) ?? errorText(e)));
    } finally {
      setSaving(false);
    }
  };

  // ===== 숨김 / 노출 전환 =====
  const handleToggleStatus = async (faq) => {
    const isActive = faq.status === 'ACTIVE';
    const message = isActive
      ? '이 FAQ를 숨기시겠습니까? 사용자 화면에서 보이지 않게 됩니다.'
      : '이 FAQ를 다시 노출하시겠습니까?';

    if (!window.confirm(message)) return;

    try {
      if (isActive) {
        await hideFaq(faq.id);
      } else {
        await showFaq(faq.id);
      }
      await loadFaqs();
    } catch (e) {
      alert('상태 변경에 실패했습니다. ' + errorText(e));
    }
  };

  // ===== 검색 =====
  const changeFilter = (name, value) => {
    setFilter((prev) => ({ ...prev, [name]: value }));
    setPage(0);   // 조건이 바뀌면 1페이지부터
  };
  const handleSearch = (e) => {
    e.preventDefault();
    changeFilter('q', keyword.trim());
  };

  const handleReset = () => {
    setKeyword('');
    setFilter(EMPTY_FILTER);
    setPage(0);
  };

  // 검색 select의 카테고리: 정해 둔 목록 + DB에만 있는 예전 카테고리도 보이게
  const filterCategories = [...new Set([...FAQ_CATEGORIES, ...faqs.map((faq) => faq.category)])];

  // 등록·수정 select의 카테고리: 정해 둔 목록
  // (수정하려는 FAQ가 목록에 없는 예전 카테고리면 그 값도 넣어 둬서 select가 비지 않게)
  const formCategories =
    form.category && !FAQ_CATEGORIES.includes(form.category)
      ? [...FAQ_CATEGORIES, form.category]
      : FAQ_CATEGORIES;

  // FAQ는 전체를 한 번에 받아오므로 검색은 화면에서 거른다 (백엔드 수정 없음)
  const q = filter.q.toLowerCase();
  const filteredFaqs = faqs.filter(
    (faq) =>
      (!filter.category || faq.category === filter.category) &&
      (!filter.status || faq.status === filter.status) &&
      (!q || faq.question.toLowerCase().includes(q))
  );
  const isFiltered = filter.category || filter.status || filter.q;
  // 걸러낸 목록을 페이지로 (상태를 숨김으로 바꿔서 목록이 줄면 마지막 페이지로)
  const totalPages = Math.ceil(filteredFaqs.length / PAGE_SIZE);
  const currentPage = Math.min(page, Math.max(totalPages - 1, 0));
  const pageFaqs = filteredFaqs.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);

  // ===== 화면 =====
  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › FAQ 관리</p>
      <div className="admin-page-header">
        <h1>FAQ 관리</h1>
        <button type="button" className="admin-btn admin-btn-primary admin-btn-lg" onClick={openCreateForm}>
          + FAQ 등록
        </button>
      </div>

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <label className="admin-field">
            카테고리
            <select value={filter.category} onChange={(e) => changeFilter('category', e.target.value)}>
              <option value="">전체</option>
              {filterCategories.map((name) => (
                <option key={name} value={name}>
                  {name}
                </option>
              ))}
            </select>
          </label>
          <label className="admin-field">
            상태
            <select value={filter.status} onChange={(e) => changeFilter('status', e.target.value)}>
              {STATUS_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </label>
          <label className="admin-field admin-field-grow">
            질문
            <input value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="질문 검색" />
          </label>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">
            조회
          </button>
          <button type="button" className="admin-btn admin-btn-text admin-btn-lg" onClick={handleReset}>
            초기화
          </button>
        </form>
      </div>

      <div className="admin-card">
        <div className="admin-card-header">
          <h2 className="admin-card-title">
            총 {filteredFaqs.length}건
            {isFiltered && <small> / 전체 {faqs.length}건</small>}
          </h2>
          <span className="admin-card-hint">순서가 작을수록 사용자 화면 위쪽에 표시됩니다</span>
        </div>

        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}

        {!loading && !error && (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th className="text-center" style={{ width: '4rem' }}>순서</th>
                  <th style={{ width: '8rem' }}>카테고리</th>
                  <th>질문</th>
                  <th className="text-center" style={{ width: '5rem' }}>상태</th>
                  <th className="text-center" style={{ width: '9rem' }}>관리</th>
                </tr>
              </thead>
              <tbody>
                {filteredFaqs.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="admin-empty">
                      {faqs.length === 0 ? '등록된 FAQ가 없습니다.' : '조건에 맞는 FAQ가 없습니다.'}
                    </td>
                  </tr>
                ) : (
                  pageFaqs.map((faq) => (
                    <tr key={faq.id} className={faq.status === 'HIDDEN' ? 'is-hidden' : ''}>
                      <td className="text-center">{faq.sortOrder}</td>
                      <td>{faq.category}</td>
                      <td>{faq.question}</td>
                      <td className="text-center">
                        <span className={`admin-badge ${faq.status === 'ACTIVE' ? 'badge-active' : 'badge-hidden'}`}>
                          {faq.status === 'ACTIVE' ? '노출' : '숨김'}
                        </span>
                      </td>
                      <td className="text-center nowrap">
                        <button type="button" className="admin-btn" onClick={() => openEditForm(faq)}>
                          수정
                        </button>
                        <button type="button" className="admin-btn" onClick={() => handleToggleStatus(faq)}>
                          {faq.status === 'ACTIVE' ? '숨김' : '노출'}
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
             </table>
          </div>
        )}
        {!loading && !error && (
          <AdminPagination page={currentPage} totalPages={totalPages} onChange={setPage} />
        )}
      </div>

      {/* 등록·수정 폼 (모달)
          바깥(어두운 배경)을 눌러도 닫히지 않는다 → [닫기] 버튼으로만 닫힘
          (글을 쓰다가 드래그로 선택할 때 마우스를 바깥에서 떼면 "바깥 클릭"이 되어 닫히던 문제) */}
      {isFormOpen && (
        <div className="admin-modal-backdrop">
          <div className="admin-modal">
            <h2>{editingId === null ? 'FAQ 등록' : 'FAQ 수정'}</h2>

            <form onSubmit={handleSubmit} className="admin-form">
              <div className="admin-form-row">
                <label>
                  카테고리
                  <select name="category" value={form.category} onChange={handleChange}>
                    <option value="" disabled>
                      카테고리 선택
                    </option>
                    {formCategories.map((name) => (
                      <option key={name} value={name}>
                        {name}
                      </option>
                    ))}
                  </select>
                </label>

                <label>
                  정렬 순서
                  <input
                    type="number"
                    name="sortOrder"
                    value={form.sortOrder}
                    onChange={handleChange}
                    min={0}
                  />
                </label>
              </div>

              <label>
                질문
                <input
                  name="question"
                  value={form.question}
                  onChange={handleChange}
                  maxLength={500}
                />
              </label>

              <label>
                답변
                <textarea
                  name="answer"
                  value={form.answer}
                  onChange={handleChange}
                  rows={7}
                  maxLength={ANSWER_MAX}
                />
                <span className="admin-form-help">
                  {form.answer.length.toLocaleString()} / {ANSWER_MAX.toLocaleString()}자
                </span>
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