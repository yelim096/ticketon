import { useEffect, useMemo, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { getMySeatHolds, releaseSeats } from "../../services/seatService";
import { createBooking, cancelPendingBySeats } from "../../services/bookingService";
import useHoldCountdown, { formatRemaining } from "../../hooks/useHoldCountdown";
import useReleaseOnLeave from "../../hooks/useReleaseOnLeave";
import { formatSeatLabel, formatWheelchairTitle, WHEELCHAIR_TICKET_LABEL, formatGradeLegend } from "../../utils/seatLabel";
import "./BookingConfirm.css";
import ErrorPage from "../../components/common/ErrorPage";

const TICKET_ORDER = ["GENERAL", "STUDENT", "DISABLED_VETERAN"];

const formatPrice = (price) =>
  `${Number(price ?? 0).toLocaleString("ko-KR")}원`;

const getSeatLabel = (seat) =>
  [
    seat.floor != null ? `${seat.floor}층` : "",
    seat.section ? `${seat.section}구역` : "",
    seat.rowLabel ? `${seat.rowLabel}열` : "",
    `${seat.seatNumber}번`,
    
  ]
    .filter(Boolean)
        .join(" ");

const getErrorMessage = (error) =>
  error.response?.data?.message ||
  error.response?.data?.error ||
  "요청 처리 중 오류가 발생했습니다.";

export default function BookingConfirm() {
  const location = useLocation();
  const navigate = useNavigate();

  const [holds, setHolds] = useState([]);
  const [loading, setLoading] = useState(true);
  const [counts, setCounts] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  const proceedingRef = useRef(false);
  const holdIdsRef = useRef([]);

  const [pendingConfirmOpen, setPendingConfirmOpen] = useState(false);

  // 이 페이지를 정상 이동 없이 벗어나면 선점을 해제한다.
  useReleaseOnLeave(() => holdIdsRef.current, proceedingRef);

  // 선점 좌석 조회 (새로고침해도 서버 기준으로 복구)
  useEffect(() => {
    let active = true;

    getMySeatHolds()
      .then((response) => {
        if (!active) return;

        const all = Array.isArray(response.data) ? response.data : [];
        const targetScheduleId =
          location.state?.scheduleId ?? all[0]?.scheduleId;

        const sameSchedule = all.filter(
          (hold) => String(hold.scheduleId) === String(targetScheduleId)
        );

        const wanted = location.state?.scheduleSeatIds;
        const resumeTicketSelection = location.state?.resumeTicketSelection === true;

        // 좌석 선택 페이지를 거치지 않고 들어온 경우(주소 직접 입력, 즐겨찾기 등)
        if ((!Array.isArray(wanted) || wanted.length === 0) && !resumeTicketSelection) {
          navigate(
            targetScheduleId ? `/schedules/${targetScheduleId}/seats` : "/",
            { replace: true }
          );
          return;
        }

        const mine = resumeTicketSelection
          ? sameSchedule
          : sameSchedule.filter((hold) => wanted.includes(hold.scheduleSeatId));

        // 이번 선택에 없는 예전 선점은 조용히 해제한다. 실패해도 화면은 계속 진행.
        const stale = sameSchedule
          .filter((hold) => !mine.includes(hold))
          .map((hold) => hold.scheduleSeatId);
        if (stale.length > 0) {
          for (let i = 0; i < stale.length; i += 4) {
            releaseSeats(stale.slice(i, i + 4)).catch(() => {});
          }
        }

        holdIdsRef.current = mine.map((hold) => hold.scheduleSeatId);
        setHolds(mine);
      })
      .catch((err) => {
        if (active) setError(getErrorMessage(err));
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [location.state]);

  // 이 화면에 들어오면 항상 맨 위부터 보이게 (좌석 선택 화면에서 스크롤을 내린 채 넘어오는 경우)
  useEffect(() => {
    window.scrollTo({ top: 0, left: 0, behavior: "auto" });
  }, []);

  const scheduleId = holds[0]?.scheduleId ?? location.state?.scheduleId;

  // 선점 만료까지 남은 시간 (가장 빨리 끝나는 좌석 기준)
  const minRemaining = useMemo(
    () =>
      holds.length === 0
        ? null
        : Math.min(...holds.map((hold) => hold.remainingSeconds)),
    [holds]
  );
  const { remaining, expired } = useHoldCountdown(minRemaining);

  // 등급·가격이 같은 일반 좌석끼리 묶고, 휠체어석은 따로 둔다.
  const { groups, wheelchairSeats } = useMemo(() => {
    const map = new Map();
    const wheelchair = [];

    holds.forEach((seat) => {
      if (seat.isWheelchair) {
        wheelchair.push(seat);
        return;
      }

      const key = `${seat.seatGrade}|${seat.price}`;
      if (!map.has(key)) {
        map.set(key, {
          key,
          grade: seat.seatGrade,
          seats: [],
          options: seat.ticketOptions ?? [],
        });
      }
      map.get(key).seats.push(seat);
    });

    return { groups: [...map.values()], wheelchairSeats: wheelchair };
  }, [holds]);

  // 휠체어석도 등급·가격이 같은 것끼리 묶어 단가가 틀리게 보이지 않도록 한다.
  const wheelchairGroups = useMemo(() => {
    const map = new Map();

    wheelchairSeats.forEach((seat) => {
      const key = `${seat.seatGrade}|${seat.price}`;
      if (!map.has(key)) {
        map.set(key, {
          key,
          grade: seat.seatGrade,
          seats: [],
          option: seat.ticketOptions?.[0],
        });
      }
      map.get(key).seats.push(seat);
    });

    return [...map.values()];
  }, [wheelchairSeats]);

  const countOf = (groupKey, type) => counts[groupKey]?.[type] ?? 0;
  const assignedOf = (group) =>
    TICKET_ORDER.reduce((sum, type) => sum + countOf(group.key, type), 0);

  const changeCount = (group, type, delta) => {
    const current = countOf(group.key, type);
    const assigned = assignedOf(group);

    if (delta > 0 && assigned >= group.seats.length) return;
    if (delta < 0 && current <= 0) return;

    setCounts((prev) => ({
      ...prev,
      [group.key]: { ...(prev[group.key] ?? {}), [type]: current + delta },
    }));
  };

  const priceOf = (options, type) =>
    Number(options.find((option) => option.type === type)?.price ?? 0);

  // 서버가 내려준 권종별 가격으로 합산 (할인 계산은 서버가 한다)
  const totalPrice = useMemo(() => {
    const groupTotal = groups.reduce(
      (sum, group) =>
        sum +
        TICKET_ORDER.reduce(
          (inner, type) =>
            inner + countOf(group.key, type) * priceOf(group.options, type),
          0
        ),
      0
    );


    const wheelchairTotal = wheelchairSeats.reduce(
      (sum, seat) => sum + Number(seat.ticketOptions?.[0]?.price ?? seat.price),
      0
    );

    return groupTotal + wheelchairTotal;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [groups, wheelchairSeats, counts]);

  const allAssigned =
    holds.length > 0 &&
    groups.every((group) => assignedOf(group) === group.seats.length);

  const canSubmit = allAssigned && !expired && !submitting;

  const handleSubmit = async () => {
    if (!canSubmit) return;

    const items = [];

    groups.forEach((group) => {
      const queue = [...group.seats];
      TICKET_ORDER.forEach((type) => {
        for (let i = 0; i < countOf(group.key, type); i += 1) {
          items.push({
            scheduleSeatId: queue.shift().scheduleSeatId,
            ticketType: type,
          });
        }
      });
    });

    wheelchairSeats.forEach((seat) => {
      items.push({
        scheduleSeatId: seat.scheduleSeatId,
        ticketType: "DISABLED_VETERAN",
      });
    });

    setSubmitting(true);
    setError("");

    try {
      const response = await createBooking(items);
      proceedingRef.current = true;
      navigate(`/payments/${response.data.bookingId}`, {
        state: { scheduleId: response.data.scheduleId ?? scheduleId },
      });
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const goToSeats = () => {
    proceedingRef.current = true;
    navigate(scheduleId ? `/schedules/${scheduleId}/seats` : "/");
  };

  const handleBackToSeats = async () => {
    setError("");
    if (!expired && holdIdsRef.current.length > 0) {
      try {
        await releaseSeats(holdIdsRef.current);
      } catch (err) {
        if (getErrorMessage(err).includes("결제 대기")) {
          setPendingConfirmOpen(true); // window.confirm 대신 모달
          return;
        }
      }
    }
    goToSeats();
  };

  const handleCancelPendingAndBack = async () => {
    setSubmitting(true);
    try {
      await cancelPendingBySeats(holdIdsRef.current); // 예매 취소 + 좌석 선점 해제
    } catch (cancelErr) {
      setPendingConfirmOpen(false);
      setError(getErrorMessage(cancelErr));
      return;
    } finally {
      setSubmitting(false);
    }
    setPendingConfirmOpen(false);
    goToSeats();
  };

    // 우측 요약용 금액 내역 (서버가 준 권종별 가격 기준)
  const summaryLines = [
    ...groups.flatMap((group) =>
      TICKET_ORDER.flatMap((type) => {
        const count = countOf(group.key, type);
        if (!count) return [];
        const option = group.options.find((item) => item.type === type);

        return [
          {
            key: `${group.key}-${type}`,
            label: `${formatGradeLegend(group.grade)} · ${option?.label ?? type} × ${count}`,
            amount: count * priceOf(group.options, type),
          },
        ];
      })
    ),
    ...wheelchairSeats.map((seat) => ({
      key: `wheelchair-${seat.scheduleSeatId}`,
      label: `${formatWheelchairTitle(seat.seatGrade)} · ${WHEELCHAIR_TICKET_LABEL}`,
      amount: Number(seat.ticketOptions?.[0]?.price ?? seat.price),
    })),
  ];

  const steps = ["관람일·회차", "좌석 선택", "예매 확인·결제", "예매 완료"];

  const stepBar = (
    <nav className="to-booking__steps" aria-label="예매 진행 단계">
      {steps.map((step, index) => (
        <span className={index === 2 ? "is-active" : ""} key={step}>
          <b>{index + 1}</b>
          {step}
        </span>
      ))}
    </nav>
  );

  if (loading) {
    return (
      <main className="to-booking-page">
        {stepBar}
        <p role="status">선점한 좌석을 확인하고 있습니다.</p>
      </main>
    );
  }

  if (holds.length === 0) {
    return (
      <ErrorPage
        status="403"
        title="선점한 좌석이 없어요"
        description="선점 시간이 만료되었거나 선택한 좌석이 없습니다."
        actions={[
          {
            label: "좌석 다시 선택",
            onClick: () =>
              navigate(scheduleId ? `/schedules/${scheduleId}/seats` : "/"),
          },
          { label: "홈으로", to: "/" },
        ]}
      />
    );
  }

  return (
    <main className="to-booking-page">
      {stepBar}

      <div className="to-booking__layout">
        <section className="to-booking__main">
          <h1>권종 선택</h1>
          <p className="to-booking__hint">
            선택한 좌석의 권종을 정해 주세요. 등급별로 좌석 수만큼 선택해야 합니다.
          </p>

          {expired && (
            <p className="to-booking__error" role="alert">
              좌석 선점 시간이 만료되었습니다. 좌석을 다시 선택해 주세요.
            </p>
          )}

          {error && (
            <p className="to-booking__error" role="alert">
              {error}
            </p>
          )}

          {groups.map((group) => {
            const assigned = assignedOf(group);

            return (
              <section className="to-booking__panel" key={group.key}>
                <h2>
                  {formatGradeLegend(group.grade)}{" "}
                  <span
                    className={assigned === group.seats.length ? "is-done" : ""}
                  >
                    {assigned}/{group.seats.length}
                  </span>
                </h2>

                <ul className="to-booking__seats">
                  {group.seats.map((seat) => (
                    <li key={seat.scheduleSeatId}>{formatSeatLabel(seat)}</li>
                  ))}
                </ul>

                <ul className="to-booking__options">
                  {TICKET_ORDER.map((type) => {
                    const option = group.options.find(
                      (item) => item.type === type
                    );
                    if (!option) return null;
                    const count = countOf(group.key, type);

                    return (
                      <li key={type}>
                        <span className="to-booking__option-name">
                          {option.label}
                          <small>{formatPrice(option.price)}</small>
                        </span>

                        <span className="to-booking__counter">
                          <button
                            type="button"
                            onClick={() => changeCount(group, type, -1)}
                            disabled={count === 0 || expired}
                            aria-label={`${option.label} 한 장 줄이기`}
                          >
                            −
                          </button>
                          <b>{count}</b>
                          <button
                            type="button"
                            onClick={() => changeCount(group, type, 1)}
                            disabled={assigned >= group.seats.length || expired}
                            aria-label={`${option.label} 한 장 늘리기`}
                          >
                            +
                          </button>
                        </span>
                      </li>
                    );
                  })}
                </ul>
              </section>
            );
          })}

          {wheelchairGroups.map((group) => (
            <section className="to-booking__panel" key={`wheelchair-${group.key}`}>
              <h2>
                {formatWheelchairTitle(group.grade)}{" "}
                <span className="is-done">
                  {group.seats.length}/{group.seats.length}
                </span>
              </h2>

              <ul className="to-booking__seats">
                {group.seats.map((seat) => (
                  <li key={seat.scheduleSeatId}>{formatSeatLabel(seat)}</li>
                ))}
              </ul>

              <ul className="to-booking__options">
                <li>
                  <span className="to-booking__option-name">
                    {WHEELCHAIR_TICKET_LABEL}
                    <small>
                      {formatPrice(group.option?.price ?? group.seats[0].price)}
                    </small>
                  </span>

                  <span className="to-booking__counter">
                    <button type="button" disabled aria-label="자동 확정된 권종">
                      −
                    </button>
                    <b>{group.seats.length}</b>
                    <button type="button" disabled aria-label="자동 확정된 권종">
                      +
                    </button>
                  </span>
                </li>
              </ul>
            </section>
          ))}
        </section>

        <aside className="to-booking__aside">
          <div className="to-booking__summary-lines">
            {summaryLines.length === 0 ? (
              <p className="to-booking__empty">권종을 선택해 주세요.</p>
            ) : (
              summaryLines.map((line) => (
                <p key={line.key}>
                  {line.label}
                  <strong>{formatPrice(line.amount)}</strong>
                </p>
              ))
            )}
          </div>

          <div className="to-booking__final">
            <span>티켓 금액</span>
            <strong>{formatPrice(totalPrice)}</strong>
          </div>

          <div
            className={`to-booking__timer${
              remaining != null && remaining < 60 ? " is-urgent" : ""
            }`}
            role="timer"
          >
            좌석 선점 남은 시간{" "}
            <strong>
              {remaining == null ? "--:--" : formatRemaining(remaining)}
            </strong>
          </div>

          <button
            type="button"
            className="to-booking__button to-booking__button--primary"
            onClick={handleSubmit}
            disabled={!canSubmit}
          >
            {submitting ? "예매 생성 중..." : "결제 단계로 이동"}
          </button>

          <button
            type="button"
            className="to-booking__back"
            onClick={handleBackToSeats}
            disabled={submitting}
          >
            ‹ 좌석 다시 선택
          </button>
        </aside>
      </div>
      {pendingConfirmOpen && (
        <div className="to-booking__modal-backdrop">
          <div className="to-booking__modal" role="dialog" aria-modal="true">
            <h3>결제 대기 중인 예매가 있습니다.</h3>
            <p>예매를 취소하고 좌석을 다시 선택할까요?</p>
            <div className="to-booking__modal-actions">
              <button
                type="button"
                onClick={() => setPendingConfirmOpen(false)}
                disabled={submitting}
              >
                닫기
              </button>
              <button
                type="button"
                className="is-primary"
                onClick={handleCancelPendingAndBack}
                disabled={submitting}
              >
                {submitting ? "취소 중..." : "취소 후 좌석 다시 선택"}
              </button>
            </div>
          </div>
        </div>
      )}
    </main>
  );
}
