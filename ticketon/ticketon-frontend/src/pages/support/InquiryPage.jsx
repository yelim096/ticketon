import { useEffect, useState } from 'react';
import { createInquiry, getMyInquiries } from '../../services/supportService';
import { errorText, formatDateTime } from '../../api/api';
import ticketonIcon from '../../assets/logo/ticketon-icon.png';
import Pagination from '../../components/common/Pagination';
import './InquiryPage.css';


const PAGE_SIZE = 10; 
const EMPTY_FORM = { title: '', content: '' };

const STATUS_LABEL = {
  WAITING: '답변 대기',
  ANSWERED: '답변 완료',
};

export default function InquiryPage() {
  const [inquiries, setInquiries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [isWriting, setIsWriting] = useState(false);   // 작성 폼 열림 여부
  const [form, setForm] = useState(EMPTY_FORM);
  const [fieldErrors, setFieldErrors] = useState({}); // 서버 검증 오류 { title: "...", content: "..." }
  const [submitting, setSubmitting] = useState(false);

  const [openId, setOpenId] = useState(null);         // 펼친 문의 id
  const [page, setPage] = useState(0);

  const loadInquiries = async () => {
    try {
      setLoading(true);
      setError('');
      setInquiries(await getMyInquiries());
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadInquiries();
  }, []);

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  const openForm = () => {
    setForm(EMPTY_FORM);
    setFieldErrors({});
    setIsWriting(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return; // 두 번 클릭 방지

    try {
      setSubmitting(true);
      setFieldErrors({});
      await createInquiry(form);
      alert('문의가 등록되었습니다. 답변이 등록되면 이곳에서 확인할 수 있습니다.');
      setIsWriting(false);
      setPage(0);
      await loadInquiries();
    } catch (e) {
      // 검증 실패(INVALID_INPUT)면 필드별 메시지를 입력칸 아래에 표시
      if (e.response?.data?.code === 'INVALID_INPUT' && e.response.data.data) {
        setFieldErrors(e.response.data.data);
      } else {
        alert(errorText(e));
      }
    } finally {
      setSubmitting(false);
    }
  };

  const toggle = (id) => setOpenId((prev) => (prev === id ? null : id));

  // 최신순 목록을 페이지로 나누기
  const totalPages = Math.ceil(inquiries.length / PAGE_SIZE);
  const currentPage = Math.min(page, Math.max(totalPages - 1, 0));
  const pageInquiries = inquiries.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);

  const changePage = (next) => {
    setPage(next);
    setOpenId(null);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <section className="inquiry-page">
      {!isWriting && (
        <button type="button" onClick={openForm}>
          문의하기
        </button>
      )}

      {/* 작성 폼 */}
      {isWriting && (
        <form onSubmit={handleSubmit} className="inquiry-form">
          <label>
            제목
            <input name="title" value={form.title} onChange={handleChange} maxLength={200} />
          </label>
          {fieldErrors.title && <p className="field-error">{fieldErrors.title}</p>}

          <label>
            문의 내용
            <textarea name="content" value={form.content} onChange={handleChange} rows={8} />
          </label>
          {fieldErrors.content && <p className="field-error">{fieldErrors.content}</p>}

          <div>
            <button type="button" onClick={() => setIsWriting(false)}>
              취소
            </button>
            <button type="submit" disabled={submitting}>
              {submitting ? '등록 중...' : '등록'}
            </button>
          </div>
        </form>
      )}

      {/* 내 문의 목록 */}
      <h2>내 문의 내역</h2>

      {loading && <p>불러오는 중...</p>}
      {error && <p>{error}</p>}

      {!loading && !error && inquiries.length === 0 && <p>문의 내역이 없습니다.</p>}

      {!loading && !error && inquiries.length > 0 && (
        <ul className="inquiry-list">
          {pageInquiries.map((inquiry) => {
            const isOpen = openId === inquiry.id;
            return (
              <li key={inquiry.id}>
                <button type="button" aria-expanded={isOpen} onClick={() => toggle(inquiry.id)}>
                  <span>[{STATUS_LABEL[inquiry.status]}]</span> {inquiry.title}{' '}
                  <small>{formatDateTime(inquiry.createdAt)}</small>
                </button>

                {isOpen && (
                  <div className="inquiry-detail">
                    <p style={{ whiteSpace: 'pre-line' }}>{inquiry.content}</p>

                     {inquiry.status === 'ANSWERED' ? (
                      <div className="inquiry-answer">
                        {/* 누가 답했는지 보이게: 아이콘 + 고객센터 이름 + 공식 답변 뱃지, 오른쪽에 답변 일시 */}
                        <div className="inquiry-answer-head">
                          <img src={ticketonIcon} alt="" className="inquiry-answer-icon" />
                          <strong>ticketOn 고객센터</strong>
                          <span className="inquiry-answer-badge">공식 답변</span>
                          <small>{formatDateTime(inquiry.answeredAt)}</small>
                        </div>
                        <p style={{ whiteSpace: 'pre-line' }}>{inquiry.answer}</p>
                      </div>
                    ) : (
                      <p>답변을 준비하고 있습니다.</p>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
       {!loading && !error && (
        <Pagination page={currentPage} totalPages={totalPages} onChange={changePage} />
      )}
    </section>
  );
}