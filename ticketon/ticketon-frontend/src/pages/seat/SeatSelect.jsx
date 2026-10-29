import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import "./Seat.css";

import {
  getSeats,
  getSeatCaptcha,
  verifySeatCaptcha,
  holdSeats,
} from "../../services/seatService";
import { createBooking } from "../../services/bookingService";

const MAX_SEATS = 4;

const GRADE_PRIORITY = ["VIP", "R", "S", "A"];

const GRADE_COLORS = [
  "#7952B3",
  "#477BC1",
  "#399B79",
  "#D99535",
];

const WHEELCHAIR_COLOR = "#64748B";

const SEAT_WIDTH = 12;
const SEAT_HEIGHT = 14;
const SECTION_PADDING = 12;

const formatMoney = (amount) =>
  Number(amount ?? 0).toLocaleString("ko-KR") + "원";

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

export default function SeatSelect() {
  const { scheduleId } = useParams();
  const navigate = useNavigate();

  const [seats, setSeats] = useState([]);
  const [selectedSeats, setSelectedSeats] = useState([]);

  const [loading, setLoading] = useState(true);
  const [holding, setHolding] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const [captchaOpen, setCaptchaOpen] = useState(true);
  const [captchaId, setCaptchaId] = useState("");
  const [captchaImage, setCaptchaImage] = useState("");
  const [captchaInput, setCaptchaInput] = useState("");
  const [captchaLoading, setCaptchaLoading] = useState(false);
  const [captchaVerified, setCaptchaVerified] = useState(false);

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
  const loadSeats = useCallback(async () => {
    if (!scheduleId) {
      setError("공연 회차 정보가 없습니다.");
      setLoading(false);
      return;
    }

    setLoading(true);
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
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [scheduleId]);

  // CAPTCHA 발급
  const loadCaptcha = useCallback(async () => {
    setCaptchaLoading(true);
    setError("");
    setCaptchaInput("");
    setCaptchaVerified(false);

    try {
      const response = await getSeatCaptcha();
      const data = response.data.data;

      setCaptchaId(data.captchaId ?? "");
      setCaptchaImage(data.image ?? "");
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setCaptchaLoading(false);
    }
  }, []);

  useEffect(() => {
    loadSeats();
    loadCaptcha();
  }, [loadSeats, loadCaptcha]);

  // CAPTCHA 검증
  const submitCaptcha = async () => {
    if (!captchaId) {
      setError(
        "보안문자 식별자가 없습니다. 보안문자를 새로 발급해 주세요."
      );
      return;
    }

    if (!captchaInput.trim()) {
      setError("보안문자를 입력해 주세요.");
      return;
    }

    setCaptchaLoading(true);
    setError("");

    try {
      const response = await verifySeatCaptcha(
        captchaId,
        captchaInput.trim()
      );

      const data = response.data;
      const verified =
        data.verified ??
        data.success ??
        data.valid ??
        false;

      if (!verified) {
        setError(data.message || "보안문자가 일치하지 않습니다.");
        return;
      }

      setCaptchaVerified(true);
      setCaptchaOpen(false);
      setError("");
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setCaptchaLoading(false);
    }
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

  // 다음 버튼을 눌렀을 때만 임시 선점
  const continueBooking = async () => {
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

      // 1) 좌석 임시 선점
      await holdSeats(scheduleSeatIds);

      // 2) 결제 대기(PENDING) 예매 생성
      const bookingResponse = await createBooking(scheduleSeatIds);
      const booking = bookingResponse.data;

      // 3) 예매 확인 화면으로 이동 (여기서 '결제하기'로 /payments/:bookingId 이동)
      navigate("/booking/confirm", {
        state: {
          scheduleId,
          booking,
          selectedSeats,
        },
      });
      return;
    } catch (err) {
      setError(getErrorMessage(err));
      await loadSeats();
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

  const gradeLegend = useMemo(() => {
    return [...gradeColorMap.entries()].map(
      ([grade, color]) => ({ grade, color })
    );
  }, [gradeColorMap]);

  // 층별·구역별 좌석을 실제 좌표상 떨어진 영역으로 분리해 외곽선을 계산한다.
const sectionFrames = useMemo(() => {
  const SEAT_WIDTH = 12;
  const SEAT_HEIGHT = 14;
  const PADDING = 10;

  // 같은 층·구역의 좌석을 먼저 모은다.
  const groups = new Map();

  positionedSeats.forEach((seat) => {
    const floor = seat.floor ?? "미지정";
    const section = String(seat.section ?? "기타").trim() || "기타";
    const key = `${floor}::${section}`;

    if (!groups.has(key)) {
      groups.set(key, {
        floor,
        section,
        seats: [],
      });
    }

    groups.get(key).seats.push(seat);
  });

  const frames = [];

  groups.forEach((group, groupKey) => {
    const seats = [...group.seats].sort((a, b) => {
      const yDiff = Number(a.posY ?? 0) - Number(b.posY ?? 0);

      if (yDiff !== 0) return yDiff;

      return Number(a.posX ?? 0) - Number(b.posX ?? 0);
    });

    // 좌석 좌표상 서로 가까운 좌석끼리만 같은 영역으로 묶는다.
    const components = [];

    seats.forEach((seat) => {
      const x = Number(seat.posX ?? 0);
      const y = Number(seat.posY ?? 0);

      const seatBounds = {
        left: x,
        right: x + SEAT_WIDTH,
        top: y,
        bottom: y + SEAT_HEIGHT,
        seats: [seat],
      };

      // 기존 영역과 좌석 사이의 가로·세로 간격을 확인한다.
      const matchingIndexes = [];

      components.forEach((component, index) => {
        const horizontalGap = Math.max(
          0,
          component.left - seatBounds.right,
          seatBounds.left - component.right
        );

        const verticalGap = Math.max(
          0,
          component.top - seatBounds.bottom,
          seatBounds.top - component.bottom
        );

        // 인접 좌석의 간격은 좁고, 떨어진 좌석 묶음은 분리한다.
        if (horizontalGap <= 10 && verticalGap <= 24) {
          matchingIndexes.push(index);
        }
      });

      if (matchingIndexes.length === 0) {
        components.push(seatBounds);
        return;
      }

      const firstIndex = matchingIndexes[0];
      const target = components[firstIndex];

      target.left = Math.min(target.left, seatBounds.left);
      target.right = Math.max(target.right, seatBounds.right);
      target.top = Math.min(target.top, seatBounds.top);
      target.bottom = Math.max(target.bottom, seatBounds.bottom);
      target.seats.push(seat);

      // 좌석이 여러 기존 영역에 인접하면 해당 영역들을 하나로 합친다.
      for (
        let i = matchingIndexes.length - 1;
        i >= 1;
        i -= 1
      ) {
        const index = matchingIndexes[i];
        const other = components[index];

        target.left = Math.min(target.left, other.left);
        target.right = Math.max(target.right, other.right);
        target.top = Math.min(target.top, other.top);
        target.bottom = Math.max(target.bottom, other.bottom);
        target.seats.push(...other.seats);

        components.splice(index, 1);
      }
    });

    components.forEach((component, index) => {
      frames.push({
        key: `${groupKey}::${index}`,
        floor: group.floor,
        section: group.section,
        left: component.left - PADDING,
        top: component.top - PADDING,
        width:
          component.right -
          component.left +
          PADDING * 2,
        height:
          component.bottom -
          component.top +
          PADDING * 2,
      });
    });
  });

  return frames.sort((a, b) => {
    const floorDiff = Number(a.floor) - Number(b.floor);

    if (Number.isFinite(floorDiff) && floorDiff !== 0) {
      return floorDiff;
    }

    return a.section.localeCompare(b.section, "ko", {
      numeric: true,
    });
  });
}, [positionedSeats]);

  // 실제 floor 값이 제공되는 경우에만 층별 구분선을 계산한다.
  const floorDividers = useMemo(() => {
    const seatsWithFloor = positionedSeats.filter(
      (seat) =>
        seat.floor != null &&
        String(seat.floor).trim() !== ""
    );

    if (seatsWithFloor.length === 0) return [];

    const floorBounds = new Map();

    seatsWithFloor.forEach((seat) => {
      const floor = String(seat.floor).trim();
      const y = Number(seat.posY ?? 0);

      if (!floorBounds.has(floor)) {
        floorBounds.set(floor, { minY: y, maxY: y });
      } else {
        const bounds = floorBounds.get(floor);
        bounds.minY = Math.min(bounds.minY, y);
        bounds.maxY = Math.max(bounds.maxY, y);
      }
    });

    const floors = [...floorBounds.entries()].sort(
      ([a], [b]) =>
        Number(a) - Number(b)
    );

    const dividers = [];

    for (let index = 0; index < floors.length - 1; index += 1) {
      const current = floors[index][1];
      const next = floors[index + 1][1];

      dividers.push({
        key: `${floors[index][0]}-${floors[index + 1][0]}`,
        top: (current.maxY + next.minY) / 2,
      });
    }

    return dividers;
  }, [positionedSeats]);

  return (
    <div className="to-seat-page">
      <header className="to-seat__header">
        <h1 className="to-seat__title">좌석 선택</h1>
        <p>
          원하는 좌석을 선택해 주세요. 최대 {MAX_SEATS}석까지
          선택할 수 있습니다.
        </p>
      </header>

      <nav className="to-seat__stepper" aria-label="예매 단계">
        <span className="is-active">1. 좌석 선택</span>
        <span>2. 예매 정보 확인</span>
        <span>3. 결제</span>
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
          <div className="to-seat__stage">STAGE</div>

          {loading ? (
            <p>좌석 정보를 불러오는 중입니다...</p>
          ) : seats.length === 0 ? (
            <p>조회된 좌석이 없습니다.</p>
          ) : (
            <div className="to-seat__map">
              {sectionFrames.map((frame) => (
                <div
                  key={frame.key}
                  className="to-seat__section-frame"
                  style={{
                    left: `${frame.left}px`,
                    top: `${frame.top}px`,
                    width: `${frame.width}px`,
                    height: `${frame.height}px`,
                  }}
                  aria-hidden="true"
                >
                  <span className="to-seat__section-label">
                    {frame.section}구역
                  </span>

                  {frame.floor != null && (
                    <span className="to-seat__section-floor">
                      {frame.floor}층
                    </span>
                  )}
                </div>
              ))}

              {floorDividers.map((divider) => (
                <div
                  key={divider.key}
                  className="to-seat__floor-divider"
                  style={{ top: `${divider.top}px` }}
                  aria-hidden="true"
                />
              ))}

              {positionedSeats.map((seat) => {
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
                      left: `${Number(seat.posX ?? 0)}px`,
                      top: `${Number(seat.posY ?? 0)}px`,
                      "--seat-grade-color": wheelchair
                        ? WHEELCHAIR_COLOR
                        : gradeColorMap.get(
                            String(seat.seatGrade ?? "").trim()
                          ) ?? GRADE_COLORS[0],
                    }}
                    disabled={
                      !captchaVerified || !available || holding
                    }
                    title={[
                      seat.section,
                      seat.rowLabel,
                      seat.seatNumber,
                      wheelchair ? "휠체어석" : seat.seatGrade,
                      formatMoney(seat.price),
                      seat.status,
                    ].join(" / ")}
                    aria-label={[
                      seat.section,
                      seat.rowLabel,
                      seat.seatNumber,
                      wheelchair ? "휠체어석" : seat.seatGrade,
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
                      <span
                        className="to-seat__wheelchair"
                        aria-hidden="true"
                      >
                        <svg
                          viewBox="0 0 24 24"
                          width="16"
                          height="16"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="1.8"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                        >
                          <circle
                            cx="9"
                            cy="4"
                            r="2"
                            fill="currentColor"
                            stroke="none"
                          />
                          <path d="M8 8l3 1 2 5h5" />
                          <path d="M8 8l-2 7h7" />
                          <path d="M13 14l-2 4" />
                          <path d="M7 15a6 6 0 1 0 10 3" />
                        </svg>
                      </span>
                    ) : null}
                  </button>
                );
              })}
            </div>
          )}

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
                {grade}
              </span>
            ))}

            {seats.some(isWheelchairSeat) && (
              <span className="to-seat__legend-item">
                <i
                  className="to-seat__legend-color"
                  style={{ backgroundColor: WHEELCHAIR_COLOR }}
                />
                휠체어석 ♿
              </span>
            )}

            <span className="to-seat__legend-item">
              <i className="to-seat__legend-color is-selected" />
              선택 좌석
            </span>

            <span className="to-seat__legend-item">
              <i className="to-seat__legend-color is-unavailable" />
              선택 불가
            </span>
          </div>
        </main>

        <aside className="to-seat__summary">
          <h2>선택 정보</h2>

          <p>공연 회차: {scheduleId}</p>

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
                  {seat.floor != null ? `${seat.floor}층 ` : ""}
                  {seat.section ? `${seat.section}구역 ` : ""}
                  {seat.rowLabel ? `${seat.rowLabel}열 ` : ""}
                  {seat.seatNumber}번
                  <small>
                    {isWheelchairSeat(seat)
                      ? "휠체어석"
                      : seat.seatGrade}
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

      {captchaOpen && (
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

            <input
              className="to-seat__captcha-input"
              type="text"
              value={captchaInput}
              onChange={(event) =>
                setCaptchaInput(event.target.value.toUpperCase())
              }
              placeholder="보안문자 입력"
              autoComplete="off"
              disabled={captchaLoading}
            />

            <div className="to-seat__captcha-actions">
              <button
                type="button"
                onClick={loadCaptcha}
                disabled={captchaLoading}
              >
                새로고침
              </button>

              <button
                type="button"
                onClick={submitCaptcha}
                disabled={captchaLoading}
              >
                {captchaLoading ? "확인 중..." : "인증하기"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}