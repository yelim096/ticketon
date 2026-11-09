import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import SeatMapViewport from "./SeatMapViewport";
import { formatSeatLabel, formatWheelchairTitle, formatGradeLegend  } from "../../utils/seatLabel";
import { buildBottomCurve } from "../../utils/seatCurve";
import { getMyPendingBooking, cancelBooking } from "../../services/bookingService";
import "./Seat.css";
import ErrorPage from "../../components/common/ErrorPage";

import {
  getSeats,
  getSeatCaptcha,
  getSeatCaptchaStatus,
  verifySeatCaptcha,
  holdSeats,
  getScheduleInfo,
} from "../../services/seatService";

const MAX_SEATS = 4;
const CAPTCHA_LENGTH = 5; // 서버 SeatCaptchaService.LENGTH 와 같아야 함
const HANGUL_PATTERN = /[ㄱ-ㅎㅏ-ㅣ가-힣]/;

const RELOAD_FLAG = "ticketon:seat-reload";

// 새로고침 직후의 진입인지 확인한다. 표시는 한 번 읽으면 지운다.
const consumeReloadFlag = (scheduleId) => {
  try {
    const flagged = sessionStorage.getItem(RELOAD_FLAG) === String(scheduleId);
    sessionStorage.removeItem(RELOAD_FLAG);
    const nav = performance.getEntriesByType("navigation")[0];
    return flagged && nav?.type === "reload";
  } catch (err) {
    return false;
  }
};

const GRADE_PRIORITY = ["OP", "VIP", "R", "S", "A", "B", "C", "D"];

const GRADE_COLORS = [
  "#8C66CC",
  "#477BC1",
  "#4FB26B",
  "#D99535",
  "#C8467A",
  "#26B5D1"
];

const WHEELCHAIR_COLOR = "#64748B";

function WheelchairIcon({ size = 16 }) {
  return (
    <svg
      viewBox="0 0 24 24"
      width={size}
      height={size}
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <circle cx="9" cy="4" r="2" fill="currentColor" stroke="none" />
      <path d="M8 8l3 1 2 5h5" />
      <path d="M8 8l-2 7h7" />
      <path d="M13 14l-2 4" />
      <path d="M7 15a6 6 0 1 0 10 3" />
    </svg>
  );
}

const SEAT_WIDTH = 12;
const SEAT_HEIGHT = 14;
const SECTION_PADDING = 12;

const CLUSTER_GAP = SEAT_HEIGHT * 2; // 이 간격 이내의 같은 층·구역 좌석은 한 덩어리
const STAGE_HEIGHT = 52;             // Seat.css의 .to-seat__stage height와 동일
const STAGE_GAP = 40;                // 스테이지와 가장 낮은 층 첫 줄 사이 간격
const LABEL_OFFSET = 6;
const LABEL_HEIGHT = 18;
const BOX_LABEL_GAP = 12;   // 좌석과 라벨 사이 여백
const BOX_SECTION = /^(BOX|BALCONY)/i;
const MAP_PADDING_X = 24;
const MAP_PADDING_BOTTOM = 16;

const FLOOR_TAB_MIN_HEIGHT = 900;    // 지도 높이가 이 값을 넘고 층이 2개 이상이면 층 탭으로 나눈다
const SHOW_SECTION_DIVIDERS = false; // 같은 층 안의 구역 사이 세로 구분선 (3번 참고)
const STAGE_WING_RATIO = 0.66;

const formatFloor = (floor) => {
  const text = String(floor).trim();
  return /층$/.test(text) ? text : `${text}층`;
};

const getFloorNumber = (floor) => {
  if (floor == null) return Number.POSITIVE_INFINITY;
  const match = String(floor).match(/-?\d+(?:\.\d+)?/);
  return match ? Number(match[0]) : Number.POSITIVE_INFINITY;
};

const formatMoney = (amount) =>
  Number(amount ?? 0).toLocaleString("ko-KR") + "원";

// 서버 정책(Asia/Seoul 기준 날짜)과 맞추기 위해 서울 날짜로 비교한다.
const todayInSeoul = () =>
  new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Seoul" }); // YYYY-MM-DD

const isPerformanceDay = (startAt) =>
  !!startAt && String(startAt).slice(0, 10) === todayInSeoul();

const WEEKDAYS = ["일", "월", "화", "수", "목", "금", "토"];

