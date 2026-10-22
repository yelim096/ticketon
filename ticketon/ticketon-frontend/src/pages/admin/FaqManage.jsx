import { useEffect, useState } from 'react';
import { errorText } from '../../api/api';
import {
  getAdminFaqs,
  createFaq,
  updateFaq,
  hideFaq,
  showFaq,
} from '../../services/adminService';

// 폼의 빈 상태 (등록할 때 사용)
const EMPTY_FORM = { category: '', question: '', answer: '', sortOrder: 0 };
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

  // ===== 목록 불러오기 =====
  const loadFaqs = async () => {
    try {
      setLoading(true);
      setError('');
      const data = await getAdminFaqs();
      // 정렬 순서 → id 순으로 정렬
      setFaqs([...data].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id));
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

  // ===== 폼 열기 / 닫기 =====
  const openCreateForm = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    setIsFormOpen(true);
  };

  const openEditForm = (faq) => {
    setEditingId(faq.id);
    setForm({
      category: faq.category,
      question: faq.question,
      answer: faq.answer,
      sortOrder: faq.sortOrder,
    });
    setIsFormOpen(true);
  };

  const closeForm = () => {
    if (saving) return;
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
      alert('카테고리, 질문, 답변을 모두 입력해 주세요.');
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

  // ===== 화면 =====
  return (
    <section className="admin-page">
      <div className="admin-page-header">
        <h1>FAQ 관리</h1>
        <button type="button" className="admin-btn admin-btn-primary" onClick={openCreateForm}>
          + FAQ 등록
        </button>
      </div>

      {loading && <p className="admin-message">불러오는 중...</p>}
      {error && <p className="admin-message admin-error">{error}</p>}

      {!loading && !error && (
        <table className="admin-table">
          <thead>
            <tr>
              <th style={{ width: '4rem' }}>순서</th>
              <th style={{ width: '7rem' }}>카테고리</th>
              <th>질문</th>
              <th style={{ width: '5rem' }}>상태</th>
              <th style={{ width: '9rem' }}>관리</th>
            </tr>
          </thead>
          <tbody>
            {faqs.length === 0 ? (
              <tr>
                <td colSpan={5} className="admin-empty">등록된 FAQ가 없습니다.</td>
              </tr>
            ) : (
              faqs.map((faq) => (
                <tr key={faq.id} className={faq.status === 'HIDDEN' ? 'is-hidden' : ''}>
                  <td className="text-center">{faq.sortOrder}</td>
                  <td className="text-center">{faq.category}</td>
                  <td>{faq.question}</td>
                  <td className="text-center">
                    <span className={`admin-badge ${faq.status === 'ACTIVE' ? 'badge-active' : 'badge-hidden'}`}>
                      {faq.status === 'ACTIVE' ? '노출' : '숨김'}
                    </span>
                  </td>
                  <td className="text-center">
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
      )}

      {/* 등록·수정 폼 (모달) */}
      {isFormOpen && (
        <div className="admin-modal-backdrop" onClick={closeForm}>
          {/* 모달 안쪽을 클릭해도 닫히지 않도록 */}
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h2>{editingId === null ? 'FAQ 등록' : 'FAQ 수정'}</h2>

            <form onSubmit={handleSubmit} className="admin-form">
              <label>
                카테고리
                <input
                  name="category"
                  value={form.category}
                  onChange={handleChange}
                  maxLength={50}
                  placeholder="예: 예매, 결제, 회원"
                />
              </label>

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
                  rows={6}
                />
              </label>

              <label>
                정렬 순서 (작을수록 위에 표시)
                <input
                  type="number"
                  name="sortOrder"
                  value={form.sortOrder}
                  onChange={handleChange}
                  min={0}
                />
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