import { useEffect, useRef } from "react";
import { releaseSeats } from "../services/seatService";

// getIds: 해제할 scheduleSeatId 배열을 돌려주는 함수
// skipRef: ref.current 가 true 면(정상 이동) 해제하지 않는다.
export default function useReleaseOnLeave(getIds, skipRef) {
  const mountedRef = useRef(false);
  const getIdsRef = useRef(getIds);
  getIdsRef.current = getIds;

  useEffect(() => {
    mountedRef.current = true;

    return () => {
      mountedRef.current = false;

      setTimeout(() => {
        if (mountedRef.current || skipRef.current) return;

        const ids = getIdsRef.current();
        if (ids.length === 0) return;

        // 결제 대기 예매가 있으면 409가 오는데 정상이므로 무시한다.
        releaseSeats(ids).catch(() => {});
      }, 0);
    };
  }, [skipRef]);
}