import { useEffect, useRef, useState } from 'react';
import { errorText, formatDateTime } from '../../api/api';
import { createSchedulesBulk } from '../../services/adminService';
import SeatPriceFields, { initialPrices, missingGrades, toSeatPriceRequest } from './SeatPriceFields';

/*
 * 회차 일괄 등록 모달 (회차 관리 화면의 [일괄 등록] 버튼).
 * 1) 기간 + 요일·시간 규칙 + 공연 시간 + 예매 오픈·마감을 입력
 * 2) [미리보기] → 서버가 만들 회차와 건너뛸 날(이유)을 계산해서 보여줌 (저장 안 함)
 * 3) [N개 등록] → 실제 저장
 * 입력을 바꾸면 미리보기를 지운다 → 항상 "지금 입력값으로 본 미리보기"만 등록할 수 있게
 * 좌석 등급별 가격도 같이 입력 (모든 회차 같은 가격) → 회차마다 좌석이 만들어진다
 */

const DAYS = [
  { value: 'MONDAY', label: '월' },
  { value: 'TUESDAY', label: '화' },
  { value: 'WEDNESDAY', label: '수' },
  { value: 'THURSDAY', label: '목' },
  { value: 'FRIDAY', label: '금' },
  { value: 'SATURDAY', label: '토' },
  { value: 'SUNDAY', label: '일' },
];
const WEEKDAY_LABEL = ['일', '월', '화', '수', '목', '금', '토'];   // Date.getDay() 순서
const MAX_SLOTS = 10;

// 오늘 날짜 'YYYY-MM-DD' (내 컴퓨터 시간 기준)
const todayText = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

// 공연 런타임 글자('2시간 30분', '150분')에서 분 숫자 뽑기. 못 읽으면 120분
const parseRuntime = (text) => {
  if (!text) return 120;
  const hours = Number(text.match(/(\d+)\s*시간/)?.[1] ?? 0);
  const minutes = Number(text.match(/(\d+)\s*분/)?.[1] ?? 0);
  const total = hours * 60 + minutes;
  return total >= 10 ? total : 120;
};

// '2026-11-03T19:30:00' → '11.03 (화) 19:30'
const shortDateTime = (value) => {
  const d = new Date(value);
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  const hh = String(d.getHours()).padStart(2, '0');
  const mi = String(d.getMinutes()).padStart(2, '0');
  return `${mm}.${dd} (${WEEKDAY_LABEL[d.getDay()]}) ${hh}:${mi}`;
};

const firstFieldError = (e) => {
  const fields = e.response?.data?.data;
  return fields && typeof fields === 'object' && !Array.isArray(fields) ? Object.values(fields)[0] : null;
};

export default function ScheduleBulkModal({ performance, seatInfo, seatError, onClose, onCreated }) {
  // 기간 기본값: 오늘(또는 공연 시작일 중 늦은 날) ~ 공연 종료일
  const today = todayText();
  const defaultFrom = performance.startDate && performance.startDate > today ? performance.startDate : today;

  const [form, setForm] = useState({
    fromDate: defaultFrom,
    toDate: performance.endDate ?? '',
    runningMinutes: parseRuntime(performance.runtime),
    bookingOpenAt: '',
    closeMinutesBefore: 60,
  });
  const [slots, setSlots] = useState([{ days: [], startTime: '19:30' }]);
  const [prices, setPrices] = useState(() => initialPrices(seatInfo));   // 좌석 등급별 가격 입력칸
  const [preview, setPreview] = useState(null);   // 미리보기 결과 (입력이 바뀌면 null)
  const [busy, setBusy] = useState(false);
  const busyRef = useRef(false);                  // 빠른 두 번 클릭 방지 (state 보다 먼저 잠김)

  // 좌석 정보가 모달을 연 뒤에 도착하면 자동 가격으로 다시 채움
  useEffect(() => {
    setPrices(initialPrices(seatInfo));
  }, [seatInfo]);

  // ===== 입력 =====
  const changeForm = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
    setPreview(null);
  };

  const changeSlot = (index, patch) => {
    setSlots((prev) => prev.map((s, i) => (i === index ? { ...s, ...patch } : s)));
    setPreview(null);
  };

  const toggleDay = (index, day) => {
    const current = slots[index].days;
    changeSlot(index, { days: current.includes(day) ? current.filter((d) => d !== day) : [...current, day] });
  };

  const changePrice = (grade, value) => {
    setPrices((prev) => ({ ...prev, [grade]: value }));
    setPreview(null);
  };

  const addSlot = () => {
    setSlots((prev) => [...prev, { days: [], startTime: '14:00' }]);
    setPreview(null);
  };

  const removeSlot = (index) => {
    setSlots((prev) => prev.filter((_, i) => i !== index));
    setPreview(null);
  };

  // ===== 서버 요청 =====
  const buildRequest = (dryRun) => ({
    fromDate: form.fromDate,
    toDate: form.toDate,
    slots: slots.map((s) => ({ days: s.days, startTime: s.startTime })),
    runningMinutes: Number(form.runningMinutes),
    bookingOpenAt: form.bookingOpenAt,
    closeMinutesBefore: Number(form.closeMinutesBefore),
    dryRun,
    seatPrices: toSeatPriceRequest(prices),
  });

  // 화면에서 먼저 막을 수 있는 것만 확인 (나머지는 서버가 검사)
  const validate = () => {
    if (!form.fromDate || !form.toDate) return '기간을 입력해 주세요.';
    if (form.toDate < form.fromDate) return '종료일은 시작일과 같거나 뒤여야 합니다.';
    if (slots.some((s) => s.days.length === 0)) return '요일을 하나 이상 골라 주세요.';
    if (slots.some((s) => !s.startTime)) return '시작 시각을 입력해 주세요.';
    if (!form.bookingOpenAt) return '예매 오픈 일시를 입력해 주세요.';
    if (seatError) return '좌석 정보를 확인할 수 없어 회차를 등록할 수 없습니다.\n' + seatError;
    const missing = missingGrades(seatInfo, prices);
    if (missing.length > 0) return `좌석 가격을 입력해 주세요: ${missing.join(', ')}`;
    return null;
  };

  const send = async (dryRun) => {
    const message = validate();
    if (message) {
      alert(message);
      return null;
    }
    if (busyRef.current) return null;
    busyRef.current = true;
    setBusy(true);
    try {
      return await createSchedulesBulk(performance.performanceId, buildRequest(dryRun));
    } catch (e) {
      alert((dryRun ? '미리보기에 실패했습니다. ' : '등록에 실패했습니다. ') + (firstFieldError(e) ?? errorText(e)));
      return null;
    } finally {
      busyRef.current = false;
      setBusy(false);
    }
  };

  const handlePreview = async (e) => {
    e.preventDefault();
    const result = await send(true);
    if (result) setPreview(result);
  };

  const handleCreate = async () => {
    if (!preview || preview.createdCount === 0) return;
    if (!window.confirm(`회차 ${preview.createdCount}개를 등록할까요?`)) return;

    const result = await send(false);
    if (!result) return;
    // 미리보기와 등록 사이에 다른 관리자가 회차를 넣었으면 개수가 달라질 수 있어서 실제 결과로 알려준다
    const skippedText = result.skippedCount > 0 ? `\n(건너뜀 ${result.skippedCount}개)` : '';
    alert(`회차 ${result.createdCount}개를 등록했습니다.${skippedText}`);
    onCreated();
  };

  const closeIfIdle = () => {
    if (!busy) onClose();
  };

  return (
    <div className="admin-modal-backdrop" onClick={closeIfIdle}>
      <div className="admin-modal admin-modal-wide" onClick={(e) => e.stopPropagation()}>
        <h2>회차 일괄 등록</h2>
        <p className="admin-form-help">
          공연 기간 {performance.startDate ?? '?'} ~ {performance.endDate ?? '?'} 안에서, 고른 요일·시각마다 회차를 만듭니다.
        </p>

        <form onSubmit={handlePreview} className="admin-form">
          <div className="admin-form-row">
            <label>
              시작일
              <input
                type="date"
                name="fromDate"
                value={form.fromDate}
                min={performance.startDate ?? undefined}
                max={form.toDate || performance.endDate || undefined}
                onChange={changeForm}
              />
            </label>
            <label>
              종료일
              <input
                type="date"
                name="toDate"
                value={form.toDate}
                min={form.fromDate || performance.startDate || undefined}
                max={performance.endDate ?? undefined}
                onChange={changeForm}
              />
            </label>
          </div>

          {/* 요일·시각 규칙 (여러 줄) */}
          <div className="bulk-slots">
            <span className="bulk-slots-title">요일 · 시작 시각</span>
            {slots.map((slot, index) => (
              <div className="bulk-slot" key={index}>
                <div className="bulk-days" role="group" aria-label={`${index + 1}번째 규칙 요일`}>
                  {DAYS.map((d) => (
                    <button
                      key={d.value}
                      type="button"
                      className={`bulk-day${slot.days.includes(d.value) ? ' is-on' : ''}`}
                      aria-pressed={slot.days.includes(d.value)}
                      onClick={() => toggleDay(index, d.value)}
                    >
                      {d.label}
                    </button>
                  ))}
                </div>
                <input
                  type="time"
                  aria-label={`${index + 1}번째 규칙 시작 시각`}
                  value={slot.startTime}
                  onChange={(e) => changeSlot(index, { startTime: e.target.value })}
                />
                <button
                  type="button"
                  className="admin-btn admin-btn-text"
                  onClick={() => removeSlot(index)}
                  disabled={slots.length === 1}
                  aria-label={`${index + 1}번째 규칙 삭제`}
                >
                  ✕
                </button>
              </div>
            ))}
            <button
              type="button"
              className="admin-btn admin-btn-outline"
              onClick={addSlot}
              disabled={slots.length >= MAX_SLOTS}
            >
              + 요일·시각 추가
            </button>
          </div>

          <div className="admin-form-row">
            <label>
              공연 시간 (분)
              <input type="number" name="runningMinutes" min={10} max={1440} value={form.runningMinutes} onChange={changeForm} />
            </label>
            <label>
              예매 마감 (공연 몇 분 전)
              <input type="number" name="closeMinutesBefore" min={0} max={10080} value={form.closeMinutesBefore} onChange={changeForm} />
            </label>
          </div>
          <label>
            예매 오픈 (모든 회차 같음)
            <input type="datetime-local" name="bookingOpenAt" value={form.bookingOpenAt} onChange={changeForm} />
          </label>

          {/* 좌석 등급별 가격 (모든 회차 같음) */}
          <SeatPriceFields info={seatInfo} error={seatError} prices={prices} onChange={changePrice} />

          {/* 미리보기 결과 */}
          {preview && (
            <div className="bulk-preview">
              <p className="bulk-preview-summary">
                등록 <strong>{preview.createdCount}개</strong>
                {preview.skippedCount > 0 && <> · 건너뜀 <strong className="admin-error">{preview.skippedCount}개</strong></>}
              </p>
              {preview.created.length > 0 && (
                <ul className="bulk-preview-list">
                  {preview.created.map((item) => (
                    <li key={item.startAt}>
                      <span>{shortDateTime(item.startAt)}</span>
                      <span className="cell-sub">마감 {formatDateTime(item.bookingCloseAt)}</span>
                    </li>
                  ))}
                </ul>
              )}
              {preview.skipped.length > 0 && (
                <ul className="bulk-preview-list is-skipped">
                  {preview.skipped.map((item) => (
                    <li key={item.startAt}>
                      <span>{shortDateTime(item.startAt)}</span>
                      <span className="admin-error">{item.reason}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}

          <div className="admin-form-actions">
            <button type="button" className="admin-btn" onClick={onClose} disabled={busy}>
              닫기
            </button>
            <button type="submit" className="admin-btn admin-btn-outline" disabled={busy}>
              {busy && !preview ? '계산 중...' : '미리보기'}
            </button>
            <button
              type="button"
              className="admin-btn admin-btn-primary"
              onClick={handleCreate}
              disabled={busy || !preview || preview.createdCount === 0}
              title={!preview ? '먼저 미리보기를 눌러 주세요' : undefined}
            >
              {preview ? `${preview.createdCount}개 등록` : '등록'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}