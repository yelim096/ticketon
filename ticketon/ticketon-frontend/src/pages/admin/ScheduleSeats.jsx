import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { errorText, formatDateTime } from '../../api/api';
import { getScheduleSeats, blockScheduleSeats, unblockScheduleSeats } from '../../services/adminService';
import './Admin.css';

/*
 * 회차 좌석 현황 · 좌석 판매 중지 (관리자 › 공연 관리 › 회차 관리 › 좌석)
 * - 좌석 배치도(좌표가 있는 공연장) 또는 열 단위 목록(좌표 없는 공연장)으로 상태를 색으로 보여 준다
 * - 판매 가능·판매 중지 좌석을 클릭하거나 드래그로 묶어서 선택 → [판매 중지] / [판매 재개]
 * - 선점 중·예매 완료 좌석은 회원 결제와 엮여 있어 선택할 수 없다 (클릭하면 정보만 보임)
 * - 예매 상세 [배치도에서 보기]로 들어오면(?seats=&booking=) 그 예매의 좌석을 빨간 테두리로 강조
 */

const STATUS = {
  AVAILABLE: { label: '판매 가능', className: 'is-available' },
  HELD: { label: '선점 중', className: 'is-held' },
  BOOKED: { label: '예매 완료', className: 'is-booked' },
  BLOCKED: { label: '판매 중지', className: 'is-blocked' },
};
const STATUS_ORDER = ['AVAILABLE', 'HELD', 'BOOKED', 'BLOCKED'];

const SEAT_W = 12;            // 회원 좌석 화면(SeatSelect)과 같은 좌석 크기 → 같은 좌표로 겹치지 않게 그려짐
const SEAT_H = 14;
const MAP_PAD = 16;           // 배치도 가장자리 여백
const ZOOMS = [1, 1.5, 2, 3];
const CHUNK = 1000;           // 서버 한 번 요청 최대 좌석 수 (AdminSeatBlockRequest @Size(max = 1000))
const DRAG_MIN = 4;           // 이만큼 움직여야 드래그 선택으로 본다 (그보다 적으면 클릭)

const seatLabel = (s) =>
  [s.floor != null ? `${s.floor}층` : '', s.section, s.rowLabel ? `${s.rowLabel}열` : '', `${s.seatNumber}번`]
    .filter(Boolean)
    .join(' ');

const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;

// 관리자가 바꿀 수 있는 좌석인지 (판매 가능 ↔ 판매 중지)
const isSelectable = (s) => s.status === 'AVAILABLE' || s.status === 'BLOCKED';

export default function ScheduleSeats() {
  const { scheduleId } = useParams();
  const navigate = useNavigate();

  // 예매 상세 [배치도에서 보기] → ?seats=12,13&booking=TO-... : 그 예매의 좌석을 강조
  const [searchParams, setSearchParams] = useSearchParams();
  const highlightBooking = searchParams.get('booking') ?? '';
  // 예매 상세에서 들어왔으면 그 예매 ID (‹ 예매 상세로 버튼이 그 상세를 다시 열 수 있게)
  const fromBookingId = /^\d+$/.test(searchParams.get('bookingId') ?? '') ? searchParams.get('bookingId') : '';

  // 돌아갈 주소 (들어온 화면이 state 로 넘겨 줌, 없으면 처음 목록)
  // - performanceListUrl: [공연 관리] → 보던 공연 목록 (검색어·페이지)
  // - bookingListUrl    : [‹ 예매 상세로] → 보던 예매 목록 + 그 예매 상세 (예매 관리의 [배치도에서 보기])
  const { state: navState } = useLocation();
  const performanceListUrl = typeof navState?.performanceListUrl === 'string'
    && navState.performanceListUrl.startsWith('/admin/performances')
    ? navState.performanceListUrl
    : '/admin/performances';
  const bookingListUrl = typeof navState?.bookingListUrl === 'string'
    && navState.bookingListUrl.startsWith('/admin/bookings')
    ? navState.bookingListUrl
    : '';
  const highlight = useMemo(
    () => new Set((searchParams.get('seats') ?? '').split(',').filter((v) => /^\d+$/.test(v)).map(Number)),
    [searchParams]
  );

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const [selected, setSelected] = useState(() => new Set());   // scheduleSeatId
  const [focusSeat, setFocusSeat] = useState(null);             // 마지막으로 클릭한 좌석 (정보 표시)
  const [gradeFilter, setGradeFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [zoom, setZoom] = useState(2);

  // ----- 불러오기 -----
  const load = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      setData(await getScheduleSeats(scheduleId));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  }, [scheduleId]);

  useEffect(() => {
    setSelected(new Set());
    setFocusSeat(null);
    load();
  }, [load]);

  const seats = useMemo(() => data?.seats ?? [], [data]);
  const editable = Boolean(data?.editable);

  // 강조할 좌석 (이 회차에 실제로 있는 좌석만)
  const highlightSeats = useMemo(() => seats.filter((s) => highlight.has(s.scheduleSeatId)), [seats, highlight]);

  // 처음 불러왔을 때 한 번만: 강조 좌석 첫 번째를 화면 가운데로 + 오른쪽 좌석 정보에 표시
  // (판매 중지 후 새로고침 등으로 다시 불러와도 또 스크롤되지 않게, 이미 보여 준 강조 값은 기억해 둔다)
  const shownHighlightRef = useRef('');
  useEffect(() => {
    const key = [...highlight].join(',');
    if (highlightSeats.length === 0 || shownHighlightRef.current === key) return;
    shownHighlightRef.current = key;
    setFocusSeat(highlightSeats[0]);
    requestAnimationFrame(() => {
      document
        .querySelector(`[data-seat-id="${highlightSeats[0].scheduleSeatId}"]`)
        ?.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' });
    });
  }, [highlight, highlightSeats]);

  // 강조 해제: 주소의 좌석 정보만 지우고, 돌아갈 주소(state)는 그대로 둔다
  const clearHighlight = () => setSearchParams({}, { replace: true, state: navState });

  // ----- 집계 (상태별 · 등급별) -----
  const summary = useMemo(() => {
    const byStatus = { AVAILABLE: 0, HELD: 0, BOOKED: 0, BLOCKED: 0 };
    const byGrade = new Map();   // 등급 → { price, total, AVAILABLE, ... }
    seats.forEach((s) => {
      byStatus[s.status] = (byStatus[s.status] ?? 0) + 1;
      const g = byGrade.get(s.seatGrade) ?? { price: s.price, total: 0, AVAILABLE: 0, HELD: 0, BOOKED: 0, BLOCKED: 0 };
      g.total += 1;
      g[s.status] = (g[s.status] ?? 0) + 1;
      byGrade.set(s.seatGrade, g);
    });
    return { byStatus, byGrade: [...byGrade.entries()] };
  }, [seats]);

  // 필터에 맞는 좌석 (맞지 않는 좌석은 흐리게)
  const matches = useCallback(
    (s) => (!gradeFilter || s.seatGrade === gradeFilter) && (!statusFilter || s.status === statusFilter),
    [gradeFilter, statusFilter]
  );

  // ----- 배치도 좌표 -----
  const layout = useMemo(() => {
    const placed = seats.filter((s) => s.posX != null && s.posY != null);
    if (placed.length === 0 || placed.length < seats.length / 2) return null;   // 좌표가 거의 없으면 목록으로
    let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
    placed.forEach((s) => {
      const x = Number(s.posX);
      const y = Number(s.posY);
      minX = Math.min(minX, x);
      minY = Math.min(minY, y);
      maxX = Math.max(maxX, x);
      maxY = Math.max(maxY, y);
    });
    const pos = new Map();
    placed.forEach((s) => {
      pos.set(s.scheduleSeatId, { x: Number(s.posX) - minX + MAP_PAD, y: Number(s.posY) - minY + MAP_PAD });
    });
    return {
      pos,
      width: maxX - minX + SEAT_W + MAP_PAD * 2,
      height: maxY - minY + SEAT_H + MAP_PAD * 2,
    };
  }, [seats]);

  // 좌표 없는 공연장: 층·구역·열 단위로 묶어서 보여 줌
  const rows = useMemo(() => {
    if (layout) return [];
    const map = new Map();
    seats.forEach((s) => {
      const key = [s.floor != null ? `${s.floor}층` : '', s.section, s.rowLabel ? `${s.rowLabel}열` : '']
        .filter(Boolean)
        .join(' ') || '좌석';
      if (!map.has(key)) map.set(key, []);
      map.get(key).push(s);
    });
    return [...map.entries()];
  }, [seats, layout]);

  // ----- 선택 -----
  const selectedSeats = useMemo(() => seats.filter((s) => selected.has(s.scheduleSeatId)), [seats, selected]);
  const toBlock = selectedSeats.filter((s) => s.status === 'AVAILABLE');
  const toUnblock = selectedSeats.filter((s) => s.status === 'BLOCKED');

  const toggleSeat = (seat) => {
    setFocusSeat(seat);
    if (!editable || !isSelectable(seat)) return;
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(seat.scheduleSeatId)) next.delete(seat.scheduleSeatId);
      else next.add(seat.scheduleSeatId);
      return next;
    });
  };

  const addToSelection = (list) => {
    if (!editable) return;
    setSelected((prev) => {
      const next = new Set(prev);
      list.filter(isSelectable).forEach((s) => next.add(s.scheduleSeatId));
      return next;
    });
  };

  const selectFiltered = () => addToSelection(seats.filter(matches));
  const clearSelection = () => setSelected(new Set());

  // ----- 드래그로 여러 좌석 선택 (배치도) -----
  const mapRef = useRef(null);
  const dragRef = useRef(null);         // { startX, startY, moved }
  const suppressClickRef = useRef(false);
  const [dragBox, setDragBox] = useState(null);   // { x, y, w, h } (배치도 원래 좌표)

  const toMapPoint = (e) => {
    const rect = mapRef.current.getBoundingClientRect();
    return { x: (e.clientX - rect.left) / zoom, y: (e.clientY - rect.top) / zoom };
  };

  const handlePointerDown = (e) => {
    if (!editable || e.button !== 0 || !layout) return;
    const p = toMapPoint(e);
    dragRef.current = { startX: p.x, startY: p.y, moved: false };

    const onMove = (ev) => {
      const d = dragRef.current;
      if (!d || !mapRef.current) return;
      const q = toMapPoint(ev);
      if (!d.moved && Math.hypot((q.x - d.startX) * zoom, (q.y - d.startY) * zoom) < DRAG_MIN) return;
      d.moved = true;
      setDragBox({
        x: Math.min(d.startX, q.x),
        y: Math.min(d.startY, q.y),
        w: Math.abs(q.x - d.startX),
        h: Math.abs(q.y - d.startY),
      });
    };
    const onUp = (ev) => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      const d = dragRef.current;
      dragRef.current = null;
      if (!d?.moved || !mapRef.current) return;

      const q = toMapPoint(ev);
      const box = {
        x1: Math.min(d.startX, q.x),
        y1: Math.min(d.startY, q.y),
        x2: Math.max(d.startX, q.x),
        y2: Math.max(d.startY, q.y),
      };
      // 상자와 조금이라도 겹치는 좌석 (필터로 흐려진 좌석은 제외)
      const inside = seats.filter((s) => {
        const pt = layout.pos.get(s.scheduleSeatId);
        if (!pt || !matches(s)) return false;
        return pt.x < box.x2 && pt.x + SEAT_W > box.x1 && pt.y < box.y2 && pt.y + SEAT_H > box.y1;
      });
      addToSelection(inside);
      setDragBox(null);
      suppressClickRef.current = true;   // 드래그가 좌석 위에서 끝나도 그 좌석 클릭(토글)은 무시
      setTimeout(() => {
        suppressClickRef.current = false;
      }, 0);
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
  };

  const handleSeatClick = (seat) => {
    if (suppressClickRef.current) return;
    toggleSeat(seat);
  };

  // ----- 판매 중지 · 재개 -----
  const runChange = async (list, action) => {
    if (busy || list.length === 0) return;
    const blocking = action === 'block';
    const message = blocking
      ? `선택한 판매 가능 좌석 ${list.length}석을 판매 중지할까요?\n회원 화면에서 바로 선택할 수 없게 됩니다.`
      : `선택한 판매 중지 좌석 ${list.length}석을 다시 판매할까요?`;
    if (!window.confirm(message)) return;

    const call = blocking ? blockScheduleSeats : unblockScheduleSeats;
    const ids = list.map((s) => s.scheduleSeatId);
    let changed = 0;
    let skipped = 0;
    try {
      setBusy(true);
      for (let i = 0; i < ids.length; i += CHUNK) {
        const result = await call(scheduleId, ids.slice(i, i + CHUNK));
        changed += result.changed;
        skipped += result.skipped;
      }
      alert(
        `${blocking ? '판매 중지' : '판매 재개'} ${changed}석 완료` +
          (skipped > 0 ? `\n${skipped}석은 그 사이 상태가 바뀌어 건너뛰었습니다 (회원 선점·예매 등).` : '')
      );
    } catch (e) {
      alert(
        (changed > 0 ? `${changed}석 처리 후 ` : '') + '실패했습니다. ' + errorText(e)
      );
    } finally {
      setBusy(false);
      clearSelection();
      setFocusSeat(null);
      load();
    }
  };

  // ----- 화면 -----
  const performanceId = data?.performanceId;
  const grades = summary.byGrade.map(([g]) => g);

  const seatClass = (s) =>
    [
      'admin-seatmap-seat',
      STATUS[s.status]?.className ?? '',
      selected.has(s.scheduleSeatId) ? 'is-selected' : '',
      highlight.has(s.scheduleSeatId) ? 'is-highlight' : '',
      s.wheelchair ? 'is-wheelchair' : '',
      matches(s) ? '' : 'is-dimmed',
      editable && isSelectable(s) ? '' : 'is-locked',
    ]
      .filter(Boolean)
      .join(' ');

  const seatTitle = (s) =>
    [
      seatLabel(s),
      `${s.seatGrade} · ${won(s.price)}`,
      STATUS[s.status]?.label ?? s.status,
      s.bookingId ? `예매 #${s.bookingId}` : '',
      s.wheelchair ? '휠체어석' : '',
    ]
      .filter(Boolean)
      .join('\n');

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">
        <Link to={performanceListUrl}>관리자 › 공연 관리</Link>
        {performanceId && (
          <>
            {' › '}
            <Link to={`/admin/performances/${performanceId}/schedules`} state={{ performanceListUrl }}>회차 관리</Link>
          </>
        )}
        {' › 좌석 현황'}
      </p>
      <div className="admin-page-header">
        <div>
          <h1>좌석 현황</h1>
          {data && (
            <p className="admin-form-help">
              {data.performanceTitle} · {formatDateTime(data.startAt)} · {data.venueName ?? '-'}
              {data.placeName ? ` ${data.placeName}` : ''} (회차 ID {data.scheduleId})
            </p>
          )}
        </div>
        <button type="button" className="admin-btn admin-btn-outline admin-btn-lg" onClick={load} disabled={loading || busy}>
          새로고침
        </button>
      </div>

      {error && <p className="admin-message admin-error">{error}</p>}
      {loading && !data && <p className="admin-message">불러오는 중...</p>}

      {data && (
        <>
          {!editable && (
            <p className="admin-message admin-error">취소된 회차입니다. 좌석은 볼 수만 있고 판매 상태를 바꿀 수 없습니다.</p>
          )}

          {/* 예매 상세에서 들어온 경우: 어떤 예매의 좌석을 강조 중인지 */}
          {highlight.size > 0 && (
            <div className="admin-member-filter admin-seat-highlight-bar">
              <span>
                <i className="admin-seat-dot is-available is-highlight" />{' '}
                <strong>{highlightBooking ? `예매 ${highlightBooking}` : '선택한 예매'}</strong> 좌석{' '}
                {highlightSeats.length.toLocaleString()}석을 표시하고 있습니다
                {highlightSeats.length > 0 && ` (${highlightSeats.map(seatLabel).join(', ')})`}
                {highlightSeats.length === 0 && ' — 이 회차에서 좌석을 찾지 못했습니다.'}
              </span>
              <button
                type="button"
                className="admin-btn admin-btn-text"
                onClick={() => {
                  if (bookingListUrl) navigate(bookingListUrl);                                  // 보던 예매 목록 + 상세
                  else if (fromBookingId) navigate(`/admin/bookings?bookingId=${fromBookingId}`); // 상세만
                  else navigate(-1);
                }}
              >
                ‹ 예매 상세로
              </button>
              <button type="button" className="admin-btn admin-btn-outline" onClick={clearHighlight}>
                표시 해제
              </button>
            </div>
          )}

          {/* 상태별 합계 (누르면 그 상태만 강조) */}
          <div className="admin-seat-summary">
            <button
              type="button"
              className={`admin-seat-summary-item ${statusFilter === '' ? 'is-active' : ''}`}
              onClick={() => setStatusFilter('')}
            >
              <span>전체</span>
              <strong>{seats.length.toLocaleString()}</strong>
            </button>
            {STATUS_ORDER.map((st) => (
              <button
                type="button"
                key={st}
                className={`admin-seat-summary-item ${statusFilter === st ? 'is-active' : ''}`}
                onClick={() => setStatusFilter((prev) => (prev === st ? '' : st))}
              >
                <span>
                  <i className={`admin-seat-dot ${STATUS[st].className}`} /> {STATUS[st].label}
                </span>
                <strong>{(summary.byStatus[st] ?? 0).toLocaleString()}</strong>
              </button>
            ))}
          </div>

          {seats.length === 0 ? (
            <div className="admin-card">
              <p className="admin-empty">
                이 회차에는 좌석이 없습니다. (좌석 배치도가 없는 공연장이거나, 좌석 없이 등록된 회차)
              </p>
            </div>
          ) : (
            <div className="admin-seat-layout">
              {/* 왼쪽: 배치도 */}
              <div className="admin-card admin-seat-map-card">
                <div className="admin-card-header admin-seat-toolbar">
                  <label className="admin-field">
                    등급
                    <select value={gradeFilter} onChange={(e) => setGradeFilter(e.target.value)}>
                      <option value="">전체</option>
                      {grades.map((g) => (
                        <option key={g} value={g}>
                          {g}
                        </option>
                      ))}
                    </select>
                  </label>
                  {layout && (
                    <div className="admin-seat-zoom" role="group" aria-label="확대">
                      {ZOOMS.map((z) => (
                        <button
                          type="button"
                          key={z}
                          className={`admin-btn ${zoom === z ? 'admin-btn-primary' : ''}`}
                          onClick={() => setZoom(z)}
                        >
                          {z}x
                        </button>
                      ))}
                    </div>
                  )}
                  {editable && (
                    <button type="button" className="admin-btn" onClick={selectFiltered} disabled={busy}>
                      {gradeFilter || statusFilter ? '보이는 좌석 모두 선택' : '판매 가능·중지 좌석 모두 선택'}
                    </button>
                  )}
                </div>

                {editable && (
                  <p className="admin-form-help admin-seat-hint">
                    좌석을 누르거나{layout ? ' 빈 곳에서 드래그해' : ''} 여러 좌석을 고른 뒤 아래에서 판매 중지·재개를 누르세요.
                    선점 중·예매 완료 좌석은 바꿀 수 없습니다.
                  </p>
                )}

                {layout ? (
                  <div className="admin-seatmap-scroll">
                    <div
                      className="admin-seatmap-sizer"
                      style={{ width: layout.width * zoom, height: layout.height * zoom }}
                    >
                      <div
                        ref={mapRef}
                        className="admin-seatmap"
                        style={{ width: layout.width, height: layout.height, transform: `scale(${zoom})` }}
                        onPointerDown={handlePointerDown}
                      >
                        {seats.map((s) => {
                          const pt = layout.pos.get(s.scheduleSeatId);
                          if (!pt) return null;
                          return (
                            <button
                              type="button"
                              key={s.scheduleSeatId}
                              className={seatClass(s)}
                              style={{ left: pt.x, top: pt.y }}
                              data-seat-id={s.scheduleSeatId}
                              title={seatTitle(s)}
                              aria-label={seatTitle(s).replaceAll('\n', ' ')}
                              aria-pressed={selected.has(s.scheduleSeatId)}
                              onClick={() => handleSeatClick(s)}
                            />
                          );
                        })}
                        {dragBox && (
                          <div
                            className="admin-seatmap-dragbox"
                            style={{ left: dragBox.x, top: dragBox.y, width: dragBox.w, height: dragBox.h }}
                          />
                        )}
                      </div>
                    </div>
                  </div>
                ) : (
                  <div className="admin-seatrows">
                    {rows.map(([rowName, list]) => (
                      <div className="admin-seatrow" key={rowName}>
                        <span className="admin-seatrow-name">{rowName}</span>
                        <div className="admin-seatrow-seats">
                          {list.map((s) => (
                            <button
                              type="button"
                              key={s.scheduleSeatId}
                              className={`${seatClass(s)} is-inline`}
                              data-seat-id={s.scheduleSeatId}
                              title={seatTitle(s)}
                              aria-pressed={selected.has(s.scheduleSeatId)}
                              onClick={() => handleSeatClick(s)}
                            >
                              {s.seatNumber}
                            </button>
                          ))}
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                <div className="admin-seat-legend">
                  {STATUS_ORDER.map((st) => (
                    <span key={st}>
                      <i className={`admin-seat-dot ${STATUS[st].className}`} /> {STATUS[st].label}
                    </span>
                  ))}
                  <span>
                    <i className="admin-seat-dot is-available is-selected" /> 선택
                  </span>
                  <span>
                    <i className="admin-seat-dot is-available is-wheelchair" /> 휠체어석
                  </span>
                  {highlight.size > 0 && (
                    <span>
                      <i className="admin-seat-dot is-available is-highlight" /> 이 예매 좌석
                    </span>
                  )}
                </div>
              </div>

              {/* 오른쪽: 선택·등급별 현황 */}
              <aside className="admin-seat-side">
                {editable && (
                  <div className="admin-card admin-card-body admin-seat-action">
                    <h2 className="admin-card-title">선택 {selected.size.toLocaleString()}석</h2>
                    <p className="admin-form-help">
                      판매 가능 {toBlock.length.toLocaleString()}석 · 판매 중지 {toUnblock.length.toLocaleString()}석
                    </p>
                    <div className="admin-seat-action-buttons">
                      <button
                        type="button"
                        className="admin-btn admin-btn-primary"
                        onClick={() => runChange(toBlock, 'block')}
                        disabled={busy || toBlock.length === 0}
                      >
                        {busy ? '처리 중...' : `판매 중지 (${toBlock.length})`}
                      </button>
                      <button
                        type="button"
                        className="admin-btn admin-btn-outline"
                        onClick={() => runChange(toUnblock, 'unblock')}
                        disabled={busy || toUnblock.length === 0}
                      >
                        {`판매 재개 (${toUnblock.length})`}
                      </button>
                      <button type="button" className="admin-btn admin-btn-text" onClick={clearSelection} disabled={busy || selected.size === 0}>
                        선택 해제
                      </button>
                    </div>
                  </div>
                )}

                {focusSeat && (
                  <div className="admin-card admin-card-body">
                    <h2 className="admin-card-title">{seatLabel(focusSeat)}</h2>
                    <dl className="admin-dl">
                      <dt>등급</dt>
                      <dd>
                        {focusSeat.seatGrade} · {won(focusSeat.price)}
                        {focusSeat.wheelchair && ' · 휠체어석'}
                      </dd>
                      <dt>상태</dt>
                      <dd>{STATUS[focusSeat.status]?.label ?? focusSeat.status}</dd>
                      {focusSeat.status === 'HELD' && (
                        <>
                          <dt>선점 만료</dt>
                          <dd>{formatDateTime(focusSeat.holdExpiresAt)}</dd>
                        </>
                      )}
                      {focusSeat.bookingId && (
                        <>
                          <dt>예매</dt>
                          <dd>
                             {/* 누르면 예매 관리로 이동하면서 이 예매 상세를 바로 연다 */}
                            <Link to={`/admin/bookings?bookingId=${focusSeat.bookingId}`}>
                              예매 #{focusSeat.bookingId} ›
                            </Link>
                          </dd>
                        </>
                      )}
                    </dl>
                  </div>
                )}

                <div className="admin-card">
                  <div className="admin-card-header">
                    <h2 className="admin-card-title">등급별 현황</h2>
                  </div>
                  <div className="admin-table-wrap">
                    <table className="admin-table admin-seat-grade-table">
                      <thead>
                        <tr>
                          <th>등급</th>
                          <th className="text-right">전체</th>
                          <th className="text-right">판매 가능</th>
                          <th className="text-right">예매</th>
                          <th className="text-right">중지</th>
                        </tr>
                      </thead>
                      <tbody>
                        {summary.byGrade.map(([grade, g]) => (
                          <tr
                            key={grade}
                            className={`is-clickable ${gradeFilter === grade ? 'is-selected' : ''}`}
                            onClick={() => setGradeFilter((prev) => (prev === grade ? '' : grade))}
                          >
                            <td className="nowrap">
                              {grade}
                              <span className="admin-seat-grade-price">{won(g.price)}</span>
                            </td>
                            <td className="text-right">{g.total.toLocaleString()}</td>
                            <td className="text-right">{g.AVAILABLE.toLocaleString()}</td>
                            <td className="text-right">{(g.BOOKED + g.HELD).toLocaleString()}</td>
                            <td className="text-right">{g.BLOCKED.toLocaleString()}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <p className="admin-form-help admin-seat-hint">예매 = 예매 완료 + 결제 중(선점). 줄을 누르면 그 등급만 강조합니다.</p>
                </div>
              </aside>
            </div>
          )}
        </>
      )}
    </section>
  );
}