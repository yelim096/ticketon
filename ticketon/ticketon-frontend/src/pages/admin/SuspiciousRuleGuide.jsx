import { useEffect, useRef } from 'react';

/*
의심 예매 "판단 기준 자세히" 모달
- 기준 숫자(threshold)는 서버 rules 값을 그대로 씀 → 기준을 바꿀 땐 백엔드 SuspiciousType 만 고치면 됨
- 여기에는 화면에 보여줄 긴 설명만 둔다 (n = 기준값)
*/
const GUIDE = {
  MANY_BOOKINGS: {
    counts: (n) => `선택한 기간에 이 회원이 만든 예매 건수입니다. 결제 대기·확정·취소·만료 상태를 모두 1건으로 셉니다. 좌석 수가 아니라 예매 건수이며, ${n}건 이상이면 해당됩니다.`,
    example: (n) => `최근 7일 동안 예매 ${n + 2}건 (확정 3건, 본인 취소 4건, 만료 ${n - 5}건)`,
    normal: '여러 공연을 자주 보는 회원이거나, 기간을 30일처럼 길게 잡으면 정상 회원도 해당될 수 있습니다.',
    check: '[예매 내역]에서 예매가 같은 공연·회차에 몰려 있는지, 확정 없이 취소·만료만 반복되는지 확인하세요.',
  },
  REPEAT_CANCEL: {
    counts: (n) => `회원 본인이 취소한 예매와, 결제 기한이 지나 자동으로 만료된 예매를 합친 수입니다. ${n}건 이상이면 해당됩니다. 관리자가 취소한 예매나 회차 취소로 환불된 예매는 세지 않습니다.`,
    example: () => '본인 취소 2건 + 결제하지 않아 만료 3건 = 5건',
    normal: '결제 오류로 여러 번 다시 시도했거나, 일정이 바뀌어 취소한 경우일 수 있습니다.',
    check: '좌석을 잡아 두고 결제하지 않는 일이 반복되면 다른 회원이 그 좌석을 살 수 없습니다. 같은 회차를 반복해서 잡았는지 확인하세요.',
  },
  BURST: {
    counts: (n) => `선택한 기간 안의 아무 10분 동안 만든 예매 수 중 가장 많은 값입니다. 취소·미결제 예매도 포함하며, ${n}건 이상이면 해당됩니다.`,
    example: (n) => `19:00 ~ 19:10 사이에 예매 ${n}건`,
    normal: '결제에 실패해서 처음부터 다시 예매한 경우일 수 있습니다.',
    check: '사람이 직접 하기 어려운 속도라면 매크로 사용을 의심할 수 있습니다. [예매 내역]에서 예매 시각 간격을 확인하세요.',
  },
};

export default function SuspiciousRuleGuide({ rules, from, to, onClose }) {
  const closeRef = useRef(null);

  // 열리면 닫기 버튼에 포커스, Esc 로 닫기 (키보드 사용자)
  useEffect(() => {
    closeRef.current?.focus();
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <div className="admin-modal-backdrop" onClick={onClose}>
      <div
        className="admin-modal admin-modal-wide admin-rule-guide"
        role="dialog"
        aria-modal="true"
        aria-labelledby="rule-guide-title"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id="rule-guide-title">의심 예매 판단 기준</h2>

        <ul className="admin-rule-guide-common">
          <li>
            <strong>선택한 기간</strong>({from} ~ {to})에 <strong>만든 예매</strong>만 봅니다.
            공연 날짜나 결제 시각이 아니라 예매를 만든 시각 기준입니다. (시작일 0시 ~ 마지막 날 24시)
          </li>
          <li>아래 기준 중 <strong>하나라도</strong> 해당하면 목록에 나옵니다. 관리자 계정은 제외합니다.</li>
          <li>목록에 나왔다고 자동으로 정지되지는 않습니다. 관리자가 예매 내역을 확인한 뒤 판단해 주세요.</li>
          <li>기간은 최대 31일, 목록은 사유가 많은 순 → 예매가 많은 순으로 최대 100명까지 보여 줍니다.</li>
        </ul>

        {rules.map((r) => {
          const g = GUIDE[r.type];
          return (
            <section key={r.type} className="admin-rule-guide-item">
              <h3>
                <span className="status-badge badge-suspicious">{r.label}</span>
                <span>{r.description}</span>
              </h3>
              {g ? (
                <dl>
                  <dt>무엇을 세나요</dt>
                  <dd>{g.counts(r.threshold)}</dd>
                  <dt>예시</dt>
                  <dd>{g.example(r.threshold)}</dd>
                  <dt>정상일 수 있는 경우</dt>
                  <dd>{g.normal}</dd>
                  <dt>확인 방법</dt>
                  <dd>{g.check}</dd>
                </dl>
              ) : (
                // 서버에 새 기준이 생겼는데 여기 설명이 아직 없을 때 → 한 줄 설명만
                <p className="admin-form-help">{r.description}</p>
              )}
            </section>
          );
        })}

        <div className="admin-form-actions">
          <button ref={closeRef} type="button" className="admin-btn admin-btn-primary" onClick={onClose}>
            닫기
          </button>
        </div>
      </div>
    </div>
  );
}