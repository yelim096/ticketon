/*
 * 공연 등록·수정 폼의 "가격 안내" 입력 (등급 + 숫자 가격 줄을 여러 개).
 *
 * 예전에는 가격 안내를 글자 칸 하나로 받아서 "무료", "미정", "아무거나" 같은 값도 저장됐다.
 * 지금은 등급 이름 + 가격(숫자만)을 줄마다 받고, 저장할 글자는 여기서 만든다.
 *   [VIP] [150000]  [R] [120000]  →  "VIP석 150,000원, R석 120,000원"
 * 이 형식은 KOPIS 가격 안내와 같아서, 회차 등록 때 SeatPriceParser 가 그대로 읽어 좌석 가격을 채운다.
 * 등급 이름을 "전석"으로 쓰면 모든 등급 같은 가격 ("전석 50,000원")
 *
 * gradeOptions: 고른 홀의 좌석 등급 [{ grade, seatCount }]
 *   - 있으면 등급 칸이 select (홀에 있는 등급 + 전석만 고를 수 있음 → 회차 등록 때 가격을 못 찾는 일이 없게)
 *   - null 이거나 빈 배열이면 (좌석 정보 없는 공연장) 예전처럼 직접 입력
 */
import { gradeLabel } from './gradeLabel';

export const MAX_PRICE = 10_000_000;            // 백엔드 AdminScheduleSeatService.MAX_PRICE 와 같게 (0 하나 더 붙이는 실수 방지)
const GRADE_PATTERN = /^[A-Za-z0-9가-힣]{1,10}$/;   // 등급 이름: 글자·숫자만 (쉼표·특수문자 X → 저장 형식이 깨지지 않게)
const ITEM_PATTERN = /([A-Za-z0-9가-힣]+?)석\s*([\d,]+)\s*원/g;   // 저장된 글자 → 줄 (SeatPriceParser 와 같은 모양)
const ALL_GRADE = '전석';

export const EMPTY_PRICE_ROW = { grade: '', price: '' };

// "VIP석" · "vip" → "VIP" (끝의 "석"은 저장할 때 붙이므로 입력에서는 뺀다) — SeatPriceParser.normalize 와 같은 규칙
export const normalizeGrade = (grade) => grade.trim().replace(/석$/, '').toUpperCase();

// 비교용 키: "전석"은 그대로, 나머지는 normalizeGrade ("일반석" → "일반", "vip" → "VIP")
const gradeKey = (grade) => (grade.trim() === ALL_GRADE ? ALL_GRADE : normalizeGrade(grade));

/*
 * 저장된 가격 안내 → 입력 줄.
 * 읽을 수 없는 예전 글자("무료" 등)면 { rows: [빈 줄], unreadable: true } → 화면에서 다시 입력하라고 안내
 */
export const parsePriceGuidance = (text) => {
  if (!text) return { rows: [{ ...EMPTY_PRICE_ROW }], unreadable: false };
  const rows = [...text.matchAll(ITEM_PATTERN)].map((m) => ({
    grade: m[1] === '전' ? ALL_GRADE : m[1],   // "전석 50,000원" 은 입력칸에 "전석"으로 보이게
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

/*
 * 입력 확인. 문제가 있으면 안내 문구, 없으면 null
 * gradeOptions 가 있으면 홀에 없는 등급(예전에 저장된 값 등)도 막는다
 */
export const validatePriceRows = (rows, gradeOptions = null) => {
  const allowed = gradeOptions?.length ? new Set(gradeOptions.map((o) => gradeKey(o.grade))) : null;
  const seen = new Set();
  for (const r of rows) {
    const hasGrade = r.grade.trim() !== '';
    const hasPrice = r.price !== '';
    if (!hasGrade && !hasPrice) continue;                     // 빈 줄은 무시
    if (!hasGrade || !hasPrice) return '가격 안내: 등급과 가격을 둘 다 입력해 주세요.';
    const grade = normalizeGrade(r.grade);
    if (!GRADE_PATTERN.test(grade)) return '가격 안내: 등급 이름은 글자·숫자만 10자까지 입력할 수 있습니다. (예: VIP, R, 1층)';
    const key = gradeKey(r.grade);
    if (allowed && key !== ALL_GRADE && !allowed.has(key)) {
      return `가격 안내: ${gradeLabel(r.grade)}은(는) 고른 홀에 없는 좌석 등급입니다. 목록에서 다시 골라 주세요.`;
    }
    if (Number(r.price) > MAX_PRICE) return `가격 안내: 가격은 ${MAX_PRICE.toLocaleString()}원 이하로 입력해 주세요.`;
    if (seen.has(key)) return `가격 안내: ${gradeLabel(r.grade)}이 두 번 입력되었습니다.`;
    seen.add(key);
  }
  return null;
};

export default function PerformancePriceFields({ rows, onChange, unreadableText, gradeOptions = null, gradesLoading = false }) {
  const useSelect = Boolean(gradeOptions?.length);

  const change = (index, patch) => onChange(rows.map((r, i) => (i === index ? { ...r, ...patch } : r)));

  // 가격은 숫자만 (붙여 넣은 "150,000" 도 쉼표를 빼고 받는다)
  const changePrice = (index, value) => {
    const digits = value.replace(/,/g, '');
    if (digits === '' || /^\d{1,8}$/.test(digits)) change(index, { price: digits === '' ? '' : String(Number(digits)) });
  };

  const add = () => onChange([...rows, { ...EMPTY_PRICE_ROW }]);
  const remove = (index) => onChange(rows.length === 1 ? [{ ...EMPTY_PRICE_ROW }] : rows.filter((_, i) => i !== index));

  // 홀의 등급마다 한 줄씩 (이미 입력한 가격은 그대로 살림). "전석" 줄이 있으면 그 가격을 빈칸에 채워 줌
  const fillAllGrades = () => {
    const priceByKey = new Map(rows.filter((r) => r.grade.trim()).map((r) => [gradeKey(r.grade), r.price]));
    const allPrice = priceByKey.get(ALL_GRADE) ?? '';
    onChange(gradeOptions.map((o) => ({
      grade: normalizeGrade(o.grade),
      price: priceByKey.get(gradeKey(o.grade)) ?? allPrice,
    })));
  };

  const usedKeys = new Set(rows.filter((r) => r.grade.trim()).map((r) => gradeKey(r.grade)));
  const optionKeys = new Set((gradeOptions ?? []).map((o) => gradeKey(o.grade)));

  // 가격이 정해지지 않은 등급 (전석 줄이 있으면 전부 정해진 것으로 봄)
  const pricedKeys = new Set(rows.filter((r) => r.grade.trim() && r.price !== '').map((r) => gradeKey(r.grade)));
  const missing = useSelect && !pricedKeys.has(ALL_GRADE)
    ? gradeOptions.filter((o) => !pricedKeys.has(gradeKey(o.grade)))
    : [];

  const preview = toPriceGuidance(rows);

  return (
    <div className="admin-field">
      <span>가격 안내</span>
      {gradesLoading && <p className="admin-form-help">홀 좌석 등급을 불러오는 중...</p>}

      {rows.map((row, index) => {
        const key = row.grade.trim() ? gradeKey(row.grade) : '';
        const unknown = useSelect && key && key !== ALL_GRADE && !optionKeys.has(key);   // 예전 값: 홀에 없는 등급
        return (
          <div className="admin-price-row" key={index}>
            <label>
              <span className="sr-only">{index + 1}번째 등급</span>
              {useSelect ? (
                <select
                  value={key}
                  onChange={(e) => change(index, { grade: e.target.value })}
                  aria-invalid={unknown || undefined}
                >
                  <option value="">등급 선택</option>
                  {gradeOptions.map((o) => {
                    const k = gradeKey(o.grade);
                    return (
                      <option key={k} value={k} disabled={k !== key && usedKeys.has(k)}>
                        {gradeLabel(o.grade)} · {o.seatCount.toLocaleString()}석
                      </option>
                    );
                  })}
                  <option value={ALL_GRADE} disabled={key !== ALL_GRADE && usedKeys.has(ALL_GRADE)}>
                    전석 (모든 등급 같은 가격)
                  </option>
                  {unknown && <option value={key}>{gradeLabel(row.grade)} (이 홀에 없는 등급)</option>}
                </select>
              ) : (
                <input
                  value={row.grade}
                  onChange={(e) => change(index, { grade: e.target.value })}
                  maxLength={11}
                  placeholder="등급 (예: VIP, R, 전석)"
                />
              )}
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
        );
      })}

      <div className="admin-price-actions">
        <button
          type="button"
          className="admin-btn admin-btn-outline"
          onClick={add}
          disabled={rows.length >= (useSelect ? gradeOptions.length + 1 : 10)}
        >
          + 등급 추가
        </button>
        {useSelect && (
          <button type="button" className="admin-btn" onClick={fillAllGrades}>
            홀 등급 모두 불러오기
          </button>
        )}
      </div>

      {missing.length > 0 && (
        <p className="admin-form-help">
          가격이 없는 등급: {missing.map((o) => gradeLabel(o.grade)).join(', ')} — 회차 등록 때 직접 입력해야 합니다.
        </p>
      )}
      {!gradesLoading && gradeOptions && gradeOptions.length === 0 && (
        <p className="admin-form-help">이 공연장은 좌석 정보가 없어 등급을 직접 입력합니다.</p>
      )}
      {unreadableText && (
        <p className="admin-form-help admin-error">
          기존 가격 안내 "{unreadableText}"는 형식을 읽을 수 없어 다시 입력해야 합니다. (비워 두면 가격 안내 없이 저장)
        </p>
      )}
      <p className="admin-form-help">저장될 문구: {preview ?? '(없음)'}</p>
    </div>
  );
}