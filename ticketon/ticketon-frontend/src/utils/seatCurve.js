// 좌석 지도: 열이 휘어진 구역 아래에 그리는 구분 곡선 계산
// SeatSelect.jsx 의 구분선 계산에서 사용한다. 휘지 않은 배치면 null 을 돌려주어 기존 직선 구분선을 쓰게 한다.
//
// cluster       : { members: [{ left, top, right, bottom }] }  위쪽 구역(곡선을 그릴 대상)
// lowerClusters : 같은 형태의 아래쪽 구역들 (곡선이 이 좌석들을 가리지 않게 한다)
// sizes         : { seatWidth, labelOffset, labelHeight }  SeatSelect.jsx 의 상수

const CURVE_MIN_DELTA = 6;   // 아래 가장자리 높이 차가 이 값 미만이면 직선 배치로 보고 곡선을 쓰지 않는다
const CURVE_MARGIN = 10;     // 구역 라벨 아래 추가 여백
const CURVE_STEP = 8;        // 곡선을 그릴 때 점 간격(px)

// y = c0 + c1*x + c2*x^2 최소제곱 (x는 평균을 빼서 계산 안정화)
const fitParabola = (points) => {
  const mx = points.reduce((s, p) => s + p.x, 0) / points.length;
  let s0 = 0, s1 = 0, s2 = 0, s3 = 0, s4 = 0, t0 = 0, t1 = 0, t2 = 0;
  points.forEach((p) => {
    const x = p.x - mx;
    s0 += 1; s1 += x; s2 += x * x; s3 += x ** 3; s4 += x ** 4;
    t0 += p.y; t1 += p.y * x; t2 += p.y * x * x;
  });
  // 3x3 정규방정식을 가우스 소거로 푼다
  const m = [[s0, s1, s2, t0], [s1, s2, s3, t1], [s2, s3, s4, t2]];
  for (let i = 0; i < 3; i += 1) {
    let piv = i;
    for (let r = i + 1; r < 3; r += 1) if (Math.abs(m[r][i]) > Math.abs(m[piv][i])) piv = r;
    [m[i], m[piv]] = [m[piv], m[i]];
    if (Math.abs(m[i][i]) < 1e-9) return null;
    for (let r = i + 1; r < 3; r += 1) {
      const f = m[r][i] / m[i][i];
      for (let c = i; c < 4; c += 1) m[r][c] -= f * m[i][c];
    }
  }
  const c2 = m[2][3] / m[2][2];
  const c1 = (m[1][3] - m[1][2] * c2) / m[1][1];
  const c0 = (m[0][3] - m[0][1] * c1 - m[0][2] * c2) / m[0][0];
  return (x) => c0 + c1 * (x - mx) + c2 * (x - mx) ** 2;
};

// y = c0 + c2*(x-cx)^2 최소제곱 (축이 cx에 고정된 대칭 포물선)
const fitSymmetric = (points, cx) => {
  let n = 0, su = 0, suu = 0, sy = 0, suy = 0;
  points.forEach((p) => {
    const u = (p.x - cx) ** 2;
    n += 1; su += u; suu += u * u; sy += p.y; suy += u * p.y;
  });
  const det = n * suu - su * su;
  if (Math.abs(det) < 1e-9) return null;
  const c2 = (n * suy - su * sy) / det;
  const c0 = (sy - c2 * su) / n;
  return (x) => c0 + c2 * (x - cx) ** 2;
};

