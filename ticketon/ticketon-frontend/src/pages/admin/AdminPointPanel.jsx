import { useEffect, useRef, useState } from 'react';
import { getAdminMemberPoints, grantPoint, revokePoint } from '../../services/adminService';
import { errorText, formatDateTime } from '../../api/api';
import './Admin.css';

/*
 * 회원 상세(곽예림 님 MemberEdit admin) 오른쪽에 들어가는 "포인트" 카드.
 * - memberId        : 회원 번호
 * - disabled        : 탈퇴 회원이면 true → 지급·회수 폼을 숨김 (이력은 보임)
 * - onBalanceChange : 지급·회수 후 새 잔액을 알려줌 → MemberEdit 의 요약(보유 포인트)도 같이 갱신
 */
const PAGE_SIZE = 3; 
const AMOUNT_MAX = 1_000_000;
const REASON_MAX = 300;

const TYPE_LABEL = {
  SIGNUP: '가입 축하',
  USE: '예매 사용',
  REFUND: '취소 복구',
  BOOKING_EARN: '관람 후 적립',
  ADMIN_GRANT: '관리자 지급',
  ADMIN_REVOKE: '관리자 회수',
};

const MODES = [
  { value: 'grant', label: '지급' },
  { value: 'revoke', label: '회수' },
];

const EMPTY_FORM = { amount: '', reason: '' };

const point = (v) => `${Number(v ?? 0).toLocaleString()}P`;

/*
 * 포인트 입력값 정리: 숫자만 남기고(-, +, 소수점, e 는 지움) 최대값을 넘으면 최대값으로
 * (예매 관리의 취소 수수료 입력칸과 같은 방식) '-500' → '500', '00300' → '300', 빈칸은 그대로 빈칸
 */
const amountInputOf = (raw, max) => {
  const digits = String(raw).replace(/\D/g, '').replace(/^0+(?=\d)/, '');
  if (digits === '') return '';
  return String(Math.min(Number(digits), max));
};
// 이력 금액: +1,000P / -1,000P
const signedPoint = (v) => `${Number(v) > 0 ? '+' : ''}${point(v)}`;

