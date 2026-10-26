import { useState } from 'react';
import { useWidth, barPath, niceMax, compactWon } from './DashboardCharts';

/*
매출 통계 차트 (대시보드와 같이 차트 라이브러리 없이 SVG·HTML로 그림)
- SalesTrendChart : 기간 안 일별·월별 막대 (순매출 / 예매 건수를 탭으로 전환)
  → 기간이 길면(최대 366일) 막대가 많아지므로 x축 글자는 겹치지 않게 몇 칸씩 건너뛰며 표시
  → 가장 높은 막대만 진한 빨강으로 강조. 마우스를 올리면 그날(달)의 결제·환불·순매출·예매 말풍선
- ShareList : 장르별·결제수단별 순매출 비중 (대시보드 장르 차트와 같은 순위 + 얇은 막대)
*/

const H = 220;
const PAD = { top: 24, right: 4, bottom: 26, left: 44 };
const BAR_MAX = 16;    // 막대 최대 두께
const TICKS = 4;
const LABEL_GAP = 52;  // x축 글자 하나에 필요한 가로 길이(px). 칸이 이보다 좁으면 글자를 건너뜀

const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;
const count = (v) => `${Number(v ?? 0).toLocaleString()}건`;

// x축 글자: '2026-10-26' → '10.26', '2026-10' → '10월'
const axisLabel = (label, unit) => {
  const [, m, d] = label.split('-').map(Number);
  return unit === 'MONTH' ? `${m}월` : `${m}.${d}`;
};

// 말풍선 제목: '2026-10-26' → '2026.10.26', '2026-10' → '2026년 10월'
const fullLabel = (label, unit) => {
  const [y, m, d] = label.split('-').map(Number);
  return unit === 'MONTH' ? `${y}년 ${m}월` : `${y}.${m}.${d}`;
};

// 막대 위 금액 글자 정렬: 차트 양 끝에 가까우면 글자가 밖으로 나가지 않게 한쪽으로 붙임
const EDGE = 48;
const valueAnchor = (cx, width) => {
  if (cx > width - EDGE) return 'end';
  if (cx < PAD.left + EDGE) return 'start';
  return 'middle';
};

const METRICS = {
  netAmount: { label: '순매출', axis: compactWon, full: won },
  bookingCount: { label: '예매 건수', axis: (v) => v.toLocaleString(), full: count },
};

