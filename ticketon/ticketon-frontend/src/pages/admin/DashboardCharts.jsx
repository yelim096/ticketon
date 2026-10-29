import { useEffect, useRef, useState } from 'react';

/*
대시보드 차트 2개 (차트 라이브러리 없이 SVG·HTML로 그림)
- TrendChart : 최근 7일 일별 막대 (예매 건수 / 매출(환불 제외)을 탭으로 전환)
  → 두 값은 단위가 달라(건 / 원) 한 차트에 축 두 개로 겹치지 않고 탭으로 나눈다
  → 지난 날은 연한 색, 오늘만 진한 빨강으로 강조. 마우스를 올리면 그날의 건수·금액 말풍선
- GenreChart : 최근 7일 장르별 예매 비중 (순위 + 얇은 막대)
  → 장르가 많아 도넛은 구분이 어려워서 막대로 표시 (상위 5개 + 기타)
*/

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];

// '2026-10-23' → { label: '10.23', weekday: '금' }
const dayLabel = (dateText) => {
  const [y, m, d] = dateText.split('-').map(Number);
  const date = new Date(y, m - 1, d);
  return { label: `${m}.${d}`, weekday: WEEKDAYS[date.getDay()] };
};

// 축 눈금용 보기 좋은 최댓값: 1·2·5·10 × 10^n 으로 올림 (예: 7 → 10, 1,110,000 → 2,000,000)
export const niceMax = (value) => {
  if (value <= 0) return 1;
  const power = 10 ** Math.floor(Math.log10(value));
  const step = [1, 2, 5, 10].find((s) => s * power >= value);
  return step * power;
};

const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;
const count = (v) => `${Number(v ?? 0).toLocaleString()}건`;

// 축 숫자 짧게: 1500000 → '150만', 2000 → '2,000'
export const compactWon = (value) => (value >= 10000 ? `${(value / 10000).toLocaleString()}만` : value.toLocaleString());

const METRICS = {
  bookingCount: { label: '예매 건수', axis: (v) => v.toLocaleString(), full: count },
  paymentAmount: { label: '매출', axis: compactWon, full: won },   // 순매출 (결제 - 환불)
};

// 차트 크기: 가로는 패널 너비를 재서 맞추고, 높이·막대 굵기는 화면 크기와 상관없이 고정 (px)
const H = 180;
const PAD = { top: 24, right: 4, bottom: 26, left: 36 };
const BAR_MAX = 16; // 막대 최대 두께
const TICKS = 4;

// 요소의 실제 가로 길이(px)를 재는 훅 — 창 크기가 바뀌면 다시 잼
export function useWidth() {
  const ref = useRef(null);
  const [width, setWidth] = useState(0);
  useEffect(() => {
    if (!ref.current) return undefined;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.floor(entry.contentRect.width)));
    observer.observe(ref.current);
    return () => observer.disconnect();
  }, []);
  return [ref, width];
}