export default function AdminPointPanel({ memberId, disabled = false, onBalanceChange }) {
  const [balance, setBalance] = useState(0);
  const [items, setItems] = useState([]);       // 지금까지 불러온 이력 (더보기로 계속 이어 붙임)
  const [page, setPage] = useState(0);          // 마지막으로 불러온 페이지 번호
  const [totalPages, setTotalPages] = useState(0);
  const [totalCount, setTotalCount] = useState(0);
  const [loading, setLoading] = useState(true);     
  const [loadingMore, setLoadingMore] = useState(false); // 더보기 불러오는 중
  const [error, setError] = useState('');

  const [mode, setMode] = useState('grant');
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  // 지급·회수 후 이력을 처음부터 다시 불러오기 위한 값
  const [reloadKey, setReloadKey] = useState(0);

  // 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록 (BookingManage 와 같은 방식)
  const requestIdRef = useRef(0);

  // 한 페이지 불러오기. append=true 면 기존 목록 뒤에 붙이고(더보기), false 면 새로 채운다(처음·지급 후)
  const loadPage = async (pageToLoad, append) => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;
    const setBusy = append ? setLoadingMore : setLoading;

    try {
      setBusy(true);
      setError('');
      const data = await getAdminMemberPoints(memberId, { page: pageToLoad, size: PAGE_SIZE });
      if (!isLatest()) return;

      const { content, page: pageInfo } = data.histories;
      setBalance(data.pointBalance);
      // 더보기 사이에 다른 관리자가 지급하면 한 칸씩 밀려 같은 이력이 또 올 수 있어서 ID로 중복 제거
      setItems((prev) => {
        if (!append) return content;
        const seen = new Set(prev.map((h) => h.pointHistoryId));
        return [...prev, ...content.filter((h) => !seen.has(h.pointHistoryId))];
      });
      setPage(pageToLoad);
      setTotalPages(pageInfo.totalPages);
      setTotalCount(pageInfo.totalElements);
    } catch (e) {
      if (isLatest()) {
        if (append) alert(errorText(e));   // 더보기 실패는 목록은 그대로 두고 알림만
        else setError(errorText(e));
      }
    } finally {
      if (isLatest()) setBusy(false);
    }
  };

  // 처음 열 때 · 회원이 바뀔 때 · 지급/회수 후 
  useEffect(() => {
    loadPage(0, false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [memberId, reloadKey]);

  // 한 번에 넣을 수 있는 최대값: 회수는 보유 포인트까지, 지급은 1,000,000P 까지
  const maxAmount = mode === 'revoke' ? Math.min(balance, AMOUNT_MAX) : AMOUNT_MAX;

  // 지급 ↔ 회수를 바꾸면 이미 쓴 값도 새 최대값에 맞춘다 (회수로 바꿨는데 보유 포인트보다 크면 줄임)
  const changeMode = (value) => {
    setMode(value);
    const max = value === 'revoke' ? Math.min(balance, AMOUNT_MAX) : AMOUNT_MAX;
    setForm((prev) => ({ ...prev, amount: amountInputOf(prev.amount, max) }));
  };

  const hasMore = page + 1 < totalPages;
  const expanded = items.length > PAGE_SIZE;

  const handleMore = () => loadPage(page + 1, true);

  const handleFold = () => {
    setItems((prev) => prev.slice(0, PAGE_SIZE));
    setPage(0);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const amount = Number(form.amount);
    const reason = form.reason.trim();
    const isRevoke = mode === 'revoke';

    if (!Number.isInteger(amount) || amount < 1 || amount > AMOUNT_MAX) {
      alert(`포인트는 1 ~ ${point(AMOUNT_MAX)} 사이로 입력해 주세요.`);
      return;
    }
    if (isRevoke && amount > balance) {
      alert(`보유 포인트(${point(balance)})보다 많이 회수할 수 없습니다.`);
      return;
    }
    if (!reason) {
      alert('사유를 입력해 주세요.');
      return;
    }

    const after = isRevoke ? balance - amount : balance + amount;
    const message = `${point(amount)}를 ${isRevoke ? '회수' : '지급'}할까요?\n${point(balance)} → ${point(after)}`;
    if (!window.confirm(message)) return;

    try {
      setSaving(true);
      const saved = isRevoke
        ? await revokePoint(memberId, { amount, reason })
        : await grantPoint(memberId, { amount, reason });

      setBalance(saved.balanceAfter);
      onBalanceChange?.(saved.balanceAfter);   // MemberEdit 의 "보유 포인트"도 갱신
      setForm(EMPTY_FORM);
      setReloadKey((key) => key + 1);          // 새 이력이 맨 위에 오므로 첫 5개부터 다시
    } catch (err) {
      alert(errorText(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="admin-card admin-point">
      <div className="admin-card-header">
        <h2 className="admin-card-title">포인트</h2>
        <strong className="admin-point-balance">{point(balance)}</strong>
      </div>

      <div className="admin-card-body">
        {!disabled && (
          <form className="admin-form admin-point-form" onSubmit={handleSubmit}>
            {/* 지급 / 회수 선택 */}
            <div className="admin-point-modes" role="radiogroup" aria-label="지급 또는 회수">
              {MODES.map((m) => (
                <button
                  key={m.value}
                  type="button"
                  role="radio"
                  aria-checked={mode === m.value}
                  className={`admin-btn ${mode === m.value ? 'is-active' : ''}`}
                  onClick={() => changeMode(m.value)}
                >
                  {m.label}
                </button>
              ))}
            </div>
            <label>
              포인트
              <input
                type="text"
                inputMode="numeric"
                value={form.amount}
                onChange={(e) => setForm({ ...form, amount: amountInputOf(e.target.value, maxAmount) })}
                placeholder="예) 1000"
              />
              <small className="booking-fee-max">최대 {point(maxAmount)}</small>
            </label>
            <label>
              사유
              <input
                value={form.reason}
                maxLength={REASON_MAX}
                onChange={(e) => setForm({ ...form, reason: e.target.value })}
                placeholder={mode === 'revoke' ? '예) 중복 지급 회수' : '예) 이벤트 당첨, 불편 보상'}
              />
            </label>
            <button type="submit" className="admin-btn admin-btn-primary admin-btn-lg" disabled={saving}>
              {saving ? '처리 중...' : mode === 'revoke' ? '포인트 회수' : '포인트 지급'}
            </button>
          </form>
        )}

        <h3 className="admin-section-title">
          이력 {totalCount > 0 && <small className="cell-sub">{totalCount.toLocaleString()}건</small>}
        </h3>
        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}
        {!loading && !error && (
          items.length === 0 ? (
            <p className="admin-empty">포인트 이력이 없습니다.</p>
          ) : (
            <ul className="admin-point-history">
              {items.map((h) => (
                <li key={h.pointHistoryId}>
                  <div>
                    <span className="cell-main">{TYPE_LABEL[h.type] ?? h.type}</span>
                    <span className="cell-sub">{h.description || '-'}</span>
                    <span className="cell-sub">{formatDateTime(h.createdAt)}</span>
                  </div>
                  <div className="admin-point-history-right">
                    <strong className={Number(h.amount) < 0 ? 'is-minus' : 'is-plus'}>{signedPoint(h.amount)}</strong>
                    <span className="cell-sub">잔액 {point(h.balanceAfter)}</span>
                  </div>
                </li>
              ))}
            </ul>
          )
        )}

        {/* 더보기 / 접기 */}
        {!loading && !error && (hasMore || expanded) && (
          <div className="admin-point-more">
            {hasMore && (
              <button type="button" className="admin-btn" onClick={handleMore} disabled={loadingMore}>
                {loadingMore ? '불러오는 중...' : `더보기 (${items.length} / ${totalCount})`}
              </button>
            )}
            {expanded && (
              <button type="button" className="admin-btn admin-btn-text" onClick={handleFold} disabled={loadingMore}>
                접기
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
}