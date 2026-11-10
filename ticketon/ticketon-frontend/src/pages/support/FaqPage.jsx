import { useEffect, useState } from 'react';
import { getFaqs } from '../../services/supportService';
import { errorText } from '../../api/api';
import Pagination from '../../components/common/Pagination';
import './FaqPage.css';

const ALL = '전체';
const PAGE_SIZE = 10; 

export default function FaqPage() {
  const [faqs, setFaqs] = useState([]);           // 서버에서 받은 FAQ 전체
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [category, setCategory] = useState(ALL);  // 선택한 카테고리 탭
  const [keyword, setKeyword] = useState('');     // 검색어
  const [openId, setOpenId] = useState(null);     // 펼쳐진 FAQ의 id (한 번에 하나만)
  const [page, setPage] = useState(0);

  // 화면이 처음 열릴 때 목록 불러오기
  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        setFaqs(await getFaqs());
      } catch (e) {
        setError(errorText(e));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, []);

  // 카테고리 탭 목록
  const categories = [ALL, ...new Set(faqs.map((faq) => faq.category))];

  // 선택한 카테고리 + 검색어로 걸러내기
  const trimmed = keyword.trim().toLowerCase();
  const filteredFaqs = faqs.filter((faq) => {
    const matchCategory = category === ALL || faq.category === category;
    const matchKeyword =
      trimmed === '' ||
      faq.question.toLowerCase().includes(trimmed) ||
      faq.answer.toLowerCase().includes(trimmed);
    return matchCategory && matchKeyword;
  });

  // 걸러낸 목록을 페이지로 나누기 (검색 결과가 줄어 지금 페이지가 없어지면 마지막 페이지로)
  const totalPages = Math.ceil(filteredFaqs.length / PAGE_SIZE);
  const currentPage = Math.min(page, Math.max(totalPages - 1, 0));
  const pageFaqs = filteredFaqs.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);

  const changePage = (next) => {
    setPage(next);
    setOpenId(null);   // 다른 페이지로 가면 펼친 것 닫기
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  // 같은 질문을 다시 누르면 닫히고, 다른 질문을 누르면 그것만 열림
  const toggle = (id) => {
    setOpenId((prev) => (prev === id ? null : id));
  };

  const selectCategory = (name) => {
    setCategory(name);
    setOpenId(null); // 탭을 바꾸면 펼친 것 닫기
    setPage(0);      // 탭을 바꾸면 1페이지부터
  };

  if (loading) return <p>불러오는 중...</p>;
  if (error) return <p>FAQ를 불러오지 못했습니다. {error}</p>;

  return (
    <section className="faq-page">
      <h1>자주 묻는 질문</h1>

      {/* 카테고리 탭 */}
      <div className="faq-tabs" role="tablist">
        {categories.map((name) => (
          <button
            key={name}
            type="button"
            role="tab"
            aria-selected={category === name}
            className={category === name ? 'active' : ''}
            onClick={() => selectCategory(name)}
          >
            {name}
          </button>
        ))}
      </div>

      {/* 검색 */}
      <input
        type="search"
        className="faq-search"
        value={keyword}
        onChange={(e) => {
          setKeyword(e.target.value);
          setPage(0);   // 검색어가 바뀌면 1페이지부터
        }}
        placeholder="궁금한 내용을 검색해 보세요"
      />

      {/* 질문 목록 */}
      {filteredFaqs.length === 0 ? (
        <p className="faq-empty">
          {faqs.length === 0 ? '등록된 FAQ가 없습니다.' : '검색 결과가 없습니다.'}
        </p>
      ) : (
        <ul className="faq-list">
          {pageFaqs.map((faq) => {
            const isOpen = openId === faq.id;
            return (
              <li key={faq.id} className={isOpen ? 'open' : ''}>
                <button
                  type="button"
                  className="faq-question"
                  aria-expanded={isOpen}
                  onClick={() => toggle(faq.id)}
                >
                  <span className="faq-category">[{faq.category}]</span> {faq.question}
                </button>

                {isOpen && (
                  // 관리자가 입력한 줄바꿈을 그대로 보여주기 위해 pre-line 사용
                  <p className="faq-answer" style={{ whiteSpace: 'pre-line' }}>
                    {faq.answer}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      )}
      <Pagination page={currentPage} totalPages={totalPages} onChange={changePage} />
    </section>
  );
}