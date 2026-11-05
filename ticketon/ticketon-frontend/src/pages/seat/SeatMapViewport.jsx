import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";

const MIN_ZOOM = 1;
const MAX_ZOOM = 4;
const BUTTON_STEP = 1.4;
const DRAG_THRESHOLD = 6;

const clamp = (value, min, max) => Math.min(max, Math.max(min, value));

/**
 * 좌석 지도를 화면 폭에 맞추고 확대·축소·이동을 지원한다.
 * contentWidth / contentHeight: 지도의 원래 크기(px)
 */
export default function SeatMapViewport({ contentWidth, contentHeight, onRefresh, refreshing, children }) {
    const viewportRef = useRef(null);
    const [viewportWidth, setViewportWidth] = useState(0);
    const [view, setView] = useState({ zoom: 1, x: 0, y: 0 });

    const pointers = useRef(new Map());
    const gesture = useRef({ moved: false, lastDist: 0, lastMid: null });
    const suppressClick = useRef(false);

    // 화면 폭에 맞춘 기본 배율 (커지지는 않는다)
    const fit = viewportWidth > 0 ? Math.min(1, viewportWidth / contentWidth) : 1;
    const viewportHeight = contentHeight * fit;

    // 확대 배율과 이동량을 지도가 화면 밖으로 사라지지 않는 범위로 제한한다.
    const limitView = useCallback(
        (next) => {
        const zoom = clamp(next.zoom, MIN_ZOOM, MAX_ZOOM);
        const scale = fit * zoom;
        const limitAxis = (position, content, viewport) =>
            content <= viewport
            ? (viewport - content) / 2
            : clamp(position, viewport - content, 0);

        return {
            zoom,
            x: limitAxis(next.x, contentWidth * scale, viewportWidth),
            y: limitAxis(next.y, contentHeight * scale, viewportHeight),
        };
        },
        [fit, contentWidth, contentHeight, viewportWidth, viewportHeight]
    );

    // (px, py) 지점을 고정한 채 배율을 factor 배로 바꾼다.
    const zoomAt = useCallback(
        (px, py, factor) => {
        setView((current) => {
            const base = limitView(current);
            const zoom = clamp(base.zoom * factor, MIN_ZOOM, MAX_ZOOM);
            const ratio = zoom / base.zoom;
            return limitView({
            zoom,
            x: px - (px - base.x) * ratio,
            y: py - (py - base.y) * ratio,
            });
        });
        },
        [limitView]
    );

    const panBy = useCallback(
        (dx, dy) => {
        setView((current) => {
            const base = limitView(current);
            return limitView({ zoom: base.zoom, x: base.x + dx, y: base.y + dy });
        });
        },
        [limitView]
    );

    const resetView = useCallback(() => setView({ zoom: 1, x: 0, y: 0 }), []);

    // 컨테이너 폭 측정
    useLayoutEffect(() => {
        const element = viewportRef.current;
        if (!element) return undefined;

        const measure = () => setViewportWidth(element.clientWidth);
        measure();

        if (typeof ResizeObserver === "undefined") {
        window.addEventListener("resize", measure);
        return () => window.removeEventListener("resize", measure);
        }
        const observer = new ResizeObserver(measure);
        observer.observe(element);
        return () => observer.disconnect();
    }, []);

    // 데스크톱: 지도 위에서 휠을 굴리면 확대·축소 (페이지는 스크롤되지 않는다)
    useEffect(() => {
    const element = viewportRef.current;
    if (!element) return undefined;

    const handleWheel = (event) => {
        event.preventDefault();   // 최소 배율에서도 페이지 스크롤을 막는다

        // 위로 굴리면 확대, 아래로 굴리면 축소 (굴린 양에 비례)
        const factor = Math.exp(-event.deltaY * 0.0015);
        const rect = element.getBoundingClientRect();
        zoomAt(event.clientX - rect.left, event.clientY - rect.top, factor);
    };

    element.addEventListener("wheel", handleWheel, { passive: false });
    return () => element.removeEventListener("wheel", handleWheel);
    }, [zoomAt]);

    const handlePointerDown = (event) => {
        if (event.pointerType === "mouse" && event.button !== 0) return;

        if (pointers.current.size === 0) suppressClick.current = false;
        pointers.current.set(event.pointerId, {
        x: event.clientX,
        y: event.clientY,
        startX: event.clientX,
        startY: event.clientY,
        });

        const gesture_ = gesture.current;
        gesture_.moved = false;

        if (pointers.current.size === 2) {
        const [a, b] = [...pointers.current.values()];
        const rect = viewportRef.current.getBoundingClientRect();
        gesture_.lastDist = Math.hypot(a.x - b.x, a.y - b.y);
        gesture_.lastMid = {
            x: (a.x + b.x) / 2 - rect.left,
            y: (a.y + b.y) / 2 - rect.top,
        };
        }
    };

    const handlePointerMove = (event) => {
        const pointer = pointers.current.get(event.pointerId);
        if (!pointer) return;

        const dx = event.clientX - pointer.x;
        const dy = event.clientY - pointer.y;
        pointer.x = event.clientX;
        pointer.y = event.clientY;

        const state = gesture.current;

        // 두 손가락: 확대·축소 + 이동
        if (pointers.current.size >= 2) {
        const [a, b] = [...pointers.current.values()];
        const rect = viewportRef.current.getBoundingClientRect();
        const dist = Math.hypot(a.x - b.x, a.y - b.y);
        const mid = {
            x: (a.x + b.x) / 2 - rect.left,
            y: (a.y + b.y) / 2 - rect.top,
        };

        if (state.lastDist > 0 && state.lastMid) {
            zoomAt(mid.x, mid.y, dist / state.lastDist);
            panBy(mid.x - state.lastMid.x, mid.y - state.lastMid.y);
        }
        state.lastDist = dist;
        state.lastMid = mid;
        state.moved = true;
        suppressClick.current = true;
        return;
        }

        // 한 손가락: 일정 거리 이상 움직였을 때만 드래그로 본다.
        if (!state.moved) {
        const traveled = Math.hypot(
            event.clientX - pointer.startX,
            event.clientY - pointer.startY
        );
        if (traveled < DRAG_THRESHOLD) return;
        state.moved = true;
        suppressClick.current = true;
        }

        // 마우스: 지도 밖으로 나가도 드래그가 이어지도록 포인터를 붙잡는다.
        if (event.pointerType === "mouse") {
            viewportRef.current.setPointerCapture(event.pointerId);
        }

        panBy(dx, dy);
    };

    const handlePointerEnd = (event) => {
        pointers.current.delete(event.pointerId);
        if (pointers.current.size < 2) {
        gesture.current.lastDist = 0;
        gesture.current.lastMid = null;
        }
    };

    // 드래그 직후 좌석이 눌리지 않게 막는다.
    const handleClickCapture = (event) => {
        if (suppressClick.current) {
        event.stopPropagation();
        event.preventDefault();
        suppressClick.current = false;
        }
    };

    const shown = limitView(view);
    const scale = fit * shown.zoom;
    // 지도가 줄어든 만큼 글자를 키운다 (최대 2.2배). 배율이 1 이상이면 보정하지 않는다.
    const labelScale = Math.min(2.2, Math.max(1, 1 / scale));

    return (
        <div className="to-seat__zoom-wrap">
        <div className="to-seat__zoom-bar" role="group" aria-label="좌석 지도 확대·축소">
            {onRefresh && (
                <button
                    type="button"
                    onClick={onRefresh}
                    disabled={refreshing}
                    className={`to-seat__refresh${refreshing ? " is-spinning" : ""}`}
                    aria-label="좌석 현황 새로고침"
                    title="좌석 현황 새로고침"
                >
                    <svg
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                    >
                    <path d="M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8" />
                    <path d="M21 3v5h-5" />
                    </svg>
                </button>
            )}
            <button
            type="button"
            onClick={() => zoomAt(viewportWidth / 2, viewportHeight / 2, 1 / BUTTON_STEP)}
            disabled={shown.zoom <= MIN_ZOOM}
            aria-label="축소"
            >
                <svg
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    aria-hidden="true"
                >
                    <path d="M5 12h14" />
                </svg>
            </button>
            <button
            type="button"
            onClick={() => zoomAt(viewportWidth / 2, viewportHeight / 2, BUTTON_STEP)}
            disabled={shown.zoom >= MAX_ZOOM}
            aria-label="확대"
            >
                <svg
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    aria-hidden="true"
                >
                    <path d="M5 12h14" />
                    <path d="M12 5v14" />
                </svg>
            </button>
            <button
                type="button"
                onClick={resetView}
                disabled={shown.zoom === MIN_ZOOM}
                aria-label="전체 보기"
                title="전체 보기"
            >
                <svg
                viewBox="0 0 24 24"
                width="18"
                height="18"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
                >
                <path d="M15 3h6v6" />
                <path d="M21 3l-7 7" />
                <path d="M9 21H3v-6" />
                <path d="M3 21l7-7" />
                </svg>
            </button>
        </div>

        <div
            ref={viewportRef}
            className={`to-seat__viewport${shown.zoom > 1 ? " is-zoomed" : ""}`}
            style={{ height: `${viewportHeight}px` }}
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={handlePointerEnd}
            onPointerCancel={handlePointerEnd}
            onPointerLeave={handlePointerEnd}
            onClickCapture={handleClickCapture}
        >
        <div
            className="to-seat__zoom-content"
            style={{
                width: `${contentWidth}px`,
                height: `${contentHeight}px`,
                transform: `translate(${Math.round(shown.x)}px, ${Math.round(shown.y)}px) scale(${scale})`,
                "--label-scale": labelScale,
            }}
        >
            {children}
            </div>
        </div>
        </div>
    );
}