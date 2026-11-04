import { useCallback, useEffect, useRef, useState } from 'react';
import { errorText, formatDateTime } from '../../api/api';
import { checkAdminTicket, checkInAdminTicket, getTodayEntries } from '../../services/adminService';
import { gradeLabel } from './gradeLabel';
import './Admin.css';

const HISTORY_MAX = 10;       // 최근 처리 내역은 화면에서만 10건까지 (새로고침하면 사라짐)
const CAMERA_INTERVAL = 300;  // 카메라 화면에서 QR 을 찾는 간격 (ms)

// 입장 불가 이유 → 안내 문구 (백엔드 TicketCheckBlock 이름과 같게)
const blockMessage = (ticket) => {
  switch (ticket.blockReason) {
    case 'ALREADY_USED':
      return `이미 입장한 티켓입니다. (입장 ${formatDateTime(ticket.usedAt)})`;
    case 'TICKET_CANCELLED':
      return '취소된 티켓입니다.';
    case 'BOOKING_NOT_CONFIRMED':
      return '예매가 확정되지 않은 티켓입니다.';
    case 'SCHEDULE_CANCELLED':
      return '취소된 회차의 티켓입니다.';
    case 'NOT_TODAY':
      return `오늘 회차가 아닙니다. (공연일 ${formatDateTime(ticket.startAt).slice(0, 10)})`;
    default:
      return '입장할 수 없는 티켓입니다.';
  }
};

// 브라우저 기본 QR 인식 기능 (안드로이드 크롬 등). 없으면 카메라 버튼을 숨기고 입력칸만 쓴다
const canUseCamera = typeof window !== 'undefined'
  && 'BarcodeDetector' in window
  && !!navigator.mediaDevices?.getUserMedia;

