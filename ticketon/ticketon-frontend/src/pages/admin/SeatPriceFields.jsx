/*
 * 회차 등록·일괄 등록 폼의 "좌석 등급별 가격" 칸.
 * 서버 GET /admin/performances/{id}/seat-prices 결과(info)를 받아
 *   - 좌석을 만들 홀 이름과 등급별 좌석 수를 보여 주고
 *   - 공연 가격 안내에서 읽은 가격을 미리 채운다 (못 읽은 등급은 빈칸 → 관리자가 입력)
 */
import { gradeLabel } from './gradeLabel';

// info → 입력칸 처음 값 { VIP: 150000, R: '' }
export const initialPrices = (info) =>
  Object.fromEntries((info?.grades ?? []).map((g) => [g.grade, g.autoPrice ?? '']));

// 입력칸 값 → 서버로 보낼 { VIP: 150000 } (빈칸은 빼고 보냄 → 서버가 가격 안내에서 다시 찾음)
export const toSeatPriceRequest = (prices) =>
  Object.fromEntries(
    Object.entries(prices)
      .filter(([, value]) => value !== '' && value !== null && value !== undefined)
      .map(([grade, value]) => [grade, Number(value)]),
  );

// 가격이 비어 있는 등급 이름 목록 (등록 전 화면에서 먼저 확인)
export const missingGrades = (info, prices) =>
  (info?.grades ?? []).filter((g) => prices[g.grade] === '' || prices[g.grade] === undefined).map((g) => g.grade);

// 회차 수정: 지금 가격과 달라진 등급만 { VIP: 160000 } (빈칸 = 그대로 두기)
export const changedPrices = (info, prices) =>
  Object.fromEntries(
    (info?.grades ?? [])
      .filter((g) => prices[g.grade] !== '' && prices[g.grade] !== undefined)
      .filter((g) => Number(prices[g.grade]) !== g.autoPrice)
      .map((g) => [g.grade, Number(prices[g.grade])]),
  );

export default function SeatPriceFields({ info, error, prices, onChange, mode = 'create' }) {
  const isEdit = mode === 'edit';
  if (error) {
    return <p className="admin-seat-price-note admin-error">좌석 정보를 확인할 수 없습니다. {error}</p>;
  }
  if (!info) {
    return <p className="admin-seat-price-note">좌석 정보를 불러오는 중...</p>;
  }

  if (!info.placeId) {
    return (
      <p className="admin-seat-price-note">
        {isEdit ? '이 회차는 좌석이 없어 가격을 바꿀 수 없습니다.' : '이 공연장은 좌석 정보가 없어 좌석 없이 회차만 등록됩니다.'}
      </p>
    );
  }

  return (
    <fieldset className="admin-seat-price">
      <legend>
        좌석 가격 <small>{info.placeName} · 총 {info.totalSeats.toLocaleString()}석</small>
      </legend>
      {info.priceGuidance && <p className="admin-seat-price-guide">가격 안내: {info.priceGuidance}</p>}

      <table className="admin-seat-price-table">
        <tbody>
          {info.grades.map((g) => {
            const value = prices[g.grade] ?? '';
            const isAuto = g.autoPrice !== null && Number(value) === g.autoPrice && value !== '';
            return (
              <tr key={g.grade}>
                <th scope="row">{gradeLabel(g.grade)}</th>
                <td className="admin-seat-price-count">{g.seatCount.toLocaleString()}석</td>
                <td>
                  {/* 입력칸 + '원' 을 한 줄로 묶음 (공통 input 규칙의 width: 100% 를 덮어씀) */}
                  <div className="admin-seat-price-input">
                    <input
                      type="number"
                      min={0}
                      max={10000000}
                      step={1000}
                      value={value}
                      placeholder="가격 입력"
                      aria-label={`${gradeLabel(g.grade)} 가격`}
                      onChange={(e) => onChange(g.grade, e.target.value)}
                    />
                    <span>원</span>
                  </div>
                </td>
                <td className="admin-seat-price-state">
                  {isEdit
                    ? value !== '' && Number(value) !== g.autoPrice && <span className="admin-badge status-waiting">변경</span>
                    : value === ''
                      ? <span className="admin-badge status-waiting">입력 필요</span>
                      : isAuto && <span className="admin-badge">자동</span>}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
      <p className="admin-form-help">
        {isEdit && '바꾼 등급만 저장됩니다. 빈칸으로 두면 지금 가격이 그대로 유지됩니다. '}
        휠체어석은 예매할 때 등급 가격의 50%가 자동으로 적용됩니다.
      </p>
    </fieldset>
  );
}