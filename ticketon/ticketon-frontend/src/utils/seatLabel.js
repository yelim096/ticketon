const TRUTHY = [true, 1, "1"];

export const isWheelchairSeat = (seat) =>
  TRUTHY.includes(seat?.isWheelchair) || TRUTHY.includes(seat?.is_wheelchair);

/**
 * 좌석 표기: 층·구역 + (일반석: 열·번호 / 휠체어석: "휠체어석 번호")
 * 휠체어석은 번호 체계가 따로라 열 번호를 쓰지 않는다.
 */
export const formatSeatLabel = (seat) => {
  if (!seat) return "";

  const place = [
    seat.floor != null && seat.floor !== "" ? `${seat.floor}층` : "",
    seat.section ? `${seat.section}구역` : "",
  ]
    .filter(Boolean)
    .join(" ");

  const position = isWheelchairSeat(seat)
    ? `휠체어석 ${seat.seatNumber ?? ""}번`
    : [seat.rowLabel ? `${seat.rowLabel}열` : "", `${seat.seatNumber ?? ""}번`]
        .filter(Boolean)
        .join(" ");

  return [place, position].filter(Boolean).join(" ");
};

const SINGLE_GRADE_NAME = "일반석"; // 전석 단일 등급일 때 쓰는 등급명    

export const WHEELCHAIR_TICKET_LABEL = "휠체어석";

// 좌석 등급 표기 형식: "VIP" → "VIP석", "일반석" → "일반석"
export const formatGradeLegend = (grade) => {
  const text = String(grade ?? "").trim();
  return `${text}${text.endsWith("석") ? "" : "석"}`;
};

// 등급 · 휠체어석. 전석 일반석이면 등급은 생략한다.
export const formatWheelchairTitle = (grade) =>
  !grade || String(grade).trim() === SINGLE_GRADE_NAME
    ? "휠체어석"
    : `${formatGradeLegend(String(grade).trim())} · 휠체어석`;