// 좌석 열이 휘어진 구역(예: 오케스트라 피트) 아래쪽 가장자리를 따라가는 곡선 경로.
// 휘지 않은 구역이면 null 을 돌려주어 기존 직선 구분선을 그대로 쓰게 한다.
export const buildBottomCurve = (cluster, lowerClusters, sizes) => {
  const { seatWidth: SEAT_WIDTH, labelOffset: LABEL_OFFSET, labelHeight: LABEL_HEIGHT } = sizes;
  // x 위치별로 가장 아래에 있는 좌석의 아래쪽 가장자리
  const bins = new Map();
  cluster.members.forEach((m) => {
    const x = (m.left + m.right) / 2;
    const k = Math.round(x / (SEAT_WIDTH + 2));
    const cur = bins.get(k);
    if (!cur || m.bottom > cur.y) bins.set(k, { x, y: m.bottom });
  });
  const edge = [...bins.values()];
  if (edge.length < 4) return null;

  // 좌우 대칭 구역이면 중앙축 기준 대칭 포물선을 쓴다(한쪽으로 기울어 보이지 않게).
  // 대칭 곡선이 실제 가장자리와 많이 어긋나는 비대칭 구역만 자유 포물선을 쓴다.
  const cx = (Math.min(...cluster.members.map((m) => m.left)) + Math.max(...cluster.members.map((m) => m.right))) / 2;
  const free = fitParabola(edge);
  const sym = fitSymmetric(edge, cx);
  const rms = (f) => Math.sqrt(edge.reduce((s, p) => s + (p.y - f(p.x)) ** 2, 0) / edge.length);
  const fit = sym && (!free || rms(sym) <= rms(free) + 2) ? sym : free;
  if (!fit) return null;

  // 위쪽 구역 좌석 범위(곡선 맞춤이 유효한 구간)
  const oMin = Math.min(...cluster.members.map((m) => m.left));
  const oMax = Math.max(...cluster.members.map((m) => m.right));

  // 곡선 길이는 위쪽 구역(O)과 아래쪽 구역들의 '첫 줄'(맨 위 좌석 줄) 중 더 긴 쪽에 맞춘다.
  // 아래쪽 구역 전체 폭이 아니라 각 구역의 맨 위 줄 좌석만 보므로, 바깥으로 불룩한 아랫줄에는 끌려가지 않는다.
  const lowerMembers = lowerClusters.flatMap((c) => c.members);
  const firstRow = lowerClusters.flatMap((c) => {
    const topMost = Math.min(...c.members.map((m) => m.top));
    return c.members.filter((m) => m.top <= topMost + 4);
  });
  const lowerMin = firstRow.length ? Math.min(...firstRow.map((m) => m.left)) : oMin;
  const lowerMax = firstRow.length ? Math.max(...firstRow.map((m) => m.right)) : oMax;
  const xMin = Math.min(oMin, lowerMin);
  const xMax = Math.max(oMax, lowerMax);

  // 맞춤 구간 밖은 양 끝의 접선 방향으로 이어 그린다(포물선을 그대로 늘리면 가파르게 치솟는다).
  const slopeAt = (x) => (fit(x + 1) - fit(x - 1)) / 2;
  const lo = fit(oMin), hi = fit(oMax), sLo = slopeAt(oMin), sHi = slopeAt(oMax);
  const curve = (x) => (x < oMin ? lo + sLo * (x - oMin) : x > oMax ? hi + sHi * (x - oMax) : fit(x));

  const sampleXs = [];
  for (let x = xMin; x < xMax; x += CURVE_STEP) sampleXs.push(x);
  sampleXs.push(xMax);

  const ys = sampleXs.map(curve);
  const inRange = ys.filter((_, i) => sampleXs[i] >= oMin && sampleXs[i] <= oMax);
  if (Math.max(...inRange) - Math.min(...inRange) < CURVE_MIN_DELTA) return null;

  // 곡선이 모든 가장자리 좌석 아래에 오도록 하는 최소 간격
  const residual = Math.max(0, ...edge.map((p) => p.y - fit(p.x)));
  let drop = residual + LABEL_OFFSET + LABEL_HEIGHT + CURVE_MARGIN; // 구역 라벨은 곡선 위에 놓인다

  // 아래 구역 좌석을 가리지 않도록 간격을 줄인다 (곡선 모양은 유지하고 통째로 올림)
  sampleXs.forEach((x, i) => {
    lowerMembers.forEach((m) => {
      if (x >= m.left - 2 && x <= m.right + 2 && m.top > ys[i]) {
        drop = Math.min(drop, m.top - 8 - ys[i]);
      }
    });
  });
  drop = Math.max(drop, residual + 2); // 위쪽 구역 좌석과는 최소한 겹치지 않게

  return sampleXs
    .map((x, i) => `${i === 0 ? "M" : "L"} ${x.toFixed(1)} ${(ys[i] + drop).toFixed(1)}`)
    .join(" ");
};
