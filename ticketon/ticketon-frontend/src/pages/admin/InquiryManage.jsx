import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { getAdminInquiries, answerInquiry, refreshAdminBadges } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import AdminPagination from './AdminPagination';
import './Admin.css';

const PAGE_SIZE = 10;
const ANSWER_MAX = 5000; // 백엔드 InquiryAnswerRequest @Size(max = 5000) 과 같게

const STATUS_TABS = [
  { value: '', label: '전체' },
  { value: 'WAITING', label: '답변 대기' },
  { value: 'ANSWERED', label: '답변 완료' },
];

const STATUS_LABEL = {
  WAITING: '답변 대기',
  ANSWERED: '답변 완료',
};

// 작성자 표시: 아이디(없으면 닉네임) + 이메일이 있을 때만 괄호
const writerText = (inquiry) =>
  `${inquiry.loginId ?? inquiry.nickname}${inquiry.email ? ` (${inquiry.email})` : ''}`;

export default function InquiryManage() {
  // 상태 탭은 URL(?status=)에서 읽는다.
  //    헤더 링크(/admin/inquiries)        → 전체
  //    대시보드 링크(?status=WAITING)     → 답변 대기
  //    없거나 잘못된 값(?status=abc 등)   → 전체
  const [searchParams, setSearchParams] = useSearchParams();
  const statusParam = searchParams.get('status') ?? '';
  const status = STATUS_TABS.some((tab) => tab.value === statusParam) ? statusParam : '';

  const [page, setPage] = useState(0);
  const [keyword, setKeyword] = useState('');
  const [search, setSearch] = useState('');

  const [result, setResult] = useState({ content: [], page: { number: 0, totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selected, setSelected] = useState(null);  // 선택한 문의
  const [answer, setAnswer] = useState('');        // 답변 입력값
  const [saving, setSaving] = useState(false);

  // 탭·페이지를 빠르게 바꿀 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록,
  // 요청마다 번호를 붙이고 가장 마지막 요청의 응답만 반영한다.
  const requestIdRef = useRef(0);

  const loadInquiries = async (nextStatus = status, nextPage = page, nextSearch = search) => {
    const requestId = ++requestIdRef.current;   // 이번 요청 번호
    const isLatest = () => requestId === requestIdRef.current;
    try {
      setLoading(true);
      setError('');
      const data = await getAdminInquiries({ status: nextStatus, q: nextSearch, page: nextPage, size: PAGE_SIZE });
      if (!isLatest()) return;

      // 마지막 페이지의 마지막 문의에 답변해서 목록이 비면 앞 페이지로 이동
      if (data.content.length === 0 && nextPage > 0) {
        setPage(nextPage - 1);
        return;
      }
      setResult(data);
    } catch (e) {
      if (isLatest()) setError(errorText(e));
    } finally {
      if (isLatest()) setLoading(false);
    }
  };

  useEffect(() => {
    setPage(0);
    setSelected(null);
  }, [status]);

  // 상태 탭이나 페이지가 바뀌면 다시 불러오기
  useEffect(() => {
    loadInquiries(status, page, search);
  }, [status, page, search]);


  const changeStatus = (value) => {
    setSearchParams(value ? { status: value } : {});
  };

  // 검색: 상태 탭은 그대로 두고 검색어만 바꿔서 1페이지부터
  const handleSearch = (e) => {
    e.preventDefault();
    setSearch(keyword.trim());
    setPage(0);
    setSelected(null);
  };

  const handleReset = () => {
    setKeyword('');
    setSearch('');
    setPage(0);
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
      await answerInquiry(selected.id, answer.trim());
      refreshAdminBadges();   // 사이드바 '문의 관리' 대기 숫자 바로 갱신
      alert('답변이 저장되었습니다.');
      setSelected(null);
      await loadInquiries();
    } catch (e) {
      alert(errorText(e));
    } finally {
      setSaving(false);
    }
  };

  // 모달 닫기 (저장 중에는 닫히지 않게)
  // ※ handleAnswer 바깥에 있어야 아래 화면(return)에서 쓸 수 있다
  const closeDetail = () => {
    if (saving) return;
    setSelected(null);
  };

  const { content: inquiries, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 1:1 문의 관리</p>
      <div className="admin-page-header">
        <h1>1:1 문의 관리</h1>

        {/* 상태 탭 */}
        <div className="admin-tabs" role="tablist">
          {STATUS_TABS.map((tab) => (
            <button
              key={tab.value}
              type="button"
              role="tab"
              className="admin-tab"
              aria-selected={status === tab.value}
              onClick={() => changeStatus(tab.value)}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <label className="admin-field admin-field-grow">
            제목 / 내용 / 아이디 / 닉네임 / 이메일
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
          <span className="admin-card-hint">줄을 누르면 문의 내용을 보고 답변할 수 있습니다</span>
        </div>

        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}

        {!loading && !error && (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>번호</th>
                  <th>제목</th>
                  <th>작성자</th>
                  <th className="text-center">상태</th>
                  <th>작성일</th>
                </tr>
              </thead>
              <tbody>
                {inquiries.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="admin-empty">
                      {search ? '검색 결과가 없습니다.' : '문의가 없습니다.'}
                    </td>
                  </tr>
                ) : (
                  inquiries.map((inquiry) => (
                    <tr
                      key={inquiry.id}
                      className={`is-clickable ${selected?.id === inquiry.id ? 'is-selected' : ''}`}
                      onClick={() => selectInquiry(inquiry)}
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') selectInquiry(inquiry);
                      }}
                    >
                      <td>{inquiry.id}</td>
                      <td>{inquiry.title}</td>
                      <td>{writerText(inquiry)}</td>
                      <td className="text-center">
                        <span className={`status-badge status-${inquiry.status.toLowerCase()}`}>
                          {STATUS_LABEL[inquiry.status]}
                        </span>
                      </td>
                      <td className="nowrap">{formatDateTime(inquiry.createdAt)}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}

        <AdminPagination page={page} totalPages={pageInfo.totalPages} onChange={setPage} />
      </div>

      {/* 선택한 문의 상세 + 답변 (가운데 모달, FAQ 등록·수정과 같은 방식) */}
      {selected && (
        <div className="admin-modal-backdrop" onClick={closeDetail}>
          {/* 모달 안쪽을 클릭해도 닫히지 않도록 */}
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h2>{selected.title}</h2>
            <p className="admin-side-meta">
              {writerText(selected)} · {formatDateTime(selected.createdAt)} · {STATUS_LABEL[selected.status]}
            </p>

            <div className="admin-detail-content">{selected.content}</div>

            <form onSubmit={handleAnswer} className="admin-form">
              <label>
                답변
                {selected.answeredAt && (
                  <span className="admin-form-help">마지막 답변: {formatDateTime(selected.answeredAt)}</span>
                )}
                <textarea
                  value={answer}
                  onChange={(e) => setAnswer(e.target.value)}
                  rows={8}
                  maxLength={ANSWER_MAX}
                  placeholder="답변 내용을 입력해 주세요"
                />
                <span className="admin-form-help">
                  {answer.length.toLocaleString()} / {ANSWER_MAX.toLocaleString()}자
                </span>
              </label>
              <div className="admin-form-actions">
                <button type="button" className="admin-btn" onClick={closeDetail} disabled={saving}>
                  닫기
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={saving}>
                  {saving ? '저장 중...' : selected.status === 'ANSWERED' ? '답변 수정' : '답변 등록'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
}