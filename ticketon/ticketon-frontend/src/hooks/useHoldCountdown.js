import { useEffect, useState } from "react";

export const formatRemaining = (seconds) => {
  const safe = Math.max(0, Number(seconds ?? 0));
  const m = String(Math.floor(safe / 60)).padStart(2, "0");
  const s = String(safe % 60).padStart(2, "0");
  return `${m}:${s}`;
};

// 서버가 준 남은 초를 기준으로 마감 시각을 고정해 두고 매초 남은 시간을 계산한다.
export default function useHoldCountdown(initialSeconds) {
  const [remaining, setRemaining] = useState(null);

  useEffect(() => {
    if (initialSeconds == null) {
      setRemaining(null);
      return undefined;
    }

    const deadline = Date.now() + Number(initialSeconds) * 1000;
    const tick = () =>
      setRemaining(Math.max(0, Math.ceil((deadline - Date.now()) / 1000)));

    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [initialSeconds]);

  return { remaining, expired: remaining === 0 };
}