// 위쪽만 둥근 막대 (아래는 기준선에 붙어 직각)
export const barPath = (x, y, w, h) => {
  const r = Math.min(4, w / 2, h);
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`;
};

export function TrendChart({ stats }) {
  const [metric, setMetric] = useState('bookingCount');
  const [hover, setHover] = useState(null); // 마우스를 올린 막대 번호
  const [chartRef, W] = useWidth();          // 차트 영역의 실제 가로 길이(px)

  const meta = METRICS[metric];
  const values = stats.map((s) => Number(s[metric] ?? 0));
  const rawMax = Math.max(...values);
  // 건수는 정수 눈금만 나오도록 4의 배수로 올림 (예: 4 → 0·1·2·3·4, 5 → 0·2·4·6·8)
  const max = metric === 'bookingCount' ? Math.max(TICKS, Math.ceil(rawMax / TICKS) * TICKS) : niceMax(rawMax);
  const allZero = values.every((v) => v === 0);

  // 7일 합계 (차트 위 요약)
  const totalBookings = stats.reduce((sum, s) => sum + Number(s.bookingCount ?? 0), 0);
  const totalPayment = stats.reduce((sum, s) => sum + Number(s.paymentAmount ?? 0), 0);

  const plotW = W - PAD.left - PAD.right;
  const plotH = H - PAD.top - PAD.bottom;
  const band = plotW / stats.length;
  const barW = Math.min(BAR_MAX, band * 0.4);
  const yOf = (v) => PAD.top + plotH - (v / max) * plotH;
  const lastIndex = stats.length - 1; // 오늘

  const hovered = hover !== null ? stats[hover] : null;

  return (
    <>
      <div className="dashboard-panel-header">
        <h2>예매·매출 추이 <small>최근 7일</small></h2>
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

      {/* 7일 합계 */}
      <p className="chart-summary">
        <strong>{metric === 'bookingCount' ? count(totalBookings) : won(totalPayment)}</strong>
        <span>7일 합계</span>
      </p>

      {/* 차트 영역은 항상 그려 둔다 (가로 길이를 재야 하므로). 데이터가 없으면 안내 문구만 */}
      <div className="trend-chart" ref={chartRef}>
        {allZero ? (
          <p className="dashboard-empty">최근 7일 {meta.label} 데이터가 없습니다.</p>
        ) : (
          <>
            {/* 가로 길이를 잰 뒤에 그림 (처음 한 번은 0이라 빈 자리만 잡아 둠) */}
            {W > 0 && (
              <svg width={W} height={H} role="img" aria-label={`최근 7일 일별 ${meta.label} 막대 차트`}>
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

                {stats.map((s, i) => {
                  const v = values[i];
                  const cx = PAD.left + band * i + band / 2;
                  const y = yOf(v);
                  const h = PAD.top + plotH - y;
                  const { label, weekday } = dayLabel(s.date);
                  const isToday = i === lastIndex;
                  const barClass = ['chart-bar', isToday && 'is-today', hover === i && 'is-active'].filter(Boolean).join(' ');

                  return (
                    <g key={s.date}>
                      {h > 0 && <path d={barPath(cx - barW / 2, y, barW, h)} className={barClass} />}
                      {/* 오늘 값은 항상 표시 (다른 날은 마우스를 올리면 말풍선으로) */}
                      {isToday && hover === null && (
                        <text x={cx} y={y - 8} className="chart-value" textAnchor="middle">
                          {meta.full(v)}
                        </text>
                      )}
                      <text x={cx} y={H - 8} className={`chart-axis ${isToday ? 'is-today' : ''}`} textAnchor="middle">
                        {isToday ? '오늘' : `${label} ${weekday}`}
                      </text>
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

            {/* 말풍선: 그날의 건수·금액을 함께 보여줌 */}
            {hovered && W > 0 && (
              <div
                className="chart-tooltip"
                style={{
                  left: `${PAD.left + band * hover + band / 2}px`,
                  top: `${yOf(values[hover])}px`,
                }}
              >
                <span className="chart-tooltip-date">
                  {hover === lastIndex ? '오늘' : `${dayLabel(hovered.date).label} (${dayLabel(hovered.date).weekday})`}
                </span>
                <span>예매 {count(hovered.bookingCount)}</span>
                <span>매출 {won(hovered.paymentAmount)}</span>
              </div>
            )}

            {/* 화면 읽기 프로그램용 표 (화면에는 안 보임) */}
            <table className="sr-only">
              <caption>최근 7일 일별 예매 건수와 매출(환불 제외)</caption>
              <thead>
                <tr>
                  <th>날짜</th>
                  <th>예매 건수</th>
                  <th>매출</th>
                </tr>
              </thead>
              <tbody>
                {stats.map((s) => (
                  <tr key={s.date}>
                    <td>{s.date}</td>
                    <td>{count(s.bookingCount)}</td>
                    <td>{won(s.paymentAmount)}</td>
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

export function GenreChart({ stats }) {
  const total = stats.reduce((sum, g) => sum + g.bookingCount, 0);
  const max = Math.max(...stats.map((g) => g.bookingCount), 1);
  const top = stats[0];
  const percentOf = (n) => (total === 0 ? 0 : Math.round((n / total) * 1000) / 10);

  return (
    <>
      <div className="dashboard-panel-header">
        <h2>장르별 예매 비중 <small>최근 7일</small></h2>
      </div>

      {total === 0 ? (
        <p className="dashboard-empty">최근 7일 예매 데이터가 없습니다.</p>
      ) : (
        <>
          {/* 1위 장르 요약 */}
          <p className="chart-summary">
            <strong>{top.genre}</strong>
            <span>
              가장 많이 예매 · {percentOf(top.bookingCount)}% (총 {count(total)})
            </span>
          </p>

          <ol className="genre-list">
            {stats.map((g, i) => (
              <li key={g.genre} className={i === 0 ? 'is-top' : undefined}>
                <div className="genre-row">
                  <span className="genre-rank">{i + 1}</span>
                  <span className="genre-name">{g.genre}</span>
                  <span className="genre-value">
                    {count(g.bookingCount)} <small>{percentOf(g.bookingCount)}%</small>
                  </span>
                </div>
                <span className="genre-track" aria-hidden="true">
                  <span className="genre-bar" style={{ width: `${(g.bookingCount / max) * 100}%` }} />
                </span>
              </li>
            ))}
          </ol>
        </>
      )}
    </>
  );
}