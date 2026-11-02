import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import SeatMapViewport from "./SeatMapViewport";
import { formatSeatLabel, formatWheelchairTitle } from "../../utils/seatLabel";
import { getMyPendingBooking, cancelBooking } from "../../services/bookingService";
import "./Seat.css";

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

const CLUSTER_GAP = SEAT_HEIGHT * 2; // 이 간격 이내의 같은 층·구역 좌석은 한 덩어리
const STAGE_HEIGHT = 52;             // Seat.css의 .to-seat__stage height와 동일
const STAGE_GAP = 40;                // 스테이지와 가장 낮은 층 첫 줄 사이 간격
const LABEL_OFFSET = 6;
const LABEL_HEIGHT = 18;
const MAP_PADDING_X = 24;
const MAP_PADDING_BOTTOM = 8;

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
  const [pendingBooking, setPendingBooking] = useState(null);
  const [sameDayNoticeOpen, setSameDayNoticeOpen] = useState(false);
  const [captchaError, setCaptchaError] = useState("");
  const reloadRef = useRef(null);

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

  const gradeLegend = useMemo(() => {
    return [...gradeColorMap.entries()].map(
      ([grade, color]) => ({ grade, color })
    );
  }, [gradeColorMap]);

  // DB 좌표만으로 층/구역 덩어리, 라벨, 구분선, 스테이지 위치, 맵 크기를 계산
const seatMap = useMemo(() => {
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
    if (!multiSection || !cluster.section) return;

    labels.push({
      key: `section-${index}`,
      text: cluster.section,
      left: (cluster.left + cluster.right) / 2,
      top: cluster.bottom + LABEL_OFFSET,
    });
  });

  // 3-2) 나머지 층: 층마다 한 개, 전체 좌석 범위의 가로 중앙 / 그 층 맨 아래 줄 높이
  const floorGroups = new Map();
  clusters.forEach((cluster) => {
    if (isBaseFloor(cluster) || cluster.floor == null) return;
    const floorKey = String(cluster.floor);
    if (!floorGroups.has(floorKey)) floorGroups.set(floorKey, []);
    floorGroups.get(floorKey).push(cluster);
  });

  floorGroups.forEach((group, floorKey) => {
    const floorBottom = Math.max(...group.map((c) => c.bottom));
    const bottomRow = group.filter((c) => c.bottom >= floorBottom - SEAT_HEIGHT);
    const rowTop = Math.min(...bottomRow.map((c) => c.top));

    labels.push({
      key: `floor-${floorKey}`,
      text: formatFloor(group[0].floor),
      left: centerX,
      top: (rowTop + floorBottom) / 2 - LABEL_HEIGHT / 2,
    });
  });

  // 4) 구분선
  const dividers = [];
  const horizontals = new Map();

  for (let i = 0; i < clusters.length; i += 1) {
    for (let j = i + 1; j < clusters.length; j += 1) {
      const a = clusters[i];
      const b = clusters[j];
      if (a.key === b.key) continue;

      const overlapTop = Math.max(a.top, b.top);
      const overlapBottom = Math.min(a.bottom, b.bottom);
      const overlapLeft = Math.max(a.left, b.left);
      const overlapRight = Math.min(a.right, b.right);

      // 좌우로 이웃 → 세로선
      const leftCluster =
        a.right <= b.left ? a : b.right <= a.left ? b : null;
      if (leftCluster && overlapBottom > overlapTop) {
        const rightCluster = leftCluster === a ? b : a;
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
          const y = (gapTop + gapBottom) / 2;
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

  const stage = {
    left: (baseLeft + baseRight) / 2,
    width: baseRight - baseLeft,
    top: allTop - STAGE_GAP - STAGE_HEIGHT,
  };

  // 6) 전체 범위로 맵 크기와 이동량 계산
  const minX = Math.min(allLeft, stage.left - stage.width / 2);
  const maxX = Math.max(allRight, stage.left + stage.width / 2);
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
          {(loading || seats.length === 0) && (
            <div className="to-seat__stage">STAGE</div>
          )}

          {loading ? (
            <p>좌석 정보를 불러오는 중입니다...</p>
          ) : seats.length === 0 ? (
            <p>조회된 좌석이 없습니다.</p>
          ) : (
            <SeatMapViewport
              key={scheduleId}
              contentWidth={seatMap.width}
              contentHeight={seatMap.height}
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

                {seatMap.dividers.map((line) => (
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
                    className="to-seat__section-label"
                    style={{
                      left: `${label.left + seatMap.offsetX}px`,
                      top: `${label.top + seatMap.offsetY}px`,
                    }}
                    aria-hidden="true"
                  >
                    {label.text}
                  </span>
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
                        left: `${Number(seat.posX ?? 0) + seatMap.offsetX}px`,
                        top: `${Number(seat.posY ?? 0) + seatMap.offsetY}px`,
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
            </SeatMapViewport>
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

      {captchaOpen && !sameDayNoticeOpen && !pendingBooking && (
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