const formatSchedule = (value) => {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);

  const pad = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}.${pad(date.getMonth() + 1)}.${pad(date.getDate())} `
    + `(${WEEKDAYS[date.getDay()]}) ${pad(date.getHours())}:${pad(date.getMinutes())}`;
};

const getErrorMessage = (error) =>
  error.response?.data?.message ||
  error.response?.data?.error ||
  "요청 처리 중 오류가 발생했습니다.";

const normalizeGrade = (grade) =>
  String(grade ?? "").trim().toUpperCase();

const compareGrades = (a, b) => {
  const aIndex = GRADE_PRIORITY.indexOf(normalizeGrade(a));
  const bIndex = GRADE_PRIORITY.indexOf(normalizeGrade(b));

  if (aIndex === -1 && bIndex === -1) {
    return String(a).localeCompare(String(b), "ko");
  }

  if (aIndex === -1) return 1;
  if (bIndex === -1) return -1;

  return aIndex - bIndex;
};

// 휠체어석 판별
const isWheelchairSeat = (seat) =>
  seat.isWheelchair === true ||
  seat.isWheelchair === 1 ||
  seat.isWheelchair === "1" ||
  seat.is_wheelchair === true ||
  seat.is_wheelchair === 1 ||
  seat.is_wheelchair === "1";

// 실제 존재하는 좌석 등급별 색상 결정
const getGradeColorMap = (seats) => {
  const grades = [
    ...new Set(
      seats
        .filter((seat) => !isWheelchairSeat(seat))
        .map((seat) => String(seat.seatGrade ?? "").trim())
        .filter(Boolean)
    ),
  ];

  const namedGrades = grades
    .filter((grade) => normalizeGrade(grade) !== "일반석")
    .sort(compareGrades);

  const generalGrades = grades.filter(
    (grade) => normalizeGrade(grade) === "일반석"
  );

  const orderedGrades = [...namedGrades, ...generalGrades];

  return new Map(
    orderedGrades.map((grade, index) => [
      grade,
      GRADE_COLORS[index] ?? GRADE_COLORS[GRADE_COLORS.length - 1],
    ])
  );
};

const getSeatClassName = (seat, selected, gradeColorMap) => {
  const classes = ["to-seat__item"];

  if (selected) {
    classes.push("is-selected");
  } else if (seat.status !== "AVAILABLE") {
    classes.push(
      seat.status === "BOOKED" ? "is-booked" : "is-held"
    );
  }

  if (isWheelchairSeat(seat)) {
    classes.push("to-seat__item--wheelchair");
  } else {
    const grade = String(seat.seatGrade ?? "").trim();
    const gradeColor = gradeColorMap.get(grade);

    if (gradeColor) {
      const gradeIndex = GRADE_COLORS.indexOf(gradeColor);
      classes.push(`to-seat__item--grade-${gradeIndex + 1}`);
    }
  }

  return classes.join(" ");
};

const buildSeatMap = (positionedSeats, hallBounds = null) => {
  if (positionedSeats.length === 0) return null;

    const items = positionedSeats.map((seat) => {
      const left = Number(seat.posX ?? 0);
      const top = Number(seat.posY ?? 0);
      const floor =
        seat.floor == null || String(seat.floor).trim() === ""
          ? null
          : seat.floor;
      const section = String(seat.section ?? "").trim();

      return {
        key: `${floor ?? ""}|${section}`,
        floor,
        section,
        left,
        top,
        right: left + SEAT_WIDTH,
        bottom: top + SEAT_HEIGHT,
      };
    });

    // 1) 같은 floor+section 안에서 가까운 좌석끼리 하나의 덩어리로 묶기
    const parent = items.map((_, index) => index);
    const find = (index) => {
      while (parent[index] !== index) {
        parent[index] = parent[parent[index]];
        index = parent[index];
      }
      return index;
    };

    for (let i = 0; i < items.length; i += 1) {
      for (let j = i + 1; j < items.length; j += 1) {
        const a = items[i];
        const b = items[j];
        if (a.key !== b.key) continue;

        const dx = Math.max(0, a.left - b.right, b.left - a.right);
        const dy = Math.max(0, a.top - b.bottom, b.top - a.bottom);

        if (dx <= CLUSTER_GAP && dy <= CLUSTER_GAP) {
          parent[find(i)] = find(j);
        }
      }
    }

    const groups = new Map();
    items.forEach((item, index) => {
      const root = find(index);
      if (!groups.has(root)) groups.set(root, []);
      groups.get(root).push(item);
    });

    const clusters = [...groups.values()].map((members) => ({
      key: members[0].key,
      floor: members[0].floor,
      section: members[0].section,
      left: members.reduce((v, m) => Math.min(v, m.left), Infinity),
      top: members.reduce((v, m) => Math.min(v, m.top), Infinity),
      right: members.reduce((v, m) => Math.max(v, m.right), -Infinity),
      bottom: members.reduce((v, m) => Math.max(v, m.bottom), -Infinity),
      members,
    }));

    const allLeft = Math.min(...clusters.map((c) => c.left));
    const allRight = Math.max(...clusters.map((c) => c.right));
    const allTop = Math.min(...clusters.map((c) => c.top));
    const centerX = (allLeft + allRight) / 2;

    const baseFloor = Math.min(...clusters.map((c) => getFloorNumber(c.floor)));
    const isBaseFloor = (cluster) => getFloorNumber(cluster.floor) === baseFloor;

    // 2) 층별 구역 개수 (구역이 하나뿐이면 구역명 숨김)
    const sectionsByFloor = new Map();
    clusters.forEach((cluster) => {
      const floorKey = String(cluster.floor ?? "");
      if (!sectionsByFloor.has(floorKey)) sectionsByFloor.set(floorKey, new Set());
      if (cluster.section) sectionsByFloor.get(floorKey).add(cluster.section);
    });

    // 3) 라벨
    const labels = [];

    // 3-1) 가장 낮은 층: 구역이 둘 이상일 때 구역명만, 덩어리 아래 중앙
    clusters.forEach((cluster, index) => {
      if (!isBaseFloor(cluster)) return;
      const multiSection =
        (sectionsByFloor.get(String(cluster.floor ?? ""))?.size ?? 0) > 1;
      if ((!multiSection && !BOX_SECTION.test(cluster.section ?? "")) || !cluster.section) return;

      // 같은 구역이 위아래로 쌓여 있으면(가로 범위 겹침) 가장 아래 덩어리에만 라벨
      const hasLowerSibling = clusters.some(
        (c) =>
          c !== cluster &&
          String(c.floor ?? "") === String(cluster.floor ?? "") &&
          c.section === cluster.section &&
          c.left < cluster.right &&
          c.right > cluster.left &&
          c.bottom > cluster.bottom
      );
      if (hasLowerSibling) return;

      // BOX: 안쪽 → 바깥쪽 → 위쪽 순으로, 다른 좌석과 겹치지 않는 첫 자리에 둔다
      if (BOX_SECTION.test(cluster.section)) {
        const onLeft = (cluster.left + cluster.right) / 2 < centerX;
        const yMid = (cluster.top + cluster.bottom) / 2;
        const labelW = cluster.section.length * 8 + 8; // 글자 폭 대략치
        const labelTop = yMid - LABEL_HEIGHT / 2;

        // 층 경계선은 다른 층 이웃과의 한가운데에 그려진다 → 라벨이 그 선을 넘으면 안 된다
        const sideLimit = (dir) => {
          const near = clusters.filter(
            (c) =>
              c !== cluster &&
              String(c.floor ?? "") !== String(cluster.floor ?? "") &&
              c.bottom > cluster.top &&
              c.top < cluster.bottom &&
              (dir < 0 ? c.right <= cluster.left : c.left >= cluster.right)
          );
          if (!near.length) return dir < 0 ? -Infinity : Infinity;
          return dir < 0
            ? (Math.max(...near.map((c) => c.right)) + cluster.left) / 2
            : (Math.min(...near.map((c) => c.left)) + cluster.right) / 2;
        };
        const leftLimit = sideLimit(-1) + 3;
        const rightLimit = sideLimit(1) - 3;

        // 라벨 사각형(x1~x2, y1~y2)이 자기 덩어리가 아닌 좌석과 겹치는지
        const hitsSeats = (x1, x2, y1, y2) =>
          clusters.some(
            (c) =>
              c !== cluster &&
              c.right > x1 && c.left < x2 && c.bottom > y1 && c.top < y2 &&
              c.members.some(
                (m) => m.right > x1 && m.left < x2 && m.bottom > y1 && m.top < y2
              )
          );

        const inner = onLeft
          ? { anchor: "start", left: cluster.right + BOX_LABEL_GAP, x1: cluster.right + BOX_LABEL_GAP, x2: cluster.right + BOX_LABEL_GAP + labelW }
          : { anchor: "end", left: cluster.left - BOX_LABEL_GAP, x1: cluster.left - BOX_LABEL_GAP - labelW, x2: cluster.left - BOX_LABEL_GAP };
        const outer = onLeft
          ? { anchor: "end", left: cluster.left - BOX_LABEL_GAP, x1: cluster.left - BOX_LABEL_GAP - labelW, x2: cluster.left - BOX_LABEL_GAP }
          : { anchor: "start", left: cluster.right + BOX_LABEL_GAP, x1: cluster.right + BOX_LABEL_GAP, x2: cluster.right + BOX_LABEL_GAP + labelW };

        const side = [inner, outer].find(
          (p) =>
            p.x1 > leftLimit &&
            p.x2 < rightLimit &&
            !hitsSeats(p.x1, p.x2, labelTop, labelTop + LABEL_HEIGHT)
        );

        if (side) {
          labels.push({
            key: `section-${index}`,
            text: cluster.section,
            box: true,
            anchor: side.anchor,
            left: side.left,
            top: labelTop,
          });
        } else {
          // 양옆이 막히면 덩어리 아래 가운데 → 그것도 막히면 위 가운데
          const cx = (cluster.left + cluster.right) / 2;
          const w = labelW;
          const belowTop = cluster.bottom + LABEL_OFFSET;
          const belowFree = !hitsSeats(cx - w / 2, cx + w / 2, belowTop, belowTop + LABEL_HEIGHT);

          labels.push({
            key: `section-${index}`,
            text: cluster.section,
            box: true,
            left: cx,
            top: belowFree ? belowTop : cluster.top - LABEL_HEIGHT - 4,
          });
        }
        return;
      }

      // 라벨 가로 위치(cx) 바로 아래에 있는 같은 층 구역의 맨 위 (곡선이 그 위 8px 에 그려진다)
      const cxLabel = (cluster.left + cluster.right) / 2;
      const underTop = Math.min(
        ...clusters
          .filter(
            (c) =>
              c.key !== cluster.key &&
              String(c.floor ?? "") === String(cluster.floor ?? "") &&
              c.top >= cluster.bottom &&
              c.left <= cxLabel &&
              c.right >= cxLabel
          )
          .map((c) => c.top),
        Infinity
      );

      const LABEL_BOX = 16; // 실제 라벨 높이: font-size 12 × line-height 1.3 ≈ 15.6
      let labelTop;
      if (Number.isFinite(underTop)) {
        const near = cluster.members.filter(
          (m) => m.right > cxLabel - 20 && m.left < cxLabel + 20
        );
        const localBottom = near.length
          ? Math.max(...near.map((m) => m.bottom))
          : cluster.bottom;
        // 곡선 자리: 아래 구역이 가까우면 그 위 8px, 멀면 좌석 아래 34px
        const lineY = Math.min(
          underTop - 8,
          localBottom + LABEL_OFFSET + LABEL_HEIGHT + 10
        );
        labelTop = Math.max(
          localBottom + 1,
          Math.min((localBottom + lineY) / 2 - LABEL_BOX / 2, lineY - 2 - LABEL_BOX)
        );
      } else {
        labelTop = cluster.bottom + LABEL_OFFSET;
      }

      labels.push({
        key: `section-${index}`,
        text: cluster.section,
        left: (cluster.left + cluster.right) / 2,
        top: labelTop,
      });
    });

    // 3-2) 나머지 층: 층마다 한 개. 아래 → 위 → 가운데 순으로 좌석과 겹치지 않는 자리에 둔다
    const floorGroups = new Map();
    clusters.forEach((cluster) => {
      if (isBaseFloor(cluster) || cluster.floor == null) return;
      const floorKey = String(cluster.floor);
      if (!floorGroups.has(floorKey)) floorGroups.set(floorKey, []);
      floorGroups.get(floorKey).push(cluster);
    });

    const mapBottom = Math.max(...clusters.map((c) => c.bottom));
    const mapTop = Math.min(...clusters.map((c) => c.top));

    // 지도 하단에는 맨 아래 좌석 밑에 라벨 한 줄 자리가 있다 (maxY 계산과 같은 값)
    const stripBottom = mapBottom + LABEL_OFFSET + LABEL_HEIGHT + 1;

    // 라벨 사각형이 좌석 덩어리나 지도 경계와 겹치는지 검사
    const isFree = (cx, top, width, limitBottom = mapBottom) => {
      const box = {
        left: cx - width / 2,
        right: cx + width / 2,
        top,
        bottom: top + LABEL_HEIGHT,
      };
      if (box.top < mapTop || box.bottom > limitBottom) return false;
      return !clusters.some(
        (c) =>
          box.left < c.right &&
          box.right > c.left &&
          box.top < c.bottom &&
          box.bottom > c.top
      );
    };

    floorGroups.forEach((group, floorKey) => {
      const text = formatFloor(group[0].floor);
      const floorLeft = Math.min(...group.map((c) => c.left));
      const floorRight = Math.max(...group.map((c) => c.right));
      const floorTop = Math.min(...group.map((c) => c.top));
      const floorBottom = Math.max(...group.map((c) => c.bottom));
      const cx = (floorLeft + floorRight) / 2;
      const width = text.length * 14 + 8; // 라벨 폭 대략치 (글꼴 크기에 맞게 조정)

      // 이 층 맨 아래 줄의 세로 중앙
      const bottomRow = group.filter((c) => c.bottom >= floorBottom - SEAT_HEIGHT);
      const rowTop = Math.min(...bottomRow.map((c) => c.top));
      const rowMidTop = (rowTop + floorBottom) / 2 - LABEL_HEIGHT / 2;

      // 바로 안쪽 층 구분선과 이 층 좌석 사이의 한가운데 (간격이 라벨보다 넉넉할 때만)
      const lineAndSeatsSpot = () => {
        const floorNumber = getFloorNumber(group[0].floor);
        const inner = clusters.filter((c) => getFloorNumber(c.floor) < floorNumber);
        if (inner.length === 0) return null;

        const innerBottom = Math.max(...inner.map((c) => c.bottom));
        const outerBelow = clusters.filter(
          (c) => getFloorNumber(c.floor) >= floorNumber && c.top >= innerBottom
        );
        if (outerBelow.length === 0) return null;

        const minTop = Math.min(...outerBelow.map((c) => c.top));
        // 구분선 높이: 층 경계선을 그리는 계산(yB)과 같게
        const labelRoom = inner.every(isBaseFloor)
          ? LABEL_OFFSET + LABEL_HEIGHT + 3
          : 0;

        const lineY = Math.min(
          Math.max((innerBottom + minTop) / 2, innerBottom + labelRoom),
          minTop - 4
        );

        if (minTop - lineY < LABEL_HEIGHT + 6) return null; // 선과 좌석 사이가 좁으면 건너뜀

        const top = (lineY + minTop) / 2 - LABEL_HEIGHT / 2;
        return isFree(cx, top, width) ? { left: cx, top } : null;
      };

      // 아래·위가 모두 막힌 경우(층이 안쪽 층을 감싸는 구조): 지도 안에서 선과 좌석 사이의 한가운데를 찾는다
      const findFreeSpot = () => {
        for (let dx = 0; dx <= 200; dx += 6) {
          for (const sign of dx === 0 ? [1] : [1, -1]) {
            const x = cx + sign * dx;

            let bottomT = null;
            for (let t = mapBottom - LABEL_HEIGHT; t >= mapTop; t -= 2) {
              if (isFree(x, t, width)) {
                bottomT = t;
                break;
              }
            }
            if (bottomT === null) continue;

            let topT = bottomT;
            while (topT - 2 >= mapTop && isFree(x, topT - 2, width)) topT -= 2;

            const lower = bottomT + LABEL_HEIGHT;
            const upper = topT;
            const lineY = (upper + lower) / 2;
            const centerY = (lineY + lower) / 2;

            return { left: x, top: centerY - LABEL_HEIGHT / 2 };
          }
        }
        return null;
      };

      // 1) 안쪽 층 구분선과 이 층 좌석 사이
      let position = lineAndSeatsSpot();

      // 2) 맨 아래 줄 가운데 좌석 사이 (좌석에 닿지 않게 좌우 여유 12px)
      if (!position && isFree(cx, rowMidTop, width + 12, stripBottom)) {
        position = { left: cx, top: rowMidTop };
      }

      // 3) 맨 아래 줄 바로 아래
      if (!position && isFree(cx, floorBottom + LABEL_OFFSET, width)) {
        position = { left: cx, top: floorBottom + LABEL_OFFSET };
      }

      // 4) 맨 위 줄 바로 위
      if (!position) {
        const t = floorTop - LABEL_OFFSET - LABEL_HEIGHT;
        if (isFree(cx, t, width)) position = { left: cx, top: t };
      }

      // 5) 지도 안 빈자리
      if (!position) position = findFreeSpot();

      // 6) 지도 하단 라벨 자리
      if (!position && isFree(cx, floorBottom + LABEL_OFFSET, width, stripBottom)) {
        position = { left: cx, top: floorBottom + LABEL_OFFSET };
      }

      // 7) 모두 안 되면 가운데
      if (!position) {
        position = { left: cx, top: (floorTop + floorBottom) / 2 - LABEL_HEIGHT / 2 };
      }

      labels.push({ key: `floor-${floorKey}`, text, left: position.left, top: position.top });
    });

    // 4) 구분선
    const dividers = [];
    const horizontals = new Map();

    // 층 경계선
    const floorKeys = [...new Set(clusters.map((c) => String(c.floor ?? "")))].sort(
      (x, y) => getFloorNumber(x) - getFloorNumber(y)
    );
    const bands = floorKeys.map((k) => {
      const group = clusters.filter((c) => String(c.floor ?? "") === k);
      return {
        top: Math.min(...group.map((c) => c.top)),
        bottom: Math.max(...group.map((c) => c.bottom)),
      };
    });
    const floorsSeparated = bands.every((b, i) => i === 0 || bands[i - 1].bottom < b.top);

    if (floorKeys.length > 1 && floorsSeparated) {
      // 층이 위아래로 완전히 나뉘면: 층 사이에 지도 전체 폭의 선 하나
      for (let i = 1; i < bands.length; i += 1) {
        const y = (bands[i - 1].bottom + bands[i].top) / 2;
        horizontals.set(Math.round(y), {
          key: `h-${Math.round(y)}`,
          top: y,
          left: allLeft,
          right: allRight,
        });
      }
    } else if (floorKeys.length > 1) {
      // 층이 안쪽을 감싸는 구조면: 안쪽 층 영역을 둘러싸는 이어진 선(둥근 모서리)
      const R = 10;
      floorKeys.slice(0, -1).forEach((fk, fi) => {
        const limit = getFloorNumber(fk);
        const inner = clusters.filter((c) => getFloorNumber(c.floor) <= limit);
        const outer = clusters.filter((c) => getFloorNumber(c.floor) > limit);
        if (!inner.length || !outer.length) return;

        const rLeft = Math.min(...inner.map((c) => c.left));
        const rRight = Math.max(...inner.map((c) => c.right));
        const rBottom = Math.max(...inner.map((c) => c.bottom));

        const leftN = outer.filter((c) => c.right <= rLeft);
        const rightN = outer.filter((c) => c.left >= rRight);
        const belowN = outer.filter((c) => c.top >= rBottom);

        const xL = leftN.length ? (Math.max(...leftN.map((c) => c.right)) + rLeft) / 2 : null;
        const xR = rightN.length ? (Math.min(...rightN.map((c) => c.left)) + rRight) / 2 : null;
        const yStartL = leftN.length ? Math.min(...leftN.map((c) => c.top)) : null;
        const yStartR = rightN.length ? Math.min(...rightN.map((c) => c.top)) : null;

        let yB = null;
        if (belowN.length) {
          const minTop = Math.min(...belowN.map((c) => c.top));
          // 기준층 구역 라벨(A·B·C) 아래로 내려 그린다
          const labelRoom = fi === 0 ? LABEL_OFFSET + LABEL_HEIGHT + 3 : 0;
          yB = Math.min(Math.max((rBottom + minTop) / 2, rBottom + labelRoom), minTop - 4);
        }

        let d = "";
        if (yB !== null) {
          d += xL !== null
            ? `M ${xL} ${yStartL} L ${xL} ${yB - R} Q ${xL} ${yB} ${xL + R} ${yB}`
            : `M ${rLeft} ${yB}`;
          d += xR !== null
            ? ` L ${xR - R} ${yB} Q ${xR} ${yB} ${xR} ${yB - R} L ${xR} ${yStartR}`
            : ` L ${rRight} ${yB}`;
        } else {
          if (xL !== null) d += `M ${xL} ${yStartL} L ${xL} ${rBottom} `;
          if (xR !== null) d += `M ${xR} ${yStartR} L ${xR} ${rBottom}`;
        }
        if (d) dividers.push({ key: `fo-${fk}`, type: "curve", path: d.trim() });
      });
    }

    // 곡선 경로("M x y L x y ...")가 owners(자기 묶음)가 아닌 좌석 위를 지나가는지 검사
    const curveCrossesSeats = (path, owners) => {
      const nums = path.match(/-?\d+(?:\.\d+)?/g)?.map(Number) ?? [];
      for (let i = 0; i + 1 < nums.length; i += 2) {
        const x = nums[i];
        const y = nums[i + 1];
        for (const c of clusters) {
          if (owners.includes(c)) continue;
          if (String(c.floor ?? "") !== String(owners[0].floor ?? "")) continue;
          if (x < c.left - 2 || x > c.right + 2 || y < c.top - 2 || y > c.bottom + 2) continue;
          if (
            c.members.some(
              (m) => x >= m.left - 2 && x <= m.right + 2 && y >= m.top - 2 && y <= m.bottom + 2
            )
          ) {
            return true;
          }
        }
      }
      return false;
    };

    // 같은 높이에 바로 옆으로 붙어 있는 덩어리(예: 3층 C·D·E)는 한 줄로 본다.
    // 멀리 떨어진 것(1층 H와 F 날개)은 묶지 않는다.
    const getRowGroup = (owner) => {
      const group = [owner];
      let grew = true;
      while (grew) {
        grew = false;
        clusters.forEach((c) => {
          if (group.includes(c)) return;
          if (String(c.floor ?? "") !== String(owner.floor ?? "")) return;
          if (
            Math.abs(c.top - owner.top) >= SEAT_HEIGHT * 2 ||
            Math.abs(c.bottom - owner.bottom) >= SEAT_HEIGHT * 2
          ) {
            return;
          }
          const near = group.some(
            (g) => Math.max(0, c.left - g.right, g.left - c.right) <= CLUSTER_GAP * 2
          );
          if (near) {
            group.push(c);
            grew = true;
          }
        });
      }
      return group;
    };

    const curveCache = new Map();
    const curvesDrawn = new Set();

    for (let i = 0; i < clusters.length; i += 1) {
      for (let j = i + 1; j < clusters.length; j += 1) {
        const a = clusters[i];
        const b = clusters[j];
        if (a.key === b.key) continue;
        // BOX석은 작은 조각이라 구분선 대상에서 제외
        if (BOX_SECTION.test(a.section ?? "") || BOX_SECTION.test(b.section ?? "")) continue;

        const overlapTop = Math.max(a.top, b.top);
        const overlapBottom = Math.min(a.bottom, b.bottom);
        const overlapLeft = Math.max(a.left, b.left);
        const overlapRight = Math.min(a.right, b.right);

        // 좌우로 이웃 → 세로선
        const leftCluster =
          a.right <= b.left ? a : b.right <= a.left ? b : null;
        if (leftCluster && overlapBottom > overlapTop) {
          const rightCluster = leftCluster === a ? b : a;
          if (String(a.floor ?? "") !== String(b.floor ?? "")) continue; // 층 사이는 위에서 만든 층 경계선이 맡는다
          const sameFloorPair = String(a.floor ?? "") === String(b.floor ?? "");
          if (!SHOW_SECTION_DIVIDERS && sameFloorPair) continue;
          const gapLeft = leftCluster.right;
          const gapRight = rightCluster.left;

          const blocked = clusters.some(
            (c) =>
              c !== a &&
              c !== b &&
              c.right > gapLeft &&
              c.left < gapRight &&
              c.bottom > overlapTop &&
              c.top < overlapBottom
          );

          if (!blocked) {
            // 이웃한 두 덩어리 중 층 번호가 낮은 쪽(안쪽 층)이 기준 층이 아닐 때만,
            // 그 층 좌석 전체(하단 줄 포함)의 맨 아래까지 선을 확장
            const innerCluster =
              getFloorNumber(a.floor) <= getFloorNumber(b.floor) ? a : b;

            let extendedBottom = Math.max(a.bottom, b.bottom);
            if (!isBaseFloor(innerCluster)) {
              extendedBottom = clusters
                .filter(
                  (c) => String(c.floor ?? "") === String(innerCluster.floor ?? "")
                )
                .reduce((v, c) => Math.max(v, c.bottom), extendedBottom);
            }

            const top = Math.min(a.top, b.top);
            dividers.push({
              key: `v-${i}-${j}`,
              type: "vertical",
              left: (gapLeft + gapRight) / 2,
              top,
              height: extendedBottom - top,
            });
          }
          continue;
        }

        // 상하로 이웃 → 가로선
        const topCluster =
          a.bottom <= b.top ? a : b.bottom <= a.top ? b : null;
        if (topCluster && overlapRight > overlapLeft) {
          const bottomCluster = topCluster === a ? b : a;
          if (floorsSeparated && String(topCluster.floor ?? "") !== String(bottomCluster.floor ?? "")) continue;
          if (String(a.floor ?? "") !== String(b.floor ?? "")) continue; // 층 사이는 위에서 만든 층 경계선이 맡는다
          const gapTop = topCluster.bottom;
          const gapBottom = bottomCluster.top;

          const blocked = clusters.some(
            (c) =>
              c !== a &&
              c !== b &&
              c.bottom > gapTop &&
              c.top < gapBottom &&
              c.right > overlapLeft &&
              c.left < overlapRight
          );

          const topIndex = topCluster === a ? i : j;
          const sameFloor =
            String(topCluster.floor ?? "") === String(bottomCluster.floor ?? "");

          if (sameFloor) {
            const rowGroup = getRowGroup(topCluster);
            const groupKey = Math.min(...rowGroup.map((c) => clusters.indexOf(c)));

            if (!curveCache.has(groupKey)) {
              const lower = clusters.filter(
                (c) =>
                  c.key !== topCluster.key &&
                  String(c.floor ?? "") === String(topCluster.floor ?? "") &&
                  c.top > topCluster.top &&
                  !rowGroup.includes(c) &&
                  !BOX_SECTION.test(c.section ?? "")
              );
              curveCache.set(
                groupKey,
                buildBottomCurve({ members: rowGroup.flatMap((c) => c.members) }, lower, {
                  seatWidth: SEAT_WIDTH,
                  labelOffset: LABEL_OFFSET,
                  labelHeight: LABEL_HEIGHT,
                })
              );
            }

            const curvePath = curveCache.get(groupKey);
            if (curvePath && curveCrossesSeats(curvePath, rowGroup)) continue; // 좌석을 뚫는 곡선은 그리지 않는다
            if (curvePath) {
              if (!curvesDrawn.has(groupKey)) {
                curvesDrawn.add(groupKey);
                dividers.push({ key: `c-${groupKey}`, type: "curve", path: curvePath, owners: rowGroup });
              }
              continue; // 곡선을 그렸으면 직선은 그리지 않는다
            }
          }

          if (!blocked) {
            // 윗층 좌석 전체(양측 열 포함)의 좌우 범위까지 선을 확장
            const upperFloorClusters = clusters.filter(
              (c) => String(c.floor ?? "") === String(topCluster.floor ?? "")
            );
            const left = Math.min(
              a.left,
              b.left,
              ...upperFloorClusters.map((c) => c.left)
            );
            const right = Math.max(
              a.right,
              b.right,
              ...upperFloorClusters.map((c) => c.right)
            );
            // 기준층은 구역 라벨이 덩어리 바로 아래에 붙으므로 선은 그 아래로 내리고, 자리가 없으면 긋지 않는다
            const labelRoom = isBaseFloor(topCluster) ? LABEL_OFFSET + LABEL_HEIGHT + 3 : 0;
            if (gapBottom - gapTop < labelRoom + 4) continue;
            const y = Math.max((gapTop + gapBottom) / 2, gapTop + labelRoom);
            const yKey = Math.round(y);

            // 같은 높이의 선은 하나로 합쳐 끊기지 않게
            const prev = horizontals.get(yKey);
            if (prev) {
              prev.left = Math.min(prev.left, left);
              prev.right = Math.max(prev.right, right);
            } else {
              horizontals.set(yKey, { key: `h-${yKey}`, top: y, left, right });
            }
          }
        }
      }
    }

    horizontals.forEach((line) => {
      dividers.push({
        key: line.key,
        type: "horizontal",
        left: line.left,
        top: line.top,
        width: line.right - line.left,
      });
    });

    // 5) 스테이지: 전체 좌석 중 가장 위 좌표 기준 STAGE_GAP 위
    const baseClusters = clusters.filter(isBaseFloor);
    const baseLeft = Math.min(...baseClusters.map((c) => c.left));
    const baseRight = Math.max(...baseClusters.map((c) => c.right));

    const baseWidth = baseRight - baseLeft;
    const mid = (baseLeft + baseRight) / 2;

    let stageTop = allTop - STAGE_GAP - STAGE_HEIGHT;
    let stageLeft = baseLeft;
    let stageRight = baseRight;

    // 날개 구역이 있는 대극장: 가운데 주 구역의 맨 앞줄 폭에 맞춘다
    const mainCluster = baseClusters
      .filter((c) => c.left <= mid && c.right >= mid)
      .sort((a, b) => b.members.length - a.members.length)[0];

    if (mainCluster) {
      const front = mainCluster.members.filter((m) => m.top <= mainCluster.top + SEAT_HEIGHT);
      const frontLeft = Math.min(...front.map((m) => m.left));
      const frontRight = Math.max(...front.map((m) => m.right));

      // 주 구역 앞줄이 기준층 폭보다 훨씬 좁다 = 양옆 날개 구역이 있는 대극장
      if (frontRight - frontLeft < baseWidth * 0.6) {
        const width = baseWidth * STAGE_WING_RATIO;
        const center = (frontLeft + frontRight) / 2;
        stageLeft = center - width / 2;
        stageRight = center + width / 2;
      }
    }

    if (mainCluster) {
      const front = mainCluster.members.filter((m) => m.top <= mainCluster.top + SEAT_HEIGHT);
      const frontLeft = Math.min(...front.map((m) => m.left));
      const frontRight = Math.max(...front.map((m) => m.right));

      // 주 구역 앞줄이 기준층 폭보다 훨씬 좁다 = 양옆 날개 구역이 있는 대극장
      if (frontRight - frontLeft < baseWidth * 0.6) {
        const width = baseWidth * STAGE_WING_RATIO;
        const center = (frontLeft + frontRight) / 2;
        stageLeft = center - width / 2;
        stageRight = center + width / 2;
      }

      // 스테이지 뒤(위)에 가운데를 지나는 좌석 덩어리(합창석)가 있는 홀
      const above = baseClusters.filter(
        (c) =>
          c !== mainCluster &&
          c.left <= mid &&
          c.right >= mid &&
          c.bottom < mainCluster.top - STAGE_GAP
      );

      if (above.length) {
        const aLeft = Math.min(...above.map((c) => c.left));
        const aRight = Math.max(...above.map((c) => c.right));
        const aBottom = Math.max(...above.map((c) => c.bottom));
        const under = baseClusters.filter(
          (c) =>
            !above.includes(c) &&
            c.top >= aBottom &&
            c.right > aLeft &&
            c.left < aRight
        );
        const frontTop = Math.min(...under.map((c) => c.top), mainCluster.top);

        // 스테이지가 들어갈 공간이 있을 때만 '합창석 앞'에 둔다.
        // 공간이 없으면 스테이지 바로 앞 좌석(OP석 등)으로 보고, 스테이지는 맨 위에 둔다.
        if (frontTop - aBottom >= STAGE_GAP * 1.5 + STAGE_HEIGHT) {
          stageLeft = aLeft;
          stageRight = aRight;
          // 합창석 맨 아랫줄과 오케스트라 맨 윗줄 사이의 한가운데
          stageTop = (aBottom + frontTop) / 2 - STAGE_HEIGHT / 2;

          // 스테이지가 합창석과 오케스트라를 나누므로, 합창석 아래 곡선은 지운다
          for (let i = dividers.length - 1; i >= 0; i -= 1) {
            if (
              dividers[i].type === "curve" &&
              dividers[i].owners?.some((c) => above.includes(c))
            ) {
              dividers.splice(i, 1);
            }
          }
        }
      }
    }

    const stage = {
      left: (stageLeft + stageRight) / 2,
      width: stageRight - stageLeft,
      top: stageTop,
    };

    // 6) 전체 범위로 맵 크기와 이동량 계산
    // hallBounds: 전 층 기준 가로 범위. 어느 층을 봐도 맵 폭이 같아져 fit(축소 비율)이 같아진다.
    const minX = Math.min(
      allLeft,
      stage.left - stage.width / 2,
      hallBounds ? hallBounds.minX : Infinity
    );
    const maxX = Math.max(
      allRight,
      stage.left + stage.width / 2,
      hallBounds ? hallBounds.maxX : -Infinity
    );
    const minY = Math.min(stage.top, allTop);
    const maxY =
      Math.max(...clusters.map((c) => c.bottom)) + LABEL_OFFSET + LABEL_HEIGHT;

    return {
      labels,
      dividers,
      stage,
      offsetX: MAP_PADDING_X - minX,
      offsetY: -minY,
      width: maxX - minX + MAP_PADDING_X * 2,
      height: maxY - minY + MAP_PADDING_BOTTOM,
    };
  };

export default function SeatSelect() {
  const { scheduleId } = useParams();
  const navigate = useNavigate();

  const [seats, setSeats] = useState([]);
  const [selectedSeats, setSelectedSeats] = useState([]);

  const [loading, setLoading] = useState(true);
  const [holding, setHolding] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const [captchaOpen, setCaptchaOpen] = useState(false);
  const [captchaId, setCaptchaId] = useState("");
  const [captchaImage, setCaptchaImage] = useState("");
  const [captchaInput, setCaptchaInput] = useState("");
  const [captchaLoading, setCaptchaLoading] = useState(false);

  const [captchaVerified, setCaptchaVerified] = useState(false);
  const captchaVerifiedRef = useRef(false);
    useEffect(() => {
      captchaVerifiedRef.current = captchaVerified;
    }, [captchaVerified]);

  const [pendingBooking, setPendingBooking] = useState(null);
  const [bookingBlock, setBookingBlock] = useState(null); // "BOOKING_NOT_OPEN" | "BOOKING_CLOSED"
  const [requestBlocked, setRequestBlocked] = useState(false);
  const [scheduleNotFound, setScheduleNotFound] = useState(false);
  const [sameDayNoticeOpen, setSameDayNoticeOpen] = useState(false);
  const [captchaError, setCaptchaError] = useState("");
  const reloadRef = useRef(null);
  const captchaInputRef = useRef(null);

  const [scheduleInfo, setScheduleInfo] = useState(null);

  const totalPrice = useMemo(
    () =>
      selectedSeats.reduce(
        (total, seat) => total + Number(seat.price ?? 0),
        0
      ),
    [selectedSeats]
  );

  const gradeColorMap = useMemo(
    () => getGradeColorMap(seats),
    [seats]
  );

  // 실제 DB 좌석 조회
  const loadSeats = useCallback(async (silent = false) => {
    if (!scheduleId) {
      setScheduleNotFound(true);
      setLoading(false);
      return;
    }

    if (silent !== true) setLoading(true);
    setError("");

    try {
      const response = await getSeats(scheduleId);
      const seatList = Array.isArray(response.data)
        ? response.data
        : [];

      setSeats(seatList);

      setSelectedSeats((current) =>
        current
          .filter((selectedSeat) => {
            const latestSeat = seatList.find(
              (seat) =>
                seat.scheduleSeatId === selectedSeat.scheduleSeatId
            );

            return latestSeat?.status === "AVAILABLE";
          })
          .map((selectedSeat) =>
            seatList.find(
              (seat) =>
                seat.scheduleSeatId === selectedSeat.scheduleSeatId
            )
          )
      );
    } catch (err) {
      const code = err.response?.data?.code;

      if (code === "SEAT_CAPTCHA_REQUIRED") {
        // 조회가 너무 잦아 인증이 풀림: 선택 좌석을 비우고 보안문자를 다시 요구
        setCaptchaVerified(false);
        setSelectedSeats([]);
        setCaptchaOpen(true);
        loadCaptcha();
        return;
      }

      if (code === "BOOKING_NOT_OPEN" || code === "BOOKING_CLOSED") {
        setSeats([]);
        setBookingBlock(code);
        return;
      }

      if (err.response?.status === 404) {
        setSeats([]);
        setScheduleNotFound(true);
        return;
      }

      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [scheduleId]);

  const [refreshing, setRefreshing] = useState(false);

  const refreshSeats = async () => {
    if (refreshing) return;
    setRefreshing(true);
    try {
      await loadSeats(true);
    } finally {
      setRefreshing(false);
    }
  };

  const checkPending = useCallback(async () => {
    if (!scheduleId) return null;
    try {
      const pending = await getMyPendingBooking(scheduleId);
      setPendingBooking(pending);
      return pending;
    } catch {
      return null;
    }
  }, [scheduleId]);

useEffect(() => {
  checkPending();
}, [checkPending]);

useEffect(() => {
  setSameDayNoticeOpen(isPerformanceDay(scheduleInfo?.startAt));
}, [scheduleInfo?.startAt]);

  // CAPTCHA 발급
  const loadCaptcha = useCallback(async () => {
  setCaptchaLoading(true);
  setCaptchaError("");
  setCaptchaInput("");
  setCaptchaVerified(false);

  try {
    const response = await getSeatCaptcha();
    const data = response.data.data;

    setCaptchaId(data.captchaId ?? "");
    setCaptchaImage(data.image ?? "");
  } catch (err) {
    if (err.response?.data?.code === "SEAT_REQUEST_LIMIT") {
      setCaptchaOpen(false);
      setRequestBlocked(true);
      return;
    }
    setCaptchaError("보안문자를 불러오지 못했습니다. 새로고침을 눌러 주세요.");
  } finally {
    setCaptchaLoading(false);
  }
}, []);

  // 서버에 저장된 보안문자 인증 상태 확인
  const checkCaptchaStatus = useCallback(async (allowSkip) => {
    if (allowSkip) {
      try {
        const response = await getSeatCaptchaStatus();

        if (response.data.data.verified) {
          setCaptchaVerified(true);
          setCaptchaOpen(false);
          return;
        }
      } catch (err) {
        // 상태 조회에 실패하면 안전하게 보안문자를 요구한다.
      }
    }

    setCaptchaVerified(false);
    setCaptchaOpen(true);
    loadCaptcha();
  }, [loadCaptcha]);

  // 새 보안문자가 뜰 때마다 페이지 맨 위로 올린다
  useEffect(() => {
    if (captchaOpen) {
      window.scrollTo({ top: 0, left: 0, behavior: "auto" });
    }
  }, [captchaOpen]);

  // 보안문자가 뜰 때, 그리고 검증·재발급이 끝난 직후(오답 재입력 포함)에 입력창에 포커스 (PC 화면 너비에서만)
  useEffect(() => {
    if (!window.matchMedia("(min-width: 600px)").matches) return;

    if (captchaOpen && !loading && !sameDayNoticeOpen && !pendingBooking && !captchaLoading) {
      captchaInputRef.current?.focus({ preventScroll: true });
    }
  }, [captchaOpen, loading, sameDayNoticeOpen, pendingBooking, captchaLoading, captchaImage]);

  // 다른 회차로 이동하면 이전 회차의 에러 화면 상태를 지운다
  useEffect(() => {
    setBookingBlock(null);
    setScheduleNotFound(false);
  }, [scheduleId]);

  // 회차가 바뀔 때마다 좌석 새로 조회
  useEffect(() => {
    loadSeats();
  }, [loadSeats]);

  // 캡챠 확인: 새로고침 직후의 같은 회차에서만 인증을 유지한다.
  // 다른 회차로 바꾸면 새 예매이므로 항상 캡챠를 요구한다.
  useEffect(() => {
    if (reloadRef.current === null) {
      reloadRef.current = {
        scheduleId: String(scheduleId),
        granted: consumeReloadFlag(scheduleId),
      };
    }

    const allowSkip =
      reloadRef.current.granted &&
      reloadRef.current.scheduleId === String(scheduleId);

    checkCaptchaStatus(allowSkip);
  }, [checkCaptchaStatus, scheduleId]);

  // 공연명·일정·회차 목록
  useEffect(() => {
    if (!scheduleId) return undefined;
    let cancelled = false;

    setScheduleInfo(null);
    getScheduleInfo(scheduleId)
      .then((response) => {
        if (!cancelled) setScheduleInfo(response.data);
      })
      .catch((err) => {
        console.error("회차 정보 조회 실패:", err);
        if (!cancelled) setScheduleInfo(null);
      });

    return () => {
      cancelled = true;
    };
  }, [scheduleId]);

  // 새로고침·탭 닫기·주소 이동 때만 발생한다. 라우터 이동에서는 발생하지 않는다.
  useEffect(() => {
    const markReload = () => {
      if (!captchaVerifiedRef.current) return; // 이번 방문에서 인증한 경우에만 유지
      try {
        sessionStorage.setItem(RELOAD_FLAG, String(scheduleId));
      } catch (err) {
        // 저장소를 쓸 수 없으면 새로고침도 캡챠를 다시 요구한다.
      }
    };

    window.addEventListener("pagehide", markReload);
    return () => window.removeEventListener("pagehide", markReload);
  }, [scheduleId]);

  // CAPTCHA 검증
  const submitCaptcha = async () => {
  if (captchaLoading) return;
  if (composingRef.current || /[^A-Z0-9]/.test(captchaInput)) return;

  if (!captchaId) {
    setCaptchaError("보안문자를 새로 발급해 주세요.");
    return;
  }
  if (captchaInput.length < CAPTCHA_LENGTH) {
    setCaptchaError(`보안문자 ${CAPTCHA_LENGTH}자리를 모두 입력해 주세요.`);
    return;
  }

  setCaptchaLoading(true);
  setCaptchaError("");

  try {
    await verifySeatCaptcha(captchaId, captchaInput.trim());
    setCaptchaVerified(true);
    setCaptchaOpen(false);
    setError("");
  } catch (err) {
    const status = err.response?.status;

    if (status === 400) {
      // 오답: 같은 이미지로 다시 입력
      setCaptchaInput("");
      setCaptchaError("보안문자가 일치하지 않습니다. 다시 입력해 주세요.");
    } else if (status === 410) {
      // 만료 또는 오답 횟수 초과: 새로 발급
      await loadCaptcha();
      setCaptchaError("보안문자가 만료되었거나 오답 횟수를 초과해 새로 발급했습니다.");
    } else {
      setCaptchaError(getErrorMessage(err));
    }
  } finally {
    setCaptchaLoading(false);
  }
};

const composingRef = useRef(false); // 한글 등 조합 입력 중인지

const sanitizeCaptcha = (raw) =>
  raw.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, CAPTCHA_LENGTH);

const handleCaptchaChange = (event) => {

  const raw = event.target.value;

  if (HANGUL_PATTERN.test(raw)) {
    setCaptchaError("한글은 입력할 수 없습니다.");
  } else {
    setCaptchaError("");
  }

  // 조합 중에는 입력창 값을 그대로 둔다.
  // 조합 중에 값을 고쳐 쓰면 입력기가 기억하는 조합 구간과 어긋나 앞 글자가 지워진다.
  if (composingRef.current) {
    setCaptchaInput(raw);
    return;
  }

  setCaptchaInput(sanitizeCaptcha(raw));
};

const handleCaptchaCompositionStart = () => {
  composingRef.current = true;
};

const handleCaptchaCompositionEnd = (event) => {
  composingRef.current = false;
  // 조합이 끝난 뒤에 한글 등을 걸러낸다.
  setCaptchaInput(sanitizeCaptcha(event.target.value));
};

  // 좌석 클릭은 화면상 선택만 수행한다.
  const toggleSeat = (seat) => {
    if (!captchaVerified || holding) return;
    if (seat.status !== "AVAILABLE") return;

    setError("");
    setMessage("");

    setSelectedSeats((current) => {
      const alreadySelected = current.some(
        (item) =>
          item.scheduleSeatId === seat.scheduleSeatId
      );

      if (alreadySelected) {
        return current.filter(
          (item) =>
            item.scheduleSeatId !== seat.scheduleSeatId
        );
      }

      if (current.length >= MAX_SEATS) {
        setError(
          `좌석은 최대 ${MAX_SEATS}개까지 선택할 수 있습니다.`
        );
        return current;
      }

      return [...current, seat];
    });
  };

  const resetSeats = () => {
    if (holding) return;

    setSelectedSeats([]);
    setError("");
    setMessage("");
  };

  const handleScheduleChange = (event) => {
    const nextId = event.target.value;
    if (!nextId || String(nextId) === String(scheduleId)) return;

    if (
      selectedSeats.length > 0 &&
      !window.confirm("회차를 변경하면 선택한 좌석이 초기화됩니다. 변경할까요?")
    ) {
      return;
    }

    setSelectedSeats([]);
    setMessage("");
    setError("");
    navigate(`/schedules/${nextId}/seats`);
  };

  const handleCancelAndRebook = async () => {
    try {
      await cancelBooking(pendingBooking.bookingId, "재예매");
      setPendingBooking(null);
      setSelectedSeats([]);
      await loadSeats();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleGoPayment = () => {
    navigate(`/payments/${pendingBooking.bookingId}`);
  };

  // 다음 버튼을 눌렀을 때만 임시 선점
  const continueBooking = async () => {
    if (pendingBooking) return;
    if (!captchaVerified) {
      setError("먼저 보안문자 인증을 완료해 주세요.");
      setCaptchaOpen(true);
      return;
    }

    if (selectedSeats.length === 0) {
      setError("좌석을 선택해 주세요.");
      return;
    }

    if (selectedSeats.length > MAX_SEATS) {
      setError(
        `좌석은 최대 ${MAX_SEATS}개까지 선택할 수 있습니다.`
      );
      return;
    }

    setHolding(true);
    setError("");
    setMessage("");

    try {
      const scheduleSeatIds = selectedSeats.map(
        (seat) => seat.scheduleSeatId
      );

      await holdSeats(scheduleSeatIds);

      navigate("/booking/confirm", {
        state: { scheduleId, scheduleSeatIds },
      });
    } catch (err) {
      const code = err.response?.data?.code;

      if (code === "PENDING_BOOKING_EXISTS") {
        setPendingBooking({ bookingId: err.response.data.data?.bookingId });
        return;
      }

      if (code === "BOOKING_NOT_OPEN" || code === "BOOKING_CLOSED") {
        setBookingBlock(code);
        return;
      }

      if (code === "SEAT_CAPTCHA_REQUIRED") {
        // 세션 만료: 선택 좌석도 초기화하고 보안문자를 다시 요구
        setCaptchaVerified(false);
        setSelectedSeats([]);
        setCaptchaOpen(true);
        loadCaptcha();
      }

      await loadSeats();
      setError(getErrorMessage(err));
    } finally {
      setHolding(false);
    }
  };

  // DB 좌표를 이용한 좌석 배치
  const positionedSeats = useMemo(() => {
    return [...seats].sort((a, b) => {
      const ay = Number(a.posY ?? 0);
      const by = Number(b.posY ?? 0);

      if (ay !== by) return ay - by;

      return Number(a.posX ?? 0) - Number(b.posX ?? 0);
    });
  }, [seats]);

  const floorKeys = useMemo(
    () =>
      [...new Set(positionedSeats.map((s) => String(s.floor ?? "")))].sort(
        (x, y) => getFloorNumber(x) - getFloorNumber(y)
      ),
    [positionedSeats]
  );
  const fullMap = useMemo(() => buildSeatMap(positionedSeats), [positionedSeats]);
  const useFloorTabs =
    floorKeys.length > 1 && !!fullMap && fullMap.height > FLOOR_TAB_MIN_HEIGHT;

  const [floorTab, setFloorTab] = useState("");
  const activeFloor = useFloorTabs
    ? floorKeys.includes(floorTab) ? floorTab : floorKeys[0]
    : null;

  const visibleSeats = useMemo(
    () =>
      activeFloor === null
        ? positionedSeats
        : positionedSeats.filter((s) => String(s.floor ?? "") === activeFloor),
    [positionedSeats, activeFloor]
  );
  // 전 층 지도에서 가로 범위를 역산한다 (offsetX = MAP_PADDING_X - minX, width = maxX - minX + 2*MAP_PADDING_X)
  const hallBounds = useMemo(() => {
    if (!fullMap) return null;
    const minX = MAP_PADDING_X - fullMap.offsetX;
    return { minX, maxX: minX + fullMap.width - MAP_PADDING_X * 2 };
  }, [fullMap]);

  const seatMap = useMemo(
    () => (activeFloor === null ? fullMap : buildSeatMap(visibleSeats, hallBounds)),
    [activeFloor, fullMap, visibleSeats, hallBounds]
  );

  const gradeLegend = useMemo(() => {
    return [...gradeColorMap.entries()].map(
      ([grade, color]) => ({ grade, color })
    );
  }, [gradeColorMap]);

  // DB 좌표만으로 층/구역 덩어리, 라벨, 구분선, 스테이지 위치, 맵 크기를 계산

  if (scheduleNotFound) {
    return (
      <ErrorPage
        status="404"
        title="공연 회차를 찾을 수 없어요"
        description="없어진 회차이거나 잘못된 주소입니다. 공연 목록에서 다시 선택해 주세요."
        actions={[
          { label: "홈으로", to: "/" },
          { label: "공연 보러 가기", to: "/performances" },
        ]}
      />
    );
  }

  if (requestBlocked) {
    return (
      <ErrorPage
        status="429"
        actions={[
          { label: "홈으로", to: "/" },
          { label: "공연 보러 가기", to: "/performances" },
        ]}
      />
    );
  }

  if (bookingBlock) {
    return (
      <ErrorPage
        status="invalid"
        description={
          bookingBlock === "BOOKING_NOT_OPEN"
            ? "아직 예매가 시작되지 않은 공연입니다. 예매 오픈 시간 이후에 이용해 주세요."
            : "예매가 종료된 공연입니다."
        }
        actions={[
          { label: "홈으로", to: "/" },
          { label: "공연 보러 가기", to: "/performances" },
        ]}
      />
    );
  }

  return (
    <div className="to-seat-page">
      <header className="to-seat__header">
        <h1 className="to-seat__title">좌석 선택</h1>
        <p>
          원하는 좌석을 선택해 주세요. 최대 {MAX_SEATS}석까지
          선택할 수 있습니다.
        </p>
      </header>

      <nav className="to-seat__steps" aria-label="예매 진행 단계">
        {["관람일·회차", "좌석 선택", "예매 확인·결제", "예매 완료"].map((step, index) => (
          <span className={index === 1 ? "is-active" : ""} key={step}>
            <b>{index + 1}</b>
            {step}
          </span>
        ))}
      </nav>

      {error && (
        <p className="to-seat__error" role="alert">
          {error}
        </p>
      )}

      {message && (
        <p className="to-seat__success" role="status">
          {message}
        </p>
      )}

      <div className="to-seat__layout">
        <main className="to-seat__panel">

          {loading ? (
            <div className="to-seat__loading" role="status" aria-live="polite">
              <span className="to-seat__loading-spinner" aria-hidden="true" />
              <p>좌석 정보를 불러오고 있어요</p>
            </div>
          ) : seats.length === 0 ? (
            <div className="to-seat__empty" role="status">
              <div className="to-seat__empty-message">
                <strong>좌석 정보가 없습니다.</strong>
                <span>다른 공연을 선택해 주세요.</span>
              </div>
            </div>
                      ) : (
            <>
              {useFloorTabs && (
                <div className="to-seat__floor-tabs" role="tablist" aria-label="층 선택">
                  {floorKeys.map((key) => {
                    const count = selectedSeats.filter((s) => String(s.floor ?? "") === key).length;
                    return (
                      <button
                        key={key}
                        type="button"
                        role="tab"
                        aria-selected={key === activeFloor}
                        className={`to-seat__floor-tab${key === activeFloor ? " is-active" : ""}`}
                        onClick={() => setFloorTab(key)}
                      >
                        {key === "" ? "전체" : formatFloor(key)}
                        {count > 0 && <b>{count}</b>}
                      </button>
                    );
                  })}
                </div>
              )}
              <SeatMapViewport
                key={`${scheduleId}-${activeFloor ?? "all"}`}
                contentWidth={seatMap.width}
                contentHeight={seatMap.height}
                onRefresh={refreshSeats}
                refreshing={refreshing}
              >
              
                <div
                  className="to-seat__map"
                  style={{
                    width: `${seatMap.width}px`,
                    minWidth: `${seatMap.width}px`,
                    height: `${seatMap.height}px`,
                  }}
                >
                  <div
                    className="to-seat__stage to-seat__stage--map"
                    style={{
                      left: `${seatMap.stage.left + seatMap.offsetX}px`,
                      top: `${seatMap.stage.top + seatMap.offsetY}px`,
                      width: `${seatMap.stage.width}px`,
                    }}
                  >
                    STAGE
                  </div>
                    {seatMap.dividers
                      .filter((line) => line.type === "curve")
                      .map((line) => (
                        <svg
                          key={line.key}
                          className="to-seat__curve-divider"
                          width={seatMap.width}
                          height={seatMap.height}
                          aria-hidden="true"
                        >
                          <path
                            d={line.path}
                            style={{ fill: "none", stroke: "#D9DDE5", strokeWidth: 1 }}
                            transform={`translate(${seatMap.offsetX} ${seatMap.offsetY})`}
                          />
                        </svg>
                      ))}

                    {seatMap.dividers
                      .filter((line) => line.type !== "curve")
                      .map((line) => (
                      <div
                        key={line.key}
                        className={
                          line.type === "vertical"
                            ? "to-seat__section-divider"
                            : "to-seat__floor-divider"
                        }
                        style={
                          line.type === "vertical"
                            ? {
                                left: `${line.left + seatMap.offsetX}px`,
                                top: `${line.top + seatMap.offsetY}px`,
                                height: `${line.height}px`,
                              }
                            : {
                                left: `${line.left + seatMap.offsetX}px`,
                                top: `${line.top + seatMap.offsetY}px`,
                                width: `${line.width}px`,
                              }
                        }
                        aria-hidden="true"
                      />
                  ))}

                  {seatMap.labels.map((label) => (
                    <span
                      key={label.key}
                      className={`to-seat__section-label${
                        label.box ? ` to-seat__section-label--box to-seat__section-label--${label.anchor}` : ""
                      }`}
                      style={{
                        left: `${label.left + seatMap.offsetX}px`,
                        top: `${label.top + seatMap.offsetY}px`,
                      }}
                      aria-hidden="true"
                    >
                      {label.text}
                    </span>
                  ))}

                  {visibleSeats.map((seat) => {
                    const selected = selectedSeats.some(
                      (item) =>
                        item.scheduleSeatId === seat.scheduleSeatId
                    );

                    const available = seat.status === "AVAILABLE";
                    const wheelchair = isWheelchairSeat(seat);

                    return (
                      <button
                        key={seat.scheduleSeatId}
                        type="button"
                        className={getSeatClassName(
                          seat,
                          selected,
                          gradeColorMap
                        )}
                        style={{
                          position: "absolute",
                          left: 0,
                          top: 0,
                          transform: `translate(${Number(seat.posX ?? 0) + seatMap.offsetX}px, ${
                            Number(seat.posY ?? 0) + seatMap.offsetY
                          }px) rotate(${Number(seat.rotation) || 0}deg)`,
                          "--seat-grade-color": wheelchair
                            ? WHEELCHAIR_COLOR
                            : gradeColorMap.get(
                                String(seat.seatGrade ?? "").trim()
                              ) ?? GRADE_COLORS[0],
                        }}
                        disabled={
                          !captchaVerified || !available || holding
                        }
                        aria-label={[
                          formatSeatLabel(seat),
                          wheelchair ? "" : seat.seatGrade,
                          selected ? "선택됨" : "",
                          !available ? "선택 불가" : "",
                        ]
                          .filter(Boolean)
                          .join(" ")}
                        aria-pressed={selected}
                        onClick={() => toggleSeat(seat)}
                      >
                        {selected ? (
                          <span
                            className="to-seat__check"
                            aria-hidden="true"
                          >
                            ✓
                          </span>
                        ) : wheelchair ? (
                          <WheelchairIcon />
                        ) : null}
                      </button>
                    );
                  })}
                </div>
              </SeatMapViewport>
            </>
          )}
          {!loading && seats.length > 0 && (
            <div className="to-seat__legend">
              {gradeLegend.map(({ grade, color }) => (
                <span
                  className="to-seat__legend-item"
                  key={grade}
                >
                  <i
                    className="to-seat__legend-color"
                    style={{ backgroundColor: color }}
                  />
                  {formatGradeLegend(grade)}
                </span>
              ))}

              {seats.some(isWheelchairSeat) && (
                <span className="to-seat__legend-item">
                  <i
                    className="to-seat__legend-color to-seat__legend-color--icon"
                    style={{ backgroundColor: WHEELCHAIR_COLOR }}
                  >
                    <WheelchairIcon size={11} />
                  </i>
                  휠체어석
                </span>
              )}

              <span className="to-seat__legend-item">
                <i className="to-seat__legend-color is-selected" aria-hidden="true">
                  ✓
                </i>
                선택 좌석
              </span>

              <span className="to-seat__legend-item">
                <i className="to-seat__legend-color is-unavailable" />
                선택 불가
              </span>
            </div>
          )}
        </main>

        <aside className="to-seat__summary">
          <h2>선택 정보</h2>

          <div className="to-seat__show">
            <strong className="to-seat__show-title">
              {scheduleInfo?.performanceTitle ?? "공연 정보를 불러오는 중…"}
            </strong>
            {scheduleInfo?.venueName && (
              <span className="to-seat__show-venue">{scheduleInfo.venueName}</span>
            )}

            {scheduleInfo && scheduleInfo.schedules.length > 1 ? (
              <label className="to-seat__show-field">
                <span>관람 일시</span>
                <select
                  value={scheduleId}
                  onChange={handleScheduleChange}
                  disabled={holding}
                >
                  {scheduleInfo.schedules.map((option) => (
                    <option key={option.scheduleId} value={option.scheduleId}>
                      {formatSchedule(option.startAt)}
                    </option>
                  ))}
                </select>
              </label>
            ) : (
              scheduleInfo?.startAt && (
                <span className="to-seat__show-date">
                  {formatSchedule(scheduleInfo.startAt)}
                </span>
              )
            )}
          </div>

          <p>
            선택 좌석: {selectedSeats.length} / {MAX_SEATS}
          </p>

          <ul className="to-seat__selected-list">
            {selectedSeats.map((seat) => (
              <li
                className="to-seat__selected-item"
                key={seat.scheduleSeatId}
              >
                <span>
                  {formatSeatLabel(seat)}
                  <small>
                    {isWheelchairSeat(seat)
                      ? formatWheelchairTitle(seat.seatGrade)
                      : formatGradeLegend(seat.seatGrade)}
                  </small>
                </span>

                <strong>{formatMoney(seat.price)}</strong>
              </li>
            ))}
          </ul>

          {selectedSeats.length === 0 && (
            <p>선택한 좌석이 없습니다.</p>
          )}

          <div className="to-seat__total">
            <span>총 금액</span>
            <strong>{formatMoney(totalPrice)}</strong>
          </div>

          <button
            type="button"
            className="to-seat__button to-seat__button--reset"
            onClick={resetSeats}
            disabled={holding || selectedSeats.length === 0}
          >
            선택 초기화
          </button>

          <button
            type="button"
            className="to-seat__button to-seat__button--primary"
            onClick={continueBooking}
            disabled={
              loading ||
              holding ||
              selectedSeats.length === 0
            }
          >
            {holding ? "좌석 선점 중..." : "다음 단계"}
          </button>
        </aside>
      </div>

      {captchaOpen && !loading && !sameDayNoticeOpen && !pendingBooking && (
        <div className="to-seat__captcha-overlay">
          <div
            className="to-seat__captcha-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="to-seat-captcha-title"
          >
            <h2 id="to-seat-captcha-title">보안문자 인증</h2>

            <p>좌석 선택을 위해 보안문자를 입력해 주세요.</p>

            {captchaImage ? (
              <img
                className="to-seat__captcha-image"
                src={
                  captchaImage.startsWith("data:") ||
                  captchaImage.startsWith("http")
                    ? captchaImage
                    : `data:image/png;base64,${captchaImage}`
                }
                alt="좌석 보안문자"
              />
            ) : (
              <p>보안문자 이미지를 불러오지 못했습니다.</p>
            )}

            <form
              onSubmit={(event) => {
                event.preventDefault();
                submitCaptcha();
              }}
            >
            <div className="to-seat__captcha-field">
              <input
                className="to-seat__captcha-input"
                type="text"
                value={sanitizeCaptcha(captchaInput)}
                placeholder="보안문자 입력"
                readOnly
                tabIndex={-1}
                aria-hidden="true"
              />
              <input
                ref={captchaInputRef}
                className="to-seat__captcha-hidden-input"
                type="text"
                value={captchaInput}
                onChange={handleCaptchaChange}
                onCompositionStart={handleCaptchaCompositionStart}
                onCompositionEnd={handleCaptchaCompositionEnd}
                autoComplete="off"
                autoCapitalize="characters"
                spellCheck={false}
                aria-label="보안문자 입력"
                disabled={captchaLoading}
              />
            </div>

              {captchaError && (
                <p className="to-seat__captcha-error" role="alert">
                  {captchaError}
                </p>
              )}

              <div className="to-seat__captcha-actions">
                <button type="button" onClick={loadCaptcha} disabled={captchaLoading}>
                  새로고침
                </button>
                <button type="submit" disabled={captchaLoading}>
                  {captchaLoading ? "확인 중..." : "인증하기"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
      {sameDayNoticeOpen && !pendingBooking && (
      <div className="to-seat__modal-backdrop">
        <div className="to-seat__modal" role="dialog" aria-modal="true">
          <h3>공연 당일 예매 안내</h3>
          <p>
            결제 완료 후 취소·환불이 불가능합니다.
          </p>
          <div className="to-seat__modal-actions">
            <button
              type="button"
              className="is-primary"
              onClick={() => setSameDayNoticeOpen(false)}
            >
              확인했습니다
            </button>
          </div>
        </div>
      </div>
    )}
    {pendingBooking && (
      <div className="to-seat__modal-backdrop">
        <div className="to-seat__modal" role="dialog" aria-modal="true">
          <h3>결제 대기 중인 예매 내역이 있습니다.</h3>
          <div className="to-seat__modal-actions">
            <button type="button" onClick={handleCancelAndRebook}>
              취소 후 재예매
            </button>
            <button type="button" className="is-primary" onClick={handleGoPayment}>
              결제 대기 페이지로 이동
            </button>
          </div>
        </div>
      </div>
    )}
    </div>
  );
}