import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { errorText, formatDateTime } from '../../api/api';
import {
  getAdminPerformance,
  getAdminSchedules,
  createSchedule,
  updateSchedule,
  cancelSchedule,
  getSeatPrices,
  getScheduleCancelPreview,
  getScheduleSeatPrices,
} from '../../services/adminService';
import ScheduleCancelModal from './ScheduleCancelModal';
import ScheduleBulkModal from './ScheduleBulkModal';
import SeatPriceFields, { initialPrices, missingGrades, toSeatPriceRequest, changedPrices } from './SeatPriceFields';
import './Admin.css';

// 폼의 빈 상태 (등록할 때 사용)
const EMPTY_FORM = { startAt: '', endAt: '' };

const STATUS_LABEL = {
  SCHEDULED: '정상',
  CANCELLED: '취소',
};

// 서버 값 '2026-12-01T19:30:00' → datetime-local 입력칸 값 '2026-12-01T19:30'
const toInputValue = (value) => (value ? value.slice(0, 16) : '');

// 검증 오류면 첫 번째 필드 메시지, 아니면 null (FaqManage와 같은 방식)
const firstFieldError = (e) => {
  const fields = e.response?.data?.data;
  return fields && typeof fields === 'object' && !Array.isArray(fields)
    ? Object.values(fields)[0]
    : null;
};

// 좌석 수 표시: 좌석이 아직 없으면(좌석 생성 전) '좌석 없음', 있으면 '남은 / 전체'
const formatSeats = (schedule) => {
  const total = schedule.totalSeats ?? 0;
  const available = schedule.availableSeats ?? 0;
  if (total === 0) return '좌석 없음';
  return `${available.toLocaleString()} / ${total.toLocaleString()}`;
};

export default function ScheduleManage() {
  const { performanceId } = useParams(); // URL의 :performanceId

  const [performance, setPerformance] = useState(null); // 공연 정보 (제목·공연장 표시용)
  const [schedules, setSchedules] = useState([]);       // 회차 목록
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [isFormOpen, setIsFormOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);     // null이면 등록, 숫자면 수정
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);          // 저장·취소 요청 중 (중복 클릭 방지)
  const [isBulkOpen, setIsBulkOpen] = useState(false);  // 일괄 등록 모달
  const [cancelTarget, setCancelTarget] = useState(null); // 예매가 있는 회차 취소 모달 (회차)

  // 좌석 등급별 가격 (회차 등록 때만 사용)
  const [seatInfo, setSeatInfo] = useState(null);       // 서버가 알려준 홀·등급·자동 가격
  const [seatError, setSeatError] = useState('');       // 어느 홀인지 모를 때 등 (등록 불가)
  const [prices, setPrices] = useState({});             // 입력칸 값 { VIP: 150000 }
    // 회차 수정 때: 이 회차 좌석의 지금 가격
  const [editPriceInfo, setEditPriceInfo] = useState(null);
  const [editPriceError, setEditPriceError] = useState('');
  const [editPrices, setEditPrices] = useState({});
  const editRequestRef = useRef(null);   // 수정 폼을 빠르게 바꿔 열 때 늦게 온 응답 무시

  // ===== 공연 정보 + 회차 목록 불러오기 =====
  // 다른 공연으로 빠르게 이동할 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록,
  // 요청마다 번호를 붙이고 가장 마지막 요청의 응답만 반영한다.
  const requestIdRef = useRef(0);

  const loadAll = async () => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;
    try {
      setLoading(true);
      setError('');
      const [perf, list] = await Promise.all([
        getAdminPerformance(performanceId),
        getAdminSchedules(performanceId),
      ]);
      if (isLatest()) {
        setPerformance(perf);
        setSchedules(list);
      }
      // 좌석 가격 정보는 실패해도 회차 목록은 보여야 하므로 따로 처리
      if (perf?.venueId && isLatest()) {
        setSeatInfo(null);   // 다른 공연의 가격이 잠깐 보이지 않게
        setSeatError('');
        getSeatPrices(performanceId)
          .then((info) => isLatest() && setSeatInfo(info))
          .catch((e) => isLatest() && setSeatError(errorText(e)));
      }
    } catch (e) {
      if (isLatest()) setError(errorText(e));
    } finally {
      if (isLatest()) setLoading(false);
    }
  };

  // 좌석 정보가 폼을 연 뒤에 도착해도 자동 가격이 채워지도록
  useEffect(() => {
    setPrices(initialPrices(seatInfo));
  }, [seatInfo]);

  // 다른 공연으로 이동하면(URL이 바뀌면) 다시 불러온다
  useEffect(() => {
    loadAll();
  }, [performanceId]);

  // ===== 폼 열기 / 닫기 =====
  const openCreateForm = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    setPrices(initialPrices(seatInfo));
    setIsFormOpen(true);
  };

    const openEditForm = (schedule) => {
    setEditingId(schedule.scheduleId);
    setForm({
      startAt: toInputValue(schedule.startAt),
      endAt: toInputValue(schedule.endAt),
    });
    setEditPriceInfo(null);
    setEditPriceError('');
    setEditPrices({});
    setIsFormOpen(true);

    // 가격을 못 불러와도 시간 수정은 할 수 있게 따로 처리
    editRequestRef.current = schedule.scheduleId;
    getScheduleSeatPrices(schedule.scheduleId)
      .then((info) => {
        if (editRequestRef.current !== schedule.scheduleId) return;
        setEditPriceInfo(info);
        setEditPrices(initialPrices(info));
      })
      .catch((e) => editRequestRef.current === schedule.scheduleId && setEditPriceError(errorText(e)));
  };

  const closeForm = () => {
    if (saving) return; // 저장 중에는 닫히지 않게
    setIsFormOpen(false);
  };

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  // ===== 등록 / 수정 저장 =====
    const handleSubmit = async (e) => {
    e.preventDefault();
    if (saving) return;

    if (!form.startAt || !form.endAt) {
      alert('공연 시작·종료 일시를 입력해 주세요.');
      return;
    }
    if (editingId === null) {
      if (seatError) {
        alert('좌석 정보를 확인할 수 없어 회차를 등록할 수 없습니다.\n' + seatError);
        return;
      }
      const missing = missingGrades(seatInfo, prices);
      if (missing.length > 0) {
        alert(`좌석 가격을 입력해 주세요: ${missing.join(', ')}`);
        return;
      }
    }

    try {
      setSaving(true);
      if (editingId === null) {
        await createSchedule(performanceId, { ...form, seatPrices: toSeatPriceRequest(prices) });
      } else {
        // 지금 가격과 달라진 등급만 보냄 (하나도 없으면 seatPrices 자체를 안 보냄 → 시간만 수정)
        const seatPrices = changedPrices(editPriceInfo, editPrices);
        await updateSchedule(editingId, {
          ...form,
          ...(Object.keys(seatPrices).length > 0 && { seatPrices }),
        });
      }
      setSaving(false);      // closeForm()이 막히지 않도록 먼저 해제
      setIsFormOpen(false);
      await loadAll();
    } catch (e) {
      // 예매·선점이 있는 회차는 시간·가격 모두 수정 불가 → 이유를 분명하게 안내
      if (e.response?.data?.code === 'SCHEDULE_HAS_RESERVATIONS') {
        alert('예매되었거나 좌석을 선택 중인 회원이 있어 회차를 수정할 수 없습니다.\n(이미 결제된 금액과 달라지지 않도록 막고 있습니다)');
      } else {
        // 시간 순서·겹침·가격 범위 등은 서버가 이유를 message에 담아 준다
        alert('저장에 실패했습니다. ' + (firstFieldError(e) ?? errorText(e)));
      }
    } finally {
      setSaving(false);
    }
  };

  // ===== 회차 취소 =====
  // 예매(결제 대기 포함)가 있으면 일괄 환불 모달, 없으면 기존처럼 확인창 후 바로 취소
  const handleCancel = async (schedule) => {
    try {
      setSaving(true);
      const preview = await getScheduleCancelPreview(schedule.scheduleId);
      if (preview.confirmedCount > 0 || preview.pendingCount > 0) {
        setCancelTarget(schedule);
        return;
      }
    } catch (e) {
      alert('회차 정보를 확인하지 못했습니다. ' + errorText(e));
      return;
    } finally {
      setSaving(false);
    }

    const message =
      `${formatDateTime(schedule.startAt)} 회차를 취소하시겠습니까?\n` +
      '취소한 회차는 다시 되돌리거나 수정할 수 없습니다.';
    if (!window.confirm(message)) return;

    try {
      setSaving(true);
      await cancelSchedule(schedule.scheduleId);
      await loadAll();
    } catch (e) {
      // 예매는 없지만 좌석을 고르는 중(선점)인 회원이 있으면 SCHEDULE_HAS_RESERVATIONS → 선점 시간이 지나면 다시
      if (e.response?.data?.code === 'SCHEDULE_HAS_RESERVATIONS') {
        alert('지금 좌석을 선택 중인 회원이 있어 취소할 수 없습니다. 잠시 후(선점 시간이 지나면) 다시 시도해 주세요.');
      } else {
        alert('취소에 실패했습니다. ' + errorText(e));
      }
    } finally {
      setSaving(false);
    }
  };

  // ===== 화면 =====
  const hasVenue = Boolean(performance?.venueId);

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">
        <Link to="/admin/performances">관리자 › 공연 관리</Link> › 회차 관리
      </p>

      <div className="admin-page-header">
        <h1>회차 관리</h1>
        <div className="admin-page-actions">
          {/* 요일·시간 규칙으로 여러 회차를 한 번에 (미리보기 후 등록) */}
          <button
            type="button"
            className="admin-btn admin-btn-outline admin-btn-lg"
            onClick={() => setIsBulkOpen(true)}
            disabled={!hasVenue || saving}
          >
            일괄 등록
          </button>
          <button
            type="button"
            className="admin-btn admin-btn-primary admin-btn-lg"
            onClick={openCreateForm}
            disabled={!hasVenue || saving}
          >
            + 회차 추가
          </button>
        </div>
      </div>

      {/* 공연 정보 */}
      {performance && (
        <div className="admin-card">
          <div className="admin-card-body">
            <h2 className="admin-card-title">{performance.title}</h2>
            <p className="admin-card-hint">
              {performance.performanceId} · 공연장: {performance.venueName ?? '-'} · 기간:{' '}
              {performance.startDate ?? '?'} ~ {performance.endDate ?? '?'}
            </p>
            {!hasVenue && (
              <p className="admin-message admin-error">
                공연장 정보가 없는 공연이라 회차를 등록할 수 없습니다.
              </p>
            )}
          </div>
        </div>
      )}

      {/* 회차 목록 */}
      <div className="admin-card">
        <div className="admin-card-header">
          <h2 className="admin-card-title">회차 목록 · {schedules.length}건</h2>
          <span className="admin-card-hint">취소한 회차는 흐리게 표시됩니다</span>
        </div>

        {loading && <p className="admin-empty">불러오는 중...</p>}
        {error && <p className="admin-empty admin-error">{error}</p>}

        {!loading && !error && (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>회차 ID</th>
                  <th>공연 시작</th>
                  <th>공연 종료</th>
                  <th className="text-center">잔여 / 전체</th>
                  <th className="text-center">상태</th>
                  <th className="text-center">관리</th>
                </tr>
              </thead>
              <tbody>
                {schedules.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="admin-empty">등록된 회차가 없습니다.</td>
                  </tr>
                ) : (
                  schedules.map((s) => {
                    const cancelled = s.status === 'CANCELLED';
                    return (
                      <tr key={s.scheduleId} className={cancelled ? 'is-hidden' : ''}>
                        <td>{s.scheduleId}</td>
                        <td className="nowrap">{formatDateTime(s.startAt)}</td>
                        <td className="nowrap">{formatDateTime(s.endAt)}</td>
                        <td className="text-center nowrap">{formatSeats(s)}</td>
                        <td className="text-center">
                          <span className={`status-badge status-${s.status.toLowerCase()}`}>
                            {STATUS_LABEL[s.status] ?? s.status}
                          </span>
                        </td>
                        <td className="text-center nowrap">
                          {/* 좌석 현황·판매 중지 (취소된 회차는 보기만) */}
                          <Link className="admin-btn" to={`/admin/schedules/${s.scheduleId}/seats`}>
                            좌석
                          </Link>
                          {cancelled ? (
                            // 취소된 회차: 환불에 실패해 남은 예매가 있을 수 있어서 다시 확인·재시도할 수 있게
                            <button
                              type="button"
                              className="admin-btn admin-btn-text"
                              onClick={() => setCancelTarget(s)}
                              disabled={saving}
                            >
                              환불 확인
                            </button>
                          ) : (
                            <>
                              <button
                                type="button"
                                className="admin-btn"
                                onClick={() => openEditForm(s)}
                                disabled={saving}
                              >
                                수정
                              </button>
                              <button
                                type="button"
                                className="admin-btn"
                                onClick={() => handleCancel(s)}
                                disabled={saving}
                              >
                                취소
                              </button>
                            </>
                          )}
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* 일괄 등록 (모달) */}
      {isBulkOpen && performance && (
        <ScheduleBulkModal
          performance={performance}
          seatInfo={seatInfo}
          seatError={seatError}
          onClose={() => setIsBulkOpen(false)}
          onCreated={() => {
            setIsBulkOpen(false);
            loadAll();
          }}
        />
      )}

      {/* 예매가 있는 회차 취소 · 환불 재시도 (모달) */}
      {cancelTarget && (
        <ScheduleCancelModal
          schedule={cancelTarget}
          onClose={() => setCancelTarget(null)}
          onDone={() => {
            setCancelTarget(null);
            loadAll();
          }}
        />
      )}

       {/* 등록·수정 폼 (모달) */}
      {isFormOpen && (
        <div className="admin-modal-backdrop" onClick={closeForm}>
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h2>{editingId === null ? '회차 추가' : '회차 수정'}</h2>

            <form onSubmit={handleSubmit} className="admin-form">
              <div className="admin-form-row">
                <label>
                  공연 시작
                  <input type="datetime-local" name="startAt" value={form.startAt} onChange={handleChange} />
                </label>
                <label>
                  공연 종료
                  <input type="datetime-local" name="endAt" value={form.endAt} onChange={handleChange} />
                </label>
              </div>

              {/* 예매 안내는 등록할 때만 (수정에는 맞지 않는 문구) */}
              {editingId === null && (
                <p className="admin-form-help">등록하면 바로 예매가 열리고, 공연 당일 시작 전까지 예매할 수 있습니다.</p>
              )}

              {/* 좌석 등급별 가격: 등록은 공연 가격 안내 기준, 수정은 이 회차의 지금 가격 (바꾼 등급만 저장) */}
              {editingId === null ? (
                <SeatPriceFields
                  info={seatInfo}
                  error={seatError}
                  prices={prices}
                  onChange={(grade, value) => setPrices((prev) => ({ ...prev, [grade]: value }))}
                />
              ) : (
                <SeatPriceFields
                  mode="edit"
                  info={editPriceInfo}
                  error={editPriceError}
                  prices={editPrices}
                  onChange={(grade, value) => setEditPrices((prev) => ({ ...prev, [grade]: value }))}
                />
              )}

              <div className="admin-form-actions">
                <button type="button" className="admin-btn" onClick={closeForm} disabled={saving}>
                  닫기
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={saving}>
                  {saving ? '저장 중...' : editingId === null ? '등록' : '저장'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
}