export function SalesTrendChart({ trend, unit }) {
  const [metric, setMetric] = useState('netAmount');
  const [hover, setHover] = useState(null); // 마우스를 올린 막대 번호
  const [chartRef, W] = useWidth();          // 차트 영역의 실제 가로 길이(px)

  const meta = METRICS[metric];
  const values = trend.map((t) => Number(t[metric] ?? 0));
  const rawMax = Math.max(0, ...values);
  // 건수는 정수 눈금만 나오도록 4의 배수로 올림 (대시보드와 같은 방식)
  const max = metric === 'bookingCount' ? Math.max(TICKS, Math.ceil(rawMax / TICKS) * TICKS) : niceMax(rawMax);
  const allZero = values.every((v) => v === 0);
  const peakIndex = allZero ? -1 : values.indexOf(rawMax); // 가장 높은 막대 (강조)

  const plotW = Math.max(W - PAD.left - PAD.right, 0);
  const plotH = H - PAD.top - PAD.bottom;
  const band = trend.length > 0 ? plotW / trend.length : 0;
  const barW = Math.max(2, Math.min(BAR_MAX, band * 0.5));
  const yOf = (v) => PAD.top + plotH - (v / max) * plotH;
  // 칸이 좁으면 2·3·… 칸마다 글자 하나 (예: 30일 → 3칸마다)
  const labelStep = Math.max(1, Math.ceil(LABEL_GAP / Math.max(band, 1)));

  const hovered = hover !== null ? trend[hover] : null;
  const unitText = unit === 'MONTH' ? '월별' : '일별';

  return (
    <>
      <div className="dashboard-panel-header">
        <h2>매출 추이 <small>{unitText}</small></h2>
        <div className="admin-tabs admin-tabs-sm" role="tablist" aria-label="차트 기준">
          {Object.entries(METRICS).map(([key, m]) => (
            <button
              key={key}
              type="button"
              role="tab"
              className="admin-tab"
              aria-selected={metric === key}
              onClick={() => setMetric(key)}
            >
              {m.label}
            </button>
          ))}
        </div>
      </div>

      {/* 차트 영역은 항상 그려 둔다 (가로 길이를 재야 하므로). 데이터가 없으면 안내 문구만 */}
      <div className="trend-chart admin-sales-chart" ref={chartRef}>
        {allZero ? (
          <p className="dashboard-empty">선택한 기간에 {meta.label} 데이터가 없습니다.</p>
        ) : (
          <>
            {W > 0 && (
              <svg width={W} height={H} role="img" aria-label={`${unitText} ${meta.label} 막대 차트`}>
                {/* 가로 눈금선 + 축 숫자 */}
                {Array.from({ length: TICKS + 1 }, (_, i) => {
                  const v = (max / TICKS) * i;
                  const y = yOf(v);
                  return (
                    <g key={i}>
                      <line x1={PAD.left} x2={W - PAD.right} y1={y} y2={y} className={i === 0 ? 'chart-baseline' : 'chart-grid'} />
                      <text x={PAD.left - 10} y={y} className="chart-axis" textAnchor="end" dominantBaseline="middle">
                        {meta.axis(v)}
                      </text>
                    </g>
                  );
                })}

                {trend.map((t, i) => {
                  const v = values[i];
                  const cx = PAD.left + band * i + band / 2;
                  const y = yOf(v);
                  const h = PAD.top + plotH - y;
                  const isPeak = i === peakIndex;
                  const barClass = ['chart-bar', isPeak && 'is-today', hover === i && 'is-active'].filter(Boolean).join(' ');
                  // 마지막 칸 글자는 항상 표시 (끝 날짜를 알 수 있도록),
                  // 나머지는 labelStep 칸마다 — 단 마지막 글자와 겹칠 만큼 가까우면 생략
                  const last = trend.length - 1;
                  const showLabel = i === last || (i % labelStep === 0 && last - i >= labelStep);

                  return (
                    <g key={t.label}>
                      {h > 0 && <path d={barPath(cx - barW / 2, y, barW, h)} className={barClass} />}
                      {/* 가장 높은 막대 값은 항상 표시 (다른 막대는 마우스를 올리면 말풍선으로) */}
                      {isPeak && hover === null && (
                        <text x={cx} y={y - 8} className="chart-value" textAnchor={valueAnchor(cx, W)}>
                          {meta.full(v)}
                        </text>
                      )}
                      {showLabel && (
                        <text x={cx} y={H - 8} className="chart-axis" textAnchor="middle">
                          {axisLabel(t.label, unit)}
                        </text>
                      )}
                      {/* 마우스 감지 영역: 막대보다 넓게 (세로 전체) */}
                      <rect
                        x={PAD.left + band * i}
                        y={PAD.top}
                        width={band}
                        height={plotH}
                        className="chart-hit"
                        onMouseEnter={() => setHover(i)}
                        onMouseLeave={() => setHover(null)}
                      />
                    </g>
                  );
                })}
              </svg>
            )}

            {/* 말풍선: 그날(달)의 결제·환불·순매출·예매를 함께 보여줌 */}
            {hovered && W > 0 && (
              <div
                className="chart-tooltip"
                style={{
                  left: `${PAD.left + band * hover + band / 2}px`,
                  top: `${yOf(values[hover])}px`,
                }}
              >
                <span className="chart-tooltip-date">{fullLabel(hovered.label, unit)}</span>
                <span>결제 {won(hovered.grossAmount)}</span>
                {hovered.refundAmount > 0 && <span>환불 -{won(hovered.refundAmount)}</span>}
                <span>순매출 {won(hovered.netAmount)}</span>
                <span>예매 {count(hovered.bookingCount)}</span>
              </div>
            )}

            {/* 화면 읽기 프로그램용 표 (화면에는 안 보임) */}
            <table className="sr-only">
              <caption>{unitText} 결제·환불·순매출·예매 건수</caption>
              <thead>
                <tr>
                  <th>기간</th>
                  <th>결제</th>
                  <th>환불</th>
                  <th>순매출</th>
                  <th>예매 건수</th>
                </tr>
              </thead>
              <tbody>
                {trend.map((t) => (
                  <tr key={t.label}>
                    <td>{fullLabel(t.label, unit)}</td>
                    <td>{won(t.grossAmount)}</td>
                    <td>{won(t.refundAmount)}</td>
                    <td>{won(t.netAmount)}</td>
                    <td>{count(t.bookingCount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </>
        )}
      </div>
    </>
  );
}

/*
비중 목록 (장르별 / 결제수단별)
items: [{ label, netAmount, bookingCount, ratio }]  ※ ratio(%)는 서버에서 계산해서 옴
labelOf: 화면에 보여줄 이름으로 바꾸는 함수 (예: 'CARD' → '카드')
*/
export function ShareList({ title, items, labelOf = (v) => v }) {
  const max = Math.max(...items.map((it) => Number(it.netAmount ?? 0)), 1);

  return (
    <div className="admin-sales-share">
      <h3 className="admin-sales-subtitle">{title}</h3>
      {items.length === 0 ? (
        <p className="admin-sales-empty">데이터가 없습니다.</p>
      ) : (
        <ol className="genre-list">
          {items.map((it, i) => (
            <li key={it.label} className={i === 0 ? 'is-top' : undefined}>
              <div className="genre-row">
                <span className="genre-rank">{i + 1}</span>
                <span className="genre-name">{labelOf(it.label)}</span>
                <span className="genre-value">
                  {won(it.netAmount)} <small>{it.ratio}%</small>
                </span>
              </div>
              <span className="genre-track" aria-hidden="true">
                <span className="genre-bar" style={{ width: `${(Number(it.netAmount ?? 0) / max) * 100}%` }} />
              </span>
            </li>
          ))}
        </ol>
      )}
    </div>
  );
}