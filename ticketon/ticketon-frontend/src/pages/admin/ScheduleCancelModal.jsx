import { useEffect, useRef, useState } from 'react';
import { errorText, formatDateTime } from '../../api/api';
import { getScheduleCancelPreview, cancelScheduleWithRefund, refreshAdminBadges } from '../../services/adminService';

/*
 * 예매가 있는 회차 취소 모달 (회차 관리 → [취소] 를 눌렀는데 예매가 있을 때, 또는 취소된 회차의 [환불 확인]).
 * 1) 서버에서 "환불될 확정 예매 수·금액 / 바로 취소될 결제 대기 / 이미 입장한 예매"를 받아 보여 준다
 * 2) 사유를 입력하고 [회차 취소 및 전액 환불] → 결과(환불 완료·실패 목록)를 보여 준다
 * 3) 실패한 예매가 있으면 [다시 시도] (같은 API — 남은 확정 예매만 다시 환불)
 */

const REASON_MAX = 180;   // 백엔드 AdminScheduleCancelRequest.reason @Size(max = 180) 과 같게

export default function ScheduleCancelModal({ schedule, onClose, onDone }) {
  const [preview, setPreview] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [reason, setReason] = useState('');
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const busyRef = useRef(false);   // 빠른 두 번 클릭 방지
  const changedRef = useRef(false);   // 한 번이라도 처리했으면 닫을 때 목록 새로고침

  const loadPreview = () =>
    getScheduleCancelPreview(schedule.scheduleId)
      .then(setPreview)
      .catch((e) => setLoadError(errorText(e)));

  useEffect(() => {
    loadPreview();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [schedule.scheduleId]);

  const alreadyCancelled = schedule.status === 'CANCELLED';
  const nothingToDo = preview && preview.confirmedCount === 0 && preview.pendingCount === 0;

  const run = async () => {
    if (busyRef.current) return;
    const text = reason.trim();
    if (!text) {
      alert('취소 사유를 입력해 주세요.');
      return;
    }
    const confirmText = alreadyCancelled
      ? `남은 확정 예매 ${preview.confirmedCount}건을 다시 환불할까요?`
      : `${formatDateTime(schedule.startAt)} 회차를 취소하고 확정 예매 ${preview.confirmedCount}건을 전액 환불할까요?\n` +
        '취소한 회차는 되돌릴 수 없고, 환불은 결제사에 바로 요청됩니다.';
    if (!window.confirm(confirmText)) return;

    busyRef.current = true;
    setBusy(true);
    try {
      const data = await cancelScheduleWithRefund(schedule.scheduleId, text);
      changedRef.current = true;
      setResult(data);
      refreshAdminBadges();   // 사이드바 "환불 대기" 숫자 다시 불러오기
      await loadPreview();    // 남은 예매 수 갱신 (실패가 있으면 [다시 시도] 에 쓰임)
    } catch (e) {
      // 응답을 못 받은 경우(시간 초과·네트워크): 서버는 환불을 계속 진행 중일 수 있다
      if (!e.response) {
        changedRef.current = true;
        alert('응답이 늦어 결과를 받지 못했습니다. 서버에서는 환불이 계속 진행 중일 수 있어요.\n' +
              '잠시 후 남은 예매 수를 확인하고, 남아 있으면 [다시 시도]를 눌러 주세요. (이미 환불된 예매는 다시 환불되지 않습니다)');
        await loadPreview().catch(() => {});
      } else {
        alert('회차 취소에 실패했습니다. ' + errorText(e));
      }
    } finally {
      busyRef.current = false;
      setBusy(false);
    }
  };

  const close = () => {
    if (busy) return;
    if (changedRef.current) onDone();
    else onClose();
  };

  return (
    <div className="admin-modal-backdrop" onClick={close}>
      <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
        <h2>{alreadyCancelled ? '취소된 회차 환불' : '예매가 있는 회차 취소'}</h2>
        <p className="admin-form-help">
          {formatDateTime(schedule.startAt)} 회차 (회차 ID {schedule.scheduleId})
        </p>

        {loadError && <p className="admin-message admin-error">{loadError}</p>}
        {!preview && !loadError && <p className="admin-message">불러오는 중...</p>}

        {preview && (
          <dl className="admin-dl admin-cancel-summary">
            <dt>확정 예매</dt>
            <dd>
              <strong>{preview.confirmedCount}건</strong>
              {preview.confirmedCount > 0 && <> · 전액 환불 {Number(preview.refundAmount).toLocaleString()}원</>}
            </dd>
            <dt>결제 대기</dt>
            <dd>{preview.pendingCount}건 {preview.pendingCount > 0 && '· 결제 전이라 바로 취소'}</dd>
            {preview.usedTicketBookings > 0 && (
              <>
                <dt>이미 입장</dt>
                <dd className="admin-error">
                  {preview.usedTicketBookings}건 · 입장한 티켓이 있어 환불할 수 없습니다 (예매 관리에서 따로 처리)
                </dd>
              </>
            )}
          </dl>
        )}

        {/* 처리 결과 */}
        {result && (
          <div className="admin-cancel-result">
            <p>
              결제 대기 취소 <strong>{result.pendingCancelled}건</strong> · 환불 완료 <strong>{result.refunded}건</strong>
              {result.failures.length > 0 && (
                <> · 실패 <strong className="admin-error">{result.failures.length}건</strong></>
              )}
            </p>
            {result.failures.length > 0 && (
              <ul className="admin-cancel-failures">
                {result.failures.map((f) => (
                  <li key={f.bookingId}>
                    <span>예매 #{f.bookingId}</span>
                    <span className="admin-error">{f.message}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}

        {nothingToDo && !result && (
          <p className="admin-message">
            {alreadyCancelled ? '환불할 예매가 남아 있지 않습니다.' : '예매가 없는 회차입니다. 목록에서 다시 취소해 주세요.'}
          </p>
        )}

        {preview && !nothingToDo && (
          <form className="admin-form" onSubmit={(e) => { e.preventDefault(); run(); }}>
            <label>
              취소 사유 (환불 사유로 결제사에 함께 전달됩니다)
              <textarea
                rows={2}
                maxLength={REASON_MAX}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="예) 출연진 사정으로 공연이 취소되었습니다."
              />
            </label>
            <p className="admin-form-help">{reason.length} / {REASON_MAX}자 · 수수료 없이 전액 환불합니다.</p>
          </form>
        )}

        <div className="admin-form-actions">
          <button type="button" className="admin-btn" onClick={close} disabled={busy}>
            닫기
          </button>
          {preview && !nothingToDo && (
            <button type="button" className="admin-btn admin-btn-primary" onClick={run} disabled={busy}>
              {busy
                ? '처리 중...'
                : result || alreadyCancelled
                  ? `남은 ${preview.confirmedCount}건 다시 시도`
                  : '회차 취소 및 전액 환불'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}