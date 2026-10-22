
import { useEffect, useState } from 'react';
import { getAdminInquiries, answerInquiry } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';

const PAGE_SIZE = 10;

const STATUS_TABS = [
  { value: '', label: '전체' },
  { value: 'WAITING', label: '답변 대기' },
  { value: 'ANSWERED', label: '답변 완료' },
];

const STATUS_LABEL = {
  WAITING: '답변 대기',
  ANSWERED: '답변 완료',
};

export default function InquiryManage() {
  const [status, setStatus] = useState('WAITING'); // 처음엔 답변 대기부터
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ content: [], page: { number: 0, totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selected, setSelected] = useState(null);  // 선택한 문의
  const [answer, setAnswer] = useState('');        // 답변 입력값
  const [saving, setSaving] = useState(false);

  const loadInquiries = async (nextStatus = status, nextPage = page) => {
    try {
      setLoading(true);
      setError('');
      setResult(await getAdminInquiries({ status: nextStatus, page: nextPage, size: PAGE_SIZE }));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  };

  // 상태 탭이나 페이지가 바뀌면 다시 불러오기
  useEffect(() => {
    loadInquiries(status, page);
  }, [status, page]);

  const changeStatus = (value) => {
    setStatus(value);
    setPage(0);          // 탭을 바꾸면 첫 페이지로
    setSelected(null);
  };

  const selectInquiry = (inquiry) => {
    setSelected(inquiry);
    setAnswer(inquiry.answer ?? ''); // 이미 답변이 있으면 불러와서 수정할 수 있게
  };

  const handleAnswer = async (e) => {
    e.preventDefault();
    if (!answer.trim()) {
      alert('답변 내용을 입력해 주세요.');
      return;
    }

    try {
      setSaving(true);
      await answerInquiry(selected.id, answer);
      alert('답변이 저장되었습니다.');
      setSelected(null);
      await loadInquiries();
    } catch (e) {
      alert(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  const { content: inquiries, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <h1>1:1 문의 관리</h1>

      {/* 상태 탭 */}
      <div role="tablist">
        {STATUS_TABS.map((tab) => (
          <button
            key={tab.value}
            type="button"
            role="tab"
            aria-selected={status === tab.value}
            onClick={() => changeStatus(tab.value)}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <p>총 {pageInfo.totalElements}건</p>

      {loading && <p>불러오는 중...</p>}
      {error && <p>{error}</p>}

      {!loading && !error && (
        <table className="admin-table">
          <thead>
            <tr>
              <th>번호</th>
              <th>제목</th>
              <th>작성자</th>
              <th>상태</th>
              <th>작성일</th>
            </tr>
          </thead>
          <tbody>
            {inquiries.length === 0 ? (
              <tr>
                <td colSpan={5}>문의가 없습니다.</td>
              </tr>
            ) : (
              inquiries.map((inquiry) => (
                <tr key={inquiry.id}>
                  <td>{inquiry.id}</td>
                  <td>
                    <button type="button" onClick={() => selectInquiry(inquiry)}>
                      {inquiry.title}
                    </button>
                  </td>
                  <td>
                    {inquiry.nickname} ({inquiry.email})
                  </td>
                  <td>{STATUS_LABEL[inquiry.status]}</td>
                  <td>{formatDateTime(inquiry.createdAt)}</td>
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

      {/* 선택한 문의 상세 + 답변 */}
      {selected && (
        <div className="inquiry-detail">
          <h2>{selected.title}</h2>
          <p>
            {selected.nickname} ({selected.email}) · {formatDateTime(selected.createdAt)} ·{' '}
            {STATUS_LABEL[selected.status]}
          </p>
          <p style={{ whiteSpace: 'pre-line' }}>{selected.content}</p>

          <form onSubmit={handleAnswer}>
            <label>
              답변 {selected.answeredAt && <small>(마지막 답변: {formatDateTime(selected.answeredAt)})</small>}
              <textarea value={answer} onChange={(e) => setAnswer(e.target.value)} rows={6} />
            </label>
            <div>
              <button type="button" onClick={() => setSelected(null)}>
                닫기
              </button>
              <button type="submit" disabled={saving}>
                {saving ? '저장 중...' : selected.status === 'ANSWERED' ? '답변 수정' : '답변 등록'}
              </button>
            </div>
          </form>
        </div>
      )}
    </section>
  );
}