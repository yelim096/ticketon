import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { getAdminInquiries, getAdminInquiry, answerInquiry, refreshAdminBadges } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import AdminPagination from './AdminPagination';
import useListParams from './useListParams';
import { ANSWER_TEMPLATES, insertTemplate, removeTemplate, hasTemplate } from './inquiryTemplates';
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

// 작성자 표시: 아이디(없으면 이름) + 이메일이 있을 때만 괄호
const writerText = (inquiry) =>
  `${inquiry.loginId ?? inquiry.name}${inquiry.email ? ` (${inquiry.email})` : ''}`;

export default function InquiryManage() {
  // 상태 탭은 URL(?status=)에서 읽는다.
  //    헤더 링크(/admin/inquiries)        → 전체
  //    대시보드 링크(?status=WAITING)     → 답변 대기
  //    없거나 잘못된 값(?status=abc 등)   → 전체
  // 검색어(?q=)·페이지(?page=)도 주소에 저장 → 새로고침해도 보던 목록 그대로
  const { search: params, page, update } = useListParams({ status: '', q: '' });
  const status = STATUS_TABS.some((tab) => tab.value === params.status) ? params.status : '';
  const search = params.q;                         // 실제로 조회에 쓰는 검색어
  const setPage = (next) => update({ page: next });
  const [keyword, setKeyword] = useState(search);  // 입력 중인 검색어 (주소의 검색어로 시작)

  const [result, setResult] = useState({ content: [], page: { number: 0, totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [selected, setSelected] = useState(null);  // 선택한 문의
  const [answer, setAnswer] = useState('');        // 답변 입력값
  const [saving, setSaving] = useState(false);
  const answerRef = useRef(null);                            // 템플릿을 넣은 뒤 답변 칸으로 커서 이동

  // 대시보드 "최근 문의"에서 글을 누르면 /admin/inquiries?inquiryId=12 로 들어온다
  // → 목록은 그대로 보여 주고, 그 문의 상세(답변 모달)를 바로 연다
  //   (목록의 몇 페이지에 있는지 몰라도 되게 목록에서 찾지 않고 상세 API 로 1건만 조회)
  const [searchParams] = useSearchParams();
  const inquiryIdParam = searchParams.get('inquiryId') ?? '';
  const openInquiryId = /^\d+$/.test(inquiryIdParam) ? Number(inquiryIdParam) : null;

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

  // 상태가 바뀌면(탭·대시보드 링크) 열려 있던 문의는 닫는다 (페이지는 changeStatus 에서 1페이지로)
  useEffect(() => {
    setSelected(null);
  }, [status]);

  // 상태 탭이나 페이지가 바뀌면 다시 불러오기
  useEffect(() => {
    loadInquiries(status, page, search);
  }, [status, page, search]);

  // 주소에 inquiryId 가 있으면 그 문의 상세를 연다
  useEffect(() => {
    if (!openInquiryId) return undefined;
    let live = true;
    getAdminInquiry(openInquiryId)
      .then((inquiry) => {
        if (!live) return;
        setSelected(inquiry);
        setAnswer(inquiry.answer ?? '');
      })
      .catch((e) => {
        if (!live) return;
        alert(errorText(e));            // 없는 문의 등 → 안내만 하고 목록은 그대로
        update({ inquiryId: null });
      });
    return () => {
      live = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [openInquiryId]);

  /*
   * 작성 중인 답변이 있는데 다른 문의로 옮기거나 창을 닫으면 확인을 받는다
   * (원래 답변과 같거나 비어 있으면 묻지 않음) → 실수로 다른 줄을 눌러 쓰던 답변이 날아가는 것 방지
   * @return 계속 진행해도 되면 true
   */
  const confirmDiscardAnswer = () => {
    if (!selected) return true;
    const edited = answer.trim() !== '' && answer !== (selected.answer ?? '');
    return !edited || window.confirm('작성 중인 답변이 저장되지 않았습니다. 이동하면 사라져요. 계속할까요?');
  };

  const changeStatus = (value) => {
    if (!confirmDiscardAnswer()) return;
    update({ status: value, page: 0, inquiryId: null });   // ← 탭을 바꾸면 주소의 inquiryId 도 지움
  };

  // 검색: 상태 탭은 그대로 두고 검색어만 바꿔서 1페이지부터
  const handleSearch = (e) => {
    e.preventDefault();
    if (!confirmDiscardAnswer()) return;
    update({ q: keyword.trim(), page: 0 });
    setSelected(null);
  };

  const handleReset = () => {
    if (!confirmDiscardAnswer()) return;
    setKeyword('');
    update({ q: '', page: 0 });
    setSelected(null);
  };

  const changePage = (next) => {
    if (!confirmDiscardAnswer()) return;
    setPage(next);
  };

  const selectInquiry = (inquiry) => {
    if (selected?.id === inquiry.id) return;          // 같은 문의를 다시 누르면 그대로
    if (!confirmDiscardAnswer()) return;
    setSelected(inquiry);
    setAnswer(inquiry.answer ?? ''); // 이미 답변이 있으면 불러와서 수정할 수 있게
    if (openInquiryId) update({ inquiryId: null });  // ← 대시보드에서 연 문의 대신 다른 문의를 고르면 주소에서 지움
  };

  // 템플릿 버튼: 문구가 없으면 넣고, 이미 있으면 뺀다 (규칙은 inquiryTemplates.js)
  // 빨간색 표시는 따로 기억하지 않고 "답변에 문구가 들어 있는지"로 매번 판단 → 직접 지워도 표시가 같이 풀림
  const toggleTemplate = (template) => {
    const used = hasTemplate(answer, template.body);
    const next = used
      ? removeTemplate(answer, template.body, selected.name)
      : insertTemplate(answer, template.body, selected.name);

    if (next.length > ANSWER_MAX) {
      alert(`답변은 최대 ${ANSWER_MAX.toLocaleString()}자까지 입력할 수 있습니다.`);
      return;
    }
    setAnswer(next);

    // 화면이 다시 그려진 뒤 답변 칸 맨 끝으로 커서 이동 (바로 이어서 고칠 수 있게)
    requestAnimationFrame(() => {
      const el = answerRef.current;
      if (!el) return;
      el.focus();
      el.setSelectionRange(next.length, next.length);
      el.scrollTop = el.scrollHeight;
    });
  };

  const clearAnswer = () => {
    if (answer.trim() && !window.confirm('작성한 답변을 모두 지울까요?')) return;
    setAnswer('');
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
      update({ inquiryId: null });   // ← 주소에 남아 있으면 새로고침할 때 다시 열리므로 지운다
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
    if (!confirmDiscardAnswer()) return;
    setSelected(null);
    update({ inquiryId: null });     // ← 닫은 문의가 새로고침할 때 다시 열리지 않게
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
            제목 / 내용 / 아이디 / 이름 / 이메일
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
                  <th className="text-center">작성일</th>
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
                      <td className="nowrap text-center">{formatDateTime(inquiry.createdAt)}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}

        <AdminPagination page={page} totalPages={pageInfo.totalPages} onChange={changePage} />
      </div>

      {/* 선택한 문의 상세 + 답변 (가운데 모달)
          바깥(어두운 배경)을 눌러도 닫히지 않는다 → [닫기] 버튼으로만 닫힘
          (답변을 쓰다가 글자를 드래그해서 선택할 때 마우스를 바깥에서 떼면 "바깥 클릭"이 되어 창이 닫히던 문제) */}
      {selected && (
        <div className="admin-modal-backdrop">
          <div className="admin-modal">
            <h2>{selected.title}</h2>
            <p className="admin-side-meta">
              {writerText(selected)} · {formatDateTime(selected.createdAt)} · {STATUS_LABEL[selected.status]}
            </p>

            <div className="admin-detail-content">{selected.content}</div>

            <form onSubmit={handleAnswer} className="admin-form">
              {/* 자주 쓰는 답변 (label 밖에 둬서 버튼을 눌러도 textarea 클릭으로 처리되지 않게) */}
              <div className="admin-answer-templates">
                <p className="admin-answer-templates-title">
                  자주 쓰는 답변 <span className="admin-form-help">누르면 넣고, 한 번 더 누르면 뺍니다</span>
                </p>
                <div className="admin-answer-templates-list">
                  {ANSWER_TEMPLATES.map((t) => {
                    const used = hasTemplate(answer, t.body);
                    return (
                      <button
                        key={t.key}
                        type="button"
                        className={`admin-answer-template${used ? ' is-used' : ''}`}
                        onClick={() => toggleTemplate(t)}
                        disabled={saving}
                        aria-pressed={used}
                        title={used ? '한 번 더 누르면 답변에서 뺍니다' : t.body}
                      >
                        {t.label}
                      </button>
                    );
                  })}
                </div>
              </div>
              <label>
                답변
                {selected.answeredAt && (
                  <span className="admin-form-help">마지막 답변: {formatDateTime(selected.answeredAt)}</span>
                )}
                <textarea
                  ref={answerRef}
                  value={answer}
                  onChange={(e) => setAnswer(e.target.value)}
                  rows={8}
                  maxLength={ANSWER_MAX}
                  placeholder="답변 내용을 입력해 주세요"
                />
              </label>
              <div className="admin-answer-footer">
                <button type="button" className="admin-btn admin-btn-text" onClick={clearAnswer} disabled={saving || !answer}>
                  내용 지우기
                </button>
                <span className="admin-form-help">
                  {answer.length.toLocaleString()} / {ANSWER_MAX.toLocaleString()}자
                </span>
              </div>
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