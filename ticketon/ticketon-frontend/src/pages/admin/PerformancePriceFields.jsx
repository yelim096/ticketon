/*
 * 공연 등록·수정 폼의 "가격 안내" 입력 (등급 + 숫자 가격 줄을 여러 개).
 *
 * 예전에는 가격 안내를 글자 칸 하나로 받아서 "무료", "미정", "아무거나" 같은 값도 저장됐다.
 * 지금은 등급 이름 + 가격(숫자만)을 줄마다 받고, 저장할 글자는 여기서 만든다.
 *   [VIP] [150000]  [R] [120000]  →  "VIP석 150,000원, R석 120,000원"
 * 이 형식은 KOPIS 가격 안내와 같아서, 회차 등록 때 SeatPriceParser 가 그대로 읽어 좌석 가격을 채운다.
 * 등급 이름을 "전석"으로 쓰면 모든 등급 같은 가격 ("전석 50,000원")
 */

export const MAX_PRICE = 10_000_000;            // 백엔드 AdminScheduleSeatService.MAX_PRICE 와 같게 (0 하나 더 붙이는 실수 방지)
const GRADE_PATTERN = /^[A-Za-z0-9가-힣]{1,10}$/;   // 등급 이름: 글자·숫자만 (쉼표·특수문자 X → 저장 형식이 깨지지 않게)
const ITEM_PATTERN = /([A-Za-z0-9가-힣]+?)석\s*([\d,]+)\s*원/g;   // 저장된 글자 → 줄 (SeatPriceParser 와 같은 모양)

export const EMPTY_PRICE_ROW = { grade: '', price: '' };

// "VIP석" · "vip" → "VIP" (끝의 "석"은 저장할 때 붙이므로 입력에서는 뺀다)
const normalizeGrade = (grade) => grade.trim().replace(/석$/, '').toUpperCase();

/*
 * 저장된 가격 안내 → 입력 줄.
 * 읽을 수 없는 예전 글자("무료" 등)면 { rows: [빈 줄], unreadable: true } → 화면에서 다시 입력하라고 안내
 */
export const parsePriceGuidance = (text) => {
  if (!text) return { rows: [{ ...EMPTY_PRICE_ROW }], unreadable: false };
  const rows = [...text.matchAll(ITEM_PATTERN)].map((m) => ({
    grade: m[1] === '전' ? '전석' : m[1],   // "전석 50,000원" 은 입력칸에 "전석"으로 보이게
    price: m[2].replace(/,/g, ''),
  }));
  return rows.length > 0
    ? { rows, unreadable: false }
    : { rows: [{ ...EMPTY_PRICE_ROW }], unreadable: true };
};

/* 입력 줄 → 저장할 글자 (빈 줄은 건너뜀, 하나도 없으면 null) */
export const toPriceGuidance = (rows) => {
  const items = rows
    .filter((r) => r.grade.trim() && r.price !== '')
    .map((r) => `${normalizeGrade(r.grade)}석 ${Number(r.price).toLocaleString('ko-KR')}원`);
  return items.length > 0 ? items.join(', ') : null;
};

/* 입력 확인. 문제가 있으면 안내 문구, 없으면 null */
export const validatePriceRows = (rows) => {
  const seen = new Set();
  for (const r of rows) {
    const hasGrade = r.grade.trim() !== '';
    const hasPrice = r.price !== '';
    if (!hasGrade && !hasPrice) continue;                     // 빈 줄은 무시
    if (!hasGrade || !hasPrice) return '가격 안내: 등급과 가격을 둘 다 입력해 주세요.';
    const grade = normalizeGrade(r.grade);
    if (!GRADE_PATTERN.test(grade)) return '가격 안내: 등급 이름은 글자·숫자만 10자까지 입력할 수 있습니다. (예: VIP, R, 1층)';
    if (Number(r.price) > MAX_PRICE) return `가격 안내: 가격은 ${MAX_PRICE.toLocaleString()}원 이하로 입력해 주세요.`;
    if (seen.has(grade)) return `가격 안내: ${grade}석이 두 번 입력되었습니다.`;
    seen.add(grade);
  }
  return null;
};

export default function PerformancePriceFields({ rows, onChange, unreadableText }) {
  const change = (index, patch) => onChange(rows.map((r, i) => (i === index ? { ...r, ...patch } : r)));

  // 가격은 숫자만 (붙여 넣은 "150,000" 도 쉼표를 빼고 받는다)
  const changePrice = (index, value) => {
    const digits = value.replace(/,/g, '');
    if (digits === '' || /^\d{1,8}$/.test(digits)) change(index, { price: digits === '' ? '' : String(Number(digits)) });
  };

  const add = () => onChange([...rows, { ...EMPTY_PRICE_ROW }]);
  const remove = (index) => onChange(rows.length === 1 ? [{ ...EMPTY_PRICE_ROW }] : rows.filter((_, i) => i !== index));

  const preview = toPriceGuidance(rows);

  return (
    <div className="admin-field">
      <span>가격 안내</span>
      {rows.map((row, index) => (
        <div className="admin-price-row" key={index}>
          <label>
            <span className="sr-only">{index + 1}번째 등급</span>
            <input
              value={row.grade}
              onChange={(e) => change(index, { grade: e.target.value })}
              maxLength={11}
              placeholder="등급 (예: VIP, R, 전석)"
            />
          </label>
          <label>
            <span className="sr-only">{index + 1}번째 가격</span>
            <input
              inputMode="numeric"
              value={row.price === '' ? '' : Number(row.price).toLocaleString('ko-KR')}
              onChange={(e) => changePrice(index, e.target.value)}
              placeholder="가격 (숫자만)"
            />
          </label>
          <button type="button" className="admin-btn admin-btn-text" onClick={() => remove(index)} aria-label={`${index + 1}번째 가격 삭제`}>
            ✕
          </button>
        </div>
      ))}
      <button type="button" className="admin-btn admin-btn-outline" onClick={add} disabled={rows.length >= 10}>
        + 등급 추가
      </button>
      {unreadableText && (
        <p className="admin-form-help admin-error">
          기존 가격 안내 "{unreadableText}"는 형식을 읽을 수 없어 다시 입력해야 합니다. (비워 두면 가격 안내 없이 저장)
        </p>
      )}
      <p className="admin-form-help">저장될 문구: {preview ?? '(없음)'}</p>
    </div>
  );
}