export default function TicketCheck() {
  const [code, setCode] = useState('');
  const [ticket, setTicket] = useState(null);     // 조회·입장 처리 결과
  const [entered, setEntered] = useState(false);  // 방금 입장 처리했는지 (초록 안내)
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [autoCheckIn, setAutoCheckIn] = useState(false);  // 조회해서 입장 가능하면 바로 입장 처리
  const [history, setHistory] = useState([]);
  const [today, setToday] = useState([]);
  const [todayError, setTodayError] = useState('');
  const [cameraOn, setCameraOn] = useState(false);

  const inputRef = useRef(null);
  const busyRef = useRef(false);   // 스캐너가 Enter 를 연달아 보내도 요청은 한 번만
  const videoRef = useRef(null);
  const streamRef = useRef(null);

  const focusInput = () => setTimeout(() => inputRef.current?.focus(), 0);

  const addHistory = (item) =>
    setHistory((prev) => [{ ...item, at: new Date() }, ...prev].slice(0, HISTORY_MAX));

  // ===== 오늘 입장 현황 =====
  const loadToday = useCallback(async () => {
    try {
      setTodayError('');
      setToday(await getTodayEntries());
    } catch (e) {
      setTodayError(errorText(e));
    }
  }, []);

  useEffect(() => {
    loadToday();
  }, [loadToday]);

  // ===== 입장 처리 =====
  const checkIn = async (target) => {
    try {
      const updated = await checkInAdminTicket(target.ticketId);
      setTicket(updated);
      setEntered(true);
      addHistory({ ok: true, title: updated.performanceTitle, seat: updated.seatLabel, message: '입장 완료' });
      loadToday();
    } catch (e) {
      // 조회와 입장 사이에 다른 입구에서 먼저 처리됐을 수 있음 → 최신 상태로 다시 보여 준다
      setError(errorText(e));
      addHistory({ ok: false, title: target.performanceTitle, seat: target.seatLabel, message: errorText(e) });
      checkAdminTicket(target.ticketNumber).then(setTicket).catch(() => {});
    }
  };

  // ===== 조회 (스캐너·직접 입력·카메라 공통) =====
  const lookup = async (rawCode) => {
    const value = rawCode.trim();
    if (!value || busyRef.current) return;
    busyRef.current = true;
    setBusy(true);
    setError('');
    setEntered(false);
    try {
      const found = await checkAdminTicket(value);
      setTicket(found);
      if (!found.checkable) {
        addHistory({ ok: false, title: found.performanceTitle, seat: found.seatLabel, message: blockMessage(found) });
      } else if (autoCheckIn) {
        await checkIn(found);
      }
    } catch (e) {
      setTicket(null);
      setError(errorText(e));
      addHistory({ ok: false, title: value, seat: '', message: errorText(e) });
    } finally {
      busyRef.current = false;
      setBusy(false);
      setCode('');      // 다음 티켓을 바로 찍을 수 있게 비우고 포커스
      focusInput();
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    lookup(code);
  };

  const handleCheckIn = async () => {
    if (!ticket || busyRef.current) return;
    busyRef.current = true;
    setBusy(true);
    setError('');
    await checkIn(ticket);
    busyRef.current = false;
    setBusy(false);
    focusInput();
  };

  // ===== 카메라 스캔 =====
  const stopCamera = useCallback(() => {
    streamRef.current?.getTracks().forEach((track) => track.stop());
    streamRef.current = null;
    setCameraOn(false);
  }, []);

  const startCamera = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      streamRef.current = stream;
      setCameraOn(true);
    } catch {
      setError('카메라를 사용할 수 없습니다. 브라우저 카메라 권한을 확인하거나 QR 값을 직접 입력해 주세요.');
    }
  };

  // 카메라가 켜지면 video 에 연결하고, 일정 간격으로 QR 을 찾는다
  useEffect(() => {
    if (!cameraOn || !videoRef.current || !streamRef.current) return undefined;
    const video = videoRef.current;
    video.srcObject = streamRef.current;
    video.play().catch(() => {});

    const detector = new window.BarcodeDetector({ formats: ['qr_code'] });
    let lastValue = '';
    const timer = setInterval(async () => {
      if (busyRef.current || video.readyState < 2) return;
      try {
        const [found] = await detector.detect(video);
        // 같은 QR 이 화면에 계속 보이면 한 번만 조회 (다른 QR 이 보이면 다시 조회)
        if (found?.rawValue && found.rawValue !== lastValue) {
          lastValue = found.rawValue;
          lookup(found.rawValue);
        }
      } catch {
        // 인식 실패는 무시하고 다음 간격에 다시 시도
      }
    }, CAMERA_INTERVAL);

    return () => clearInterval(timer);
    // lookup 은 매 렌더마다 새로 만들어지지만, 자동 입장 설정이 바뀔 때만 다시 연결하면 충분하다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cameraOn, autoCheckIn]);

  // 화면을 떠나면 카메라를 끈다
  useEffect(() => stopCamera, [stopCamera]);

  const resultClass = !ticket
    ? ''
    : entered
      ? 'admin-ticket-check-result--entered'
      : ticket.checkable
        ? 'admin-ticket-check-result--ok'
        : 'admin-ticket-check-result--blocked';

  const resultTitle = !ticket
    ? ''
    : entered
      ? '입장 처리 완료'
      : ticket.checkable
        ? '입장 가능'
        : blockMessage(ticket);

  return (
    <div className="admin-page">
      <div className="admin-page-header">
        <div>
          <p className="admin-breadcrumb">관리자 › 입장 확인</p>
          <h1>입장 확인</h1>
        </div>
      </div>

      {/* 오늘 입장 현황 */}
      <section className="admin-card">
        <div className="admin-card-header">
          <h2 className="admin-card-title">오늘 입장 현황</h2>
          <button className="admin-btn" onClick={loadToday}>새로고침</button>
        </div>
        {todayError && <p className="admin-empty admin-error">{todayError}</p>}
        {!todayError && today.length === 0 && <p className="admin-empty">오늘 티켓이 발급된 회차가 없습니다.</p>}
        {today.length > 0 && (
          <ul className="admin-ticket-today-list">
            {today.map((row) => {
              const percent = row.issuedCount ? Math.round((row.enteredCount / row.issuedCount) * 100) : 0;
              return (
                <li key={row.scheduleId} className="admin-ticket-today-item">
                  <div className="admin-ticket-today-info">
                    <strong>{row.performanceTitle}</strong>
                    <span>{formatDateTime(row.startAt).slice(11)} · {row.venueName}</span>
                  </div>
                  <div className="admin-ticket-today-count">
                    <b>{row.enteredCount}</b> / {row.issuedCount}명
                  </div>
                  <div className="admin-ticket-today-track" aria-label={`입장률 ${percent}%`}>
                    <span style={{ width: `${percent}%` }} />
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </section>

      <div className="admin-ticket-check-grid">
        {/* 스캔 + 결과 */}
        <section className="admin-card">
          <div className="admin-card-body">
            <form className="admin-ticket-check-form" onSubmit={handleSubmit}>
              <label className="admin-field admin-field-grow">
                QR 값 또는 티켓 번호
                <input
                  ref={inputRef}
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  placeholder="QR 스캐너로 찍거나 티켓 번호(T...)를 입력하세요"
                  autoFocus
                  autoComplete="off"
                />
              </label>
              <button className="admin-btn admin-btn-outline admin-btn-lg" disabled={busy || !code.trim()}>조회</button>
              {canUseCamera && (
                <button
                  type="button"
                  className="admin-btn admin-btn-lg"
                  onClick={cameraOn ? stopCamera : startCamera}
                >
                  {cameraOn ? '카메라 끄기' : '카메라로 찍기'}
                </button>
              )}
            </form>

            <label className="admin-ticket-check-auto">
              <input type="checkbox" checked={autoCheckIn} onChange={(e) => setAutoCheckIn(e.target.checked)} />
              입장 가능한 티켓은 조회 즉시 입장 처리
            </label>

            {cameraOn && (
              <div className="admin-ticket-check-camera">
                <video ref={videoRef} muted playsInline />
              </div>
            )}

            {error && <p className="admin-ticket-check-error">{error}</p>}

            {ticket && (
              <div className={`admin-ticket-check-result ${resultClass}`}>
                <div className="admin-ticket-check-banner">{resultTitle}</div>
                <dl className="admin-dl admin-ticket-check-dl">
                  <dt>공연</dt><dd>{ticket.performanceTitle}</dd>
                  <dt>회차</dt><dd>{formatDateTime(ticket.startAt)}</dd>
                  <dt>공연장</dt><dd>{ticket.venueName}</dd>
                  <dt>좌석</dt>
                  <dd>
                    <strong>{ticket.seatLabel}</strong> {gradeLabel(ticket.seatGrade)}
                    {ticket.wheelchair && <span className="admin-badge admin-ticket-check-wheelchair">휠체어석</span>}
                  </dd>
                  <dt>회원</dt><dd>{ticket.memberNickname} ({ticket.memberLoginId})</dd>
                  <dt>예매번호</dt><dd>{ticket.bookingNumber}</dd>
                  <dt>티켓번호</dt><dd>{ticket.ticketNumber}</dd>
                  {ticket.usedAt && (<><dt>입장 시각</dt><dd>{formatDateTime(ticket.usedAt)}</dd></>)}
                </dl>
                {ticket.checkable && !entered && (
                  <button className="admin-btn admin-btn-primary admin-btn-lg admin-ticket-check-enter" onClick={handleCheckIn} disabled={busy}>
                    입장 처리
                  </button>
                )}
              </div>
            )}

            {!ticket && !error && (
              <p className="admin-empty">티켓 QR 을 찍으면 공연·좌석 정보가 여기에 표시됩니다.</p>
            )}
          </div>
        </section>

        {/* 최근 처리 내역 */}
        <section className="admin-card">
          <div className="admin-card-header">
            <h2 className="admin-card-title">최근 처리 <small>이 화면에서만 보관</small></h2>
          </div>
          {history.length === 0 ? (
            <p className="admin-empty">아직 처리한 티켓이 없습니다.</p>
          ) : (
            <ul className="admin-ticket-history">
              {history.map((item, index) => (
                <li key={`${item.at.getTime()}-${index}`} className={item.ok ? 'is-ok' : 'is-fail'}>
                  <span className="admin-ticket-history-time">{item.at.toTimeString().slice(0, 8)}</span>
                  <div>
                    <strong>{item.title}</strong>
                    {item.seat && <span> · {item.seat}</span>}
                    <p>{item.message}</p>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}