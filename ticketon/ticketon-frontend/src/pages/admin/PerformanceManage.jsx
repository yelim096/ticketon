import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  getAdminPerformances,
  getAdminPerformance,
  getAdminVenues,
  getAdminVenuePlaces,
  getAdminPlaceGrades,
  getAdminSchedules,
  createAdminPerformance,
  updateAdminPerformance,
  deleteAdminPerformance,
  uploadAdminPerformanceImage,
  addAdminPerformanceImageUrl,
} from '../../services/adminService';
import { errorText } from '../../api/api';
import AdminPagination from './AdminPagination';
import useListParams from './useListParams';
import PerformancePriceFields, {
  EMPTY_PRICE_ROW,
  parsePriceGuidance,
  toPriceGuidance,
  validatePriceRows,
} from './PerformancePriceFields';
import PerformanceImageManage from './PerformanceImageManage';

import './Admin.css';

const PAGE_SIZE = 10;

// KOPIS 장르 이름 (DB의 genrenm 값과 같아야 함)
const GENRES = ['', '연극', '뮤지컬', '서양음악(클래식)', '한국음악(국악)', '대중음악', '무용', '대중무용', '서커스/마술', '복합'];
// 공연 상태: DB(prfstate)에는 KOPIS 수집과 같은 한글 이름(공연예정/공연중/공연완료)으로 저장된다
// 검색은 이름으로 보내고, 서버가 예전 코드(01/02/03) 데이터도 같이 찾아 준다
const STATES = [
  { value: '', label: '전체' },
  { value: '공연예정', label: '공연예정' },
  { value: '공연중', label: '공연중' },
  { value: '공연완료', label: '공연완료' },
];
const STATE_NAME = { '01': '공연예정', '02': '공연중', '03': '공연완료' };
// 표시·뱃지 색은 코드 기준으로 맞춘다 (한글 이름·예전 코드 어느 쪽이 와도 같은 모양)
const STATE_CODE = { 공연예정: '01', 공연중: '02', 공연완료: '03' };
const toStateCode = (state) => STATE_CODE[state] ?? state;
const stateLabel = (state) => STATE_NAME[toStateCode(state)] ?? state ?? '-';
// 상태 뱃지 색 (공연예정은 기본 모양)
const STATE_BADGE = { '02': 'status-perf-ongoing', '03': 'status-perf-done' };

const EMPTY_SEARCH = { genre: '', state: '', q: '', from: '', to: '' };

// 공연 등록 폼의 빈 상태
const EMPTY_CREATE = {
  title: '',
  genre: '',
  venueId: '',
  placeId: '',      // 세부 공연장(홀) = venue_place.mt13id. 회차 좌석을 이 홀 배치도로 만든다
  startDate: '',
  endDate: '',
  runtime: '',
  ageMin: '',
  cast: '',
  producer: '',
  priceRows: [{ ...EMPTY_PRICE_ROW }],
  timeGuidance: '',
  posterUrl: '',
};

// 관람 연령 숫자 → 저장할 글자 (KOPIS 와 같은 형식, 백엔드 @Pattern 과 같은 규칙)
const toAgeText = (ageMin) => {
  if (ageMin === '') return null;
  return Number(ageMin) === 0 ? '전체 관람가' : `만 ${Number(ageMin)}세 이상`;
};

// 저장된 관람 연령 글자 → 숫자 입력값 (읽을 수 없으면 '')
const parseAgeMin = (text) => {
  if (!text) return '';
  if (text.includes('전체')) return '0';
  return text.match(/(\d{1,2})\s*세/)?.[1] ?? '';
};

// 오늘 날짜 'YYYY-MM-DD' (내 컴퓨터 시간 기준)
const todayText = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

// 등록 폼에서 미리 보여줄 상태 (서버도 같은 규칙으로 정함: 시작 전 01 / 기간 중 02 / 끝남 03)
const previewState = (startDate, endDate) => {
  if (!startDate || !endDate) return null;
  const today = todayText();
  if (today < startDate) return '01';
  if (today > endDate) return '03';
  return '02';
};

// 서버 검증 오류({ 필드명: 메시지 }) 중 첫 번째 메시지
const firstFieldError = (e) => {
  const fields = e.response?.data?.data;
  return fields && typeof fields === 'object' && !Array.isArray(fields) ? Object.values(fields)[0] : null;
};

// 상세 패널 "회차 · 좌석"에 보여줄 다가오는 회차 수
const UPCOMING_LIMIT = 5;

// '2026-11-12T19:30:00' → '11/12 (목) 19:30'
const WEEK = ['일', '월', '화', '수', '목', '금', '토'];
const formatScheduleTime = (value) => {
  const d = new Date(value);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getMonth() + 1}/${d.getDate()} (${WEEK[d.getDay()]}) ${pad(d.getHours())}:${pad(d.getMinutes())}`;
};

export default function PerformanceManage() {
  // 검색 조건·페이지는 주소에 저장 (?genre=뮤지컬&q=레미&page=3)
  // → 회차 관리에 갔다가 [공연 관리]로 돌아오거나 새로고침해도 보던 목록 그대로
  // 입력 중인 값(form)과 실제로 조회에 쓰는 값(search)을 나눔 (form 은 주소의 값으로 시작)
  const { search, page, update, listUrl } = useListParams(EMPTY_SEARCH);
  const [form, setForm] = useState(search);
  const setPage = (next) => update({ page: next });
  const [reloadKey, setReloadKey] = useState(0);   // 조건은 그대로 두고 목록만 다시 불러올 때 (+1)
  const reload = () => setReloadKey((k) => k + 1);
  const listState = { performanceListUrl: listUrl };   // 회차 관리·좌석 현황이 [공연 관리]로 돌아올 주소

  const [result, setResult] = useState({ content: [], page: { totalPages: 0, totalElements: 0 } });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [detail, setDetail] = useState(null); // 선택한 공연 상세

  // 상세 패널의 회차 목록 (좌석 관리 바로가기용). null = 불러오는 중
  const [detailSchedules, setDetailSchedules] = useState(null);

  // 공연 등록·수정 (같은 모달). editingId 가 있으면 수정, null 이면 등록
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [createForm, setCreateForm] = useState(EMPTY_CREATE);
  // 신규 공연 등록용 이미지
  const [posterFile, setPosterFile] = useState(null);
  const [introFiles, setIntroFiles] = useState([]);
  const [introUrl, setIntroUrl] = useState('');
  // 신규 등록 이미지 미리보기용 임시 URL
  const [posterPreviewUrl, setPosterPreviewUrl] = useState('');
  const [introPreviewUrls, setIntroPreviewUrls] = useState([]);

  // 포스터 파일 미리보기
  useEffect(() => {
    if (!posterFile) {
      setPosterPreviewUrl('');
      return;
    }

    const url = URL.createObjectURL(posterFile);
    setPosterPreviewUrl(url);

    // 파일이 바뀌거나 컴포넌트가 사라지면 임시 URL 정리
    return () => URL.revokeObjectURL(url);
  }, [posterFile]);

  // INTRO 파일 여러 장 미리보기
  useEffect(() => {
    const previews = introFiles.map((file) => ({
      file,
      url: URL.createObjectURL(file),
    }));

    setIntroPreviewUrls(previews);

    // 파일이 바뀌거나 컴포넌트가 사라지면 임시 URL 정리
    return () => {
      previews.forEach(({ url }) => URL.revokeObjectURL(url));
    };
  }, [introFiles]);
  const [legacy, setLegacy] = useState({ age: null, price: null });
  const [venues, setVenues] = useState([]);   // 공연장 select 목록 (처음 열 때 한 번만 불러옴)
  const [places, setPlaces] = useState([]);   // 고른 공연장의 세부 공연장(홀) 목록 [{ placeId, name, seatCount }]
  const [placesLoading, setPlacesLoading] = useState(false);
  const placeRequestRef = useRef(0);          // 공연장을 빠르게 바꿀 때 늦게 온 예전 홀 목록 무시
  const [placeGrades, setPlaceGrades] = useState(null);   // 고른 홀의 좌석 등급 [{ grade, seatCount }] (null = 홀 미선택 → 직접 입력)
  const [gradesLoading, setGradesLoading] = useState(false);
  const gradeRequestRef = useRef(0);          // 홀을 빠르게 바꿀 때 늦게 온 예전 등급 목록 무시
  const [saving, setSaving] = useState(false);

  // 페이지를 빠르게 넘길 때 늦게 도착한 예전 응답이 화면을 덮어쓰지 않도록 (다른 관리자 화면과 같은 방식)
  const requestIdRef = useRef(0);

  useEffect(() => {
    const requestId = ++requestIdRef.current;
    const isLatest = () => requestId === requestIdRef.current;

    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const data = await getAdminPerformances({ ...search, page, size: PAGE_SIZE });
        if (isLatest()) setResult(data);
      } catch (e) {
        if (isLatest()) setError(errorText(e));
      } finally {
        if (isLatest()) setLoading(false);
      }
    };
    load();
  }, [search, page, reloadKey]);

  // 조회 버튼: 입력값을 조회 조건으로 확정하고 1페이지로
  const handleSearch = (e) => {
    e.preventDefault();
    update({ ...form, q: form.q.trim(), page: 0 });
    setDetail(null);
  };

  // 장르·상태는 고르는 즉시 조회 (검색어는 마지막으로 '조회'한 값 그대로 유지)
  const changeFilter = (name, value) => {
    setForm((prev) => ({ ...prev, [name]: value }));
    update({ [name]: value, page: 0 });
    setDetail(null);
  };


  // 초기화 버튼
  const handleReset = () => {
    setForm(EMPTY_SEARCH);
    update({ ...EMPTY_SEARCH, page: 0 });
    setDetail(null);
  };

  const openDetail = async (performanceId) => {
    try {
      setDetail(await getAdminPerformance(performanceId));
    } catch (e) {
      alert(errorText(e));
    }
  };

  const refreshDetail = async () => {
    if (!detail?.performanceId) return;

    const updated = await getAdminPerformance(detail.performanceId);
    setDetail(updated);
  };

  // 상세를 열면 그 공연의 회차를 불러온다 (오른쪽 패널 "회차 · 좌석")
  useEffect(() => {
    const performanceId = detail?.performanceId;
    if (!performanceId) {
      setDetailSchedules(null);
      return;
    }
    let ignore = false;   // 다른 공연을 빠르게 눌렀을 때 늦게 온 예전 회차가 덮어쓰지 않게
    setDetailSchedules(null);
    getAdminSchedules(performanceId)
      .then((list) => !ignore && setDetailSchedules(list))
      .catch(() => !ignore && setDetailSchedules([]));   // 실패해도 상세는 보이게 (회차 없음처럼)
    return () => { ignore = true; };
  }, [detail?.performanceId]);

  // 공연장 select 목록 (처음 한 번만 불러옴)
  const loadVenues = async () => {
    if (venues.length > 0) return;
    try {
      setVenues(await getAdminVenues());
    } catch (e) {
      alert('공연장 목록을 불러오지 못했습니다. ' + errorText(e));
    }
  };

  // 공연장이 바뀌면 그 공연장의 홀 목록을 다시 불러온다 (모달이 열려 있을 때만)
  useEffect(() => {
    const venueId = createForm.venueId;
    const requestId = ++placeRequestRef.current;
    if (!isCreateOpen || !venueId) {
      setPlaces([]);
      setPlacesLoading(false);
      return;
    }
    setPlacesLoading(true);
    getAdminVenuePlaces(venueId)
      .then((list) => {
        if (requestId !== placeRequestRef.current) return;
        setPlaces(list);
        // 홀이 하나뿐이면 자동 선택 (수정 폼처럼 이미 값이 있으면 그대로)
        if (list.length === 1) {
          setCreateForm((prev) => (prev.placeId ? prev : { ...prev, placeId: list[0].placeId }));
        }
      })
      .catch((e) => {
        if (requestId !== placeRequestRef.current) return;
        setPlaces([]);
        alert('세부 공연장 목록을 불러오지 못했습니다. ' + errorText(e));
      })
      .finally(() => {
        if (requestId === placeRequestRef.current) setPlacesLoading(false);
      });
  }, [isCreateOpen, createForm.venueId]);

  // 홀이 바뀌면 그 홀의 좌석 등급을 불러온다 (가격 안내 등급 select). 홀이 없거나 실패하면 직접 입력
  useEffect(() => {
    const placeId = createForm.placeId;
    const requestId = ++gradeRequestRef.current;
    if (!isCreateOpen || !placeId) {
      setPlaceGrades(null);
      setGradesLoading(false);
      return;
    }
    setGradesLoading(true);
    getAdminPlaceGrades(placeId)
      .then((list) => requestId === gradeRequestRef.current && setPlaceGrades(list))
      .catch(() => requestId === gradeRequestRef.current && setPlaceGrades(null))
      .finally(() => requestId === gradeRequestRef.current && setGradesLoading(false));
  }, [isCreateOpen, createForm.placeId]);

  // ===== 공연 등록 =====
  const openCreate = () => {
    setEditingId(null);
    setCreateForm(EMPTY_CREATE);
    setLegacy({ age: null, price: null });
    setPosterFile(null);
    setIntroFiles([]);
    setIntroUrl('');
    setIsCreateOpen(true);
    loadVenues();
  };

  // 공연 삭제: 관리자 등록 공연(TO...)만, 예매 내역이 있으면 서버가 막는다 (409 PERFORMANCE_HAS_RESERVATIONS)
  const handleDelete = async () => {
    if (saving) return;
    const message =
      `${detail.performanceId} ${detail.title}\n` +
      '공연과 회차·포스터를 모두 삭제할까요? 되돌릴 수 없습니다.\n' +
      '(예매 내역이 있는 공연은 삭제할 수 없습니다)';
    if (!window.confirm(message)) return;

    try {
      setSaving(true);
      const result = await deleteAdminPerformance(detail.performanceId);
      setDetail(null);
      reload();   // 목록 다시 불러오기
      alert(`공연을 삭제했습니다. (회차 ${result.deletedSchedules}개 함께 삭제)`);
    } catch (e) {
      alert('삭제에 실패했습니다. ' + errorText(e));
    } finally {
      setSaving(false);
    }
  };

  // ===== 공연 수정: 상세 값으로 폼을 채워서 같은 모달을 연다 =====
  const openEdit = () => {
    const price = parsePriceGuidance(detail.priceGuidance);
    const ageMin = parseAgeMin(detail.age);
    setLegacy({
      age: detail.age && ageMin === '' ? detail.age : null,
      price: price.unreadable ? detail.priceGuidance : null,
    });
    setEditingId(detail.performanceId);
    setCreateForm({
      title: detail.title ?? '',
      genre: detail.genreName ?? '',
      venueId: detail.venueId ?? '',
      placeId: detail.placeId ?? '',
      startDate: detail.startDate ?? '',
      endDate: detail.endDate ?? '',
      runtime: detail.runtime ?? '',
      ageMin,
      cast: detail.cast ?? '',
      producer: detail.producer ?? '',
      priceRows: price.rows,
      timeGuidance: detail.timeGuidance ?? '',
      posterUrl: detail.posterUrl ?? '',
    });
    setIsCreateOpen(true);
    setPosterFile(null);
    setIntroFiles([]);
    setIntroUrl('');
    loadVenues();
  };

  const selectedPlace = places.find((p) => p.placeId === createForm.placeId) ?? null;

  const closeCreate = () => {
    if (saving) return;
    setIsCreateOpen(false);
  };

  const handleCreateChange = (e) => {
    const { name, value } = e.target;
    // 공연장을 바꾸면 예전 공연장의 홀 선택은 비운다 (홀 목록은 위 useEffect 가 다시 불러옴)
    if (name === 'venueId') {
      setCreateForm((prev) => ({ ...prev, venueId: value, placeId: '' }));
      return;
    }
    if (name === 'ageMin' && !/^\d{0,2}$/.test(value)) return;
    setCreateForm((prev) => ({ ...prev, [name]: value }));
  };
  // 신규 공연 등록 후 이미지 업로드
  const uploadNewPerformanceImages = async (performanceId) => {
    const failures = [];

    // POSTER 파일: 기존 POSTER가 있다면 교체
    if (posterFile) {
      try {
        await uploadAdminPerformanceImage(
          performanceId,
          'POSTER',
          posterFile
        );
      } catch (error) {
        failures.push(`POSTER 파일: ${errorText(error)}`);
      }
    }

    // INTRO 파일: 여러 장 순서대로 추가
    for (let i = 0; i < introFiles.length; i++) {
      try {
        await uploadAdminPerformanceImage(
          performanceId,
          'INTRO',
          introFiles[i]
        );
      } catch (error) {
        failures.push(`INTRO ${i + 1}번째 파일: ${errorText(error)}`);
      }
    }

    // INTRO 외부 URL
    if (introUrl.trim()) {
      try {
        await addAdminPerformanceImageUrl(
          performanceId,
          'INTRO',
          introUrl.trim()
        );
      } catch (error) {
        failures.push(`INTRO 외부 URL: ${errorText(error)}`);
      }
    }

    return failures;
  };
  const handleCreate = async (e) => {
    e.preventDefault();
    if (saving) return;

    const f = createForm;
    if (!f.title.trim() || !f.genre || !f.venueId || !f.startDate || !f.endDate) {
      alert('공연명, 장르, 공연장, 공연 기간은 필수입니다.');
      return;
    }
    if (placesLoading) {
      alert('세부 공연장 목록을 불러오는 중입니다. 잠시 후 다시 눌러 주세요.');
      return;
    }
    if (places.length > 0 && !f.placeId) {
      alert('세부 공연장(홀)을 선택해 주세요.');
      return;
    }
    if (f.endDate < f.startDate) {
      alert('공연 종료일은 시작일과 같거나 뒤여야 합니다.');
      return;
    }
    // 가격 안내 줄 확인 (홀 좌석 등급을 불러왔으면 홀에 없는 등급도 막음)
    const priceError = validatePriceRows(f.priceRows, placeGrades);
    if (priceError) {
      alert(priceError);
      return;
    }

    // 화면 입력값 분리
    const { ageMin, priceRows, posterUrl, ...rest } = f;

    // POSTER는 파일 또는 외부 URL 중 하나만 선택
    if (!editingId && posterFile && posterUrl.trim()) {
      alert('포스터는 파일 업로드와 외부 URL 중 하나만 선택해 주세요.');
      return;
    }

    const payload = {
      ...rest,
      age: toAgeText(ageMin),
      priceGuidance: toPriceGuidance(priceRows),
      ...(!editingId ? { posterUrl: posterUrl.trim() } : {}),
    };

    // ----- 수정 -----
    if (editingId) {
      try {
        setSaving(true);
        const updated = await updateAdminPerformance(editingId, payload);   // ← f 를 payload 로
        setSaving(false);
        setIsCreateOpen(false);
        setDetail(updated);                   // 오른쪽 상세를 바로 새 값으로
        reload();   // 목록도 다시 불러오기 (공연명·상태가 바뀌었을 수 있음)
        alert('공연 정보가 수정되었습니다.');
      } catch (err) {
        alert('수정에 실패했습니다. ' + (firstFieldError(err) ?? errorText(err)));
      } finally {
        setSaving(false);
      }
      return;
    }
    // ----- 신규 공연 등록 -----
    try {
      setSaving(true);

      // 1. 공연 기본 정보 등록
      const newId = await createAdminPerformance(payload);

      // 2. 발급된 공연 ID로 이미지 등록
      const imageFailures = await uploadNewPerformanceImages(newId);

      // 3. 등록 모달 닫기
      setIsCreateOpen(false);

      // 4. 신규 입력값 초기화
      setPosterFile(null);
      setIntroFiles([]);
      setIntroUrl('');

      // 5. 목록 검색 조건 초기화 및 갱신
      setForm(EMPTY_SEARCH);
      update({ ...EMPTY_SEARCH, page: 0 });
      reload();

      // 6. 신규 공연 상세 조회
      await openDetail(newId);

      // 7. 결과 안내
      if (imageFailures.length > 0) {
        alert(
          `공연은 등록되었지만 일부 이미지 등록에 실패했습니다.\n\n` +
          `공연 ID: ${newId}\n\n` +
          imageFailures.join('\n\n') +
          `\n\n공연 수정 화면에서 실패한 이미지를 다시 등록해 주세요.`
        );
      } else {
        alert(
          `공연과 이미지가 등록되었습니다.\n공연 ID: ${newId}\n이어서 회차를 등록해 주세요.`
        );
      }
    } catch (err) {
      alert('공연 등록에 실패했습니다. ' + (firstFieldError(err) ?? errorText(err)));
    } finally {
      setSaving(false);
    }
  };

  // 상세 패널: 취소 안 된 회차 중 아직 시작 안 한 것, 가까운 순
  const upcomingSchedules = (detailSchedules ?? [])
    .filter((s) => s.status !== 'CANCELLED' && new Date(s.startAt) > new Date())
    .sort((a, b) => new Date(a.startAt) - new Date(b.startAt));
  const activeScheduleCount = (detailSchedules ?? []).filter((s) => s.status !== 'CANCELLED').length;

  const createState = previewState(createForm.startDate, createForm.endDate);

  const { content: performances, page: pageInfo } = result;

  return (
    <section className="admin-page">
      <p className="admin-breadcrumb">관리자 › 공연 관리</p>
      <div className="admin-page-header">
        <h1>공연 관리</h1>
        <button type="button" className="admin-btn admin-btn-primary admin-btn-lg" onClick={openCreate}>
          + 공연 등록
        </button>
      </div>

      {/* 검색 */}
      <div className="admin-card">
        <form onSubmit={handleSearch} className="admin-card-body admin-filter">
          <label className="admin-field">
            장르
            <select value={form.genre} onChange={(e) => changeFilter('genre', e.target.value)}>
              {GENRES.map((g) => (
                <option key={g} value={g}>
                  {g === '' ? '전체' : g}
                </option>
              ))}
            </select>
          </label>
          <label className="admin-field">
            상태
            <select value={form.state} onChange={(e) => changeFilter('state', e.target.value)}>
              {STATES.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </select>
          </label>
          <div className="admin-field">
            기간
            <div className="admin-date-range">
              <input
                type="date"
                aria-label="기간 시작일"
                value={form.from}
                max={form.to || undefined}
                onChange={(e) => changeFilter('from', e.target.value)}
              />
              <span>~</span>
              <input
                type="date"
                aria-label="기간 종료일"
                value={form.to}
                min={form.from || undefined}
                onChange={(e) => changeFilter('to', e.target.value)}
              />
            </div>
          </div>
          <label className="admin-field admin-field-grow">
            공연명
            <input
              value={form.q}
              onChange={(e) => setForm({ ...form, q: e.target.value })}
              placeholder="공연명 검색"
            />
          </label>
          <button type="submit" className="admin-btn admin-btn-outline admin-btn-lg">
            조회
          </button>
          <button type="button" className="admin-btn admin-btn-text admin-btn-lg" onClick={handleReset}>
            초기화
          </button>
        </form>
      </div>

      <div className={detail ? 'admin-split' : undefined}>
        {/* 목록 */}
        <div className="admin-card">
          <div className="admin-card-header">
            <h2 className="admin-card-title">총 {pageInfo.totalElements.toLocaleString()}건</h2>
            <span className="admin-card-hint perf-list-hint">
              줄을 누르면 오른쪽에 상세가 표시됩니다. <br/> 좌석 관리는 상세의 [회차 · 좌석] 또는 [회차] 버튼에서 확인 할 수 있습니다.
            </span>
          </div>

          {loading && <p className="admin-empty">불러오는 중...</p>}
          {error && <p className="admin-empty admin-error">{error}</p>}

          {!loading && !error && (
            <div className="admin-table-wrap">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>공연 ID</th>
                    <th>공연명</th>
                    <th>장르</th>
                    <th>공연장</th>
                    <th>기간</th>
                    <th className="text-center">상태</th>
                    <th className="text-center">관리</th>
                  </tr>
                </thead>
                <tbody>
                  {performances.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="admin-empty">공연이 없습니다.</td>
                    </tr>
                  ) : (
                    performances.map((p) => (
                      <tr
                        key={p.performanceId}
                        className={`is-clickable ${detail?.performanceId === p.performanceId ? 'is-selected' : ''}`}
                        onClick={() => openDetail(p.performanceId)}
                        // 키보드로도 열 수 있게 (Tab으로 이동 → Enter)
                        tabIndex={0}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') openDetail(p.performanceId);
                        }}
                      >
                        <td className="nowrap">{p.performanceId}</td>
                        <td>{p.title}</td>
                        <td className="nowrap">{p.genreName ?? '-'}</td>
                        <td>{p.venueName ?? '-'}</td>
                        <td className="nowrap">
                          {p.startDate ?? '?'} ~ {p.endDate ?? '?'}
                        </td>
                        <td className="text-center">
                          <span className={`admin-badge ${STATE_BADGE[toStateCode(p.prfState)] ?? ''}`}>
                            {stateLabel(p.prfState)}
                          </span>
                        </td>
                        <td className="text-center nowrap">
                          {/* 줄 클릭(상세 열기)과 겹치지 않게 이벤트 전달을 막는다 */}
                          <Link
                            className="admin-btn"
                            to={`/admin/performances/${p.performanceId}/schedules`}
                            state={listState}
                            onClick={(e) => e.stopPropagation()}
                          >
                            회차
                          </Link>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          )}

          <AdminPagination page={page} totalPages={pageInfo.totalPages} onChange={setPage} />
        </div>

        {/* 상세 (오른쪽 패널) */}
        {detail && (
          <aside className="admin-side-panel">
            <h2>{detail.title}</h2>
            <p className="admin-side-meta">{detail.performanceId}</p>

            <dl className="admin-dl">
              <dt>장르</dt>
              <dd>{detail.genreName ?? '-'}</dd>
              <dt>공연장</dt>
              <dd>
                {detail.venueName ?? '-'} ({detail.venueId ?? '-'})
                {detail.placeName && <> · {detail.placeName}</>}
              </dd>
              <dt>기간</dt>
              <dd>
                {detail.startDate ?? '?'} ~ {detail.endDate ?? '?'}
              </dd>
              <dt>상태</dt>
              <dd>{stateLabel(detail.prfState)}</dd>
              <dt>관람 시간</dt>
              <dd>{detail.runtime ?? '-'}</dd>
              <dt>관람 연령</dt>
              <dd>{detail.age ?? '-'}</dd>
              <dt>가격</dt>
              <dd>{detail.priceGuidance ?? '-'}</dd>
            </dl>

            {/* 회차 · 좌석 바로가기 (좌석 판매 중지·현황은 회차마다 따로) */}
            <section className="perf-schedule-box" aria-labelledby="perf-schedule-title">
              <div className="perf-schedule-head">
                <h3 id="perf-schedule-title">회차 · 좌석</h3>
                {detailSchedules && detailSchedules.length > 0 && (
                  <Link
                    className="admin-link"
                    to={`/admin/performances/${detail.performanceId}/schedules`}
                    state={listState}
                  >
                    전체 {activeScheduleCount}회차 ›
                  </Link>
                )}
              </div>
              <p className="admin-form-help">좌석 판매 중지·좌석 현황은 회차마다 따로 관리합니다.</p>

              {detailSchedules === null ? (
                <p className="admin-form-help">회차를 불러오는 중...</p>
              ) : detailSchedules.length === 0 ? (
                <p className="admin-form-help">
                  등록된 회차가 없습니다.{' '}
                  <Link to={`/admin/performances/${detail.performanceId}/schedules`} state={listState}>
                    회차 등록하기 ›
                  </Link>
                </p>
              ) : upcomingSchedules.length === 0 ? (
                <p className="admin-form-help">다가오는 회차가 없습니다. (지난 회차는 [전체 회차]에서 볼 수 있습니다)</p>
              ) : (
                <ul className="perf-schedule-list">
                  {upcomingSchedules.slice(0, UPCOMING_LIMIT).map((s) => (
                    <li key={s.scheduleId}>
                      <span className="perf-schedule-time">{formatScheduleTime(s.startAt)}</span>
                      <span className="perf-schedule-seats">
                        {s.totalSeats > 0
                          ? `남은 ${s.availableSeats.toLocaleString()} / ${s.totalSeats.toLocaleString()}`
                          : '좌석 없음'}
                      </span>
                      <Link
                        className="admin-btn"
                        to={`/admin/schedules/${s.scheduleId}/seats`}
                        state={listState}
                        aria-label={`${formatScheduleTime(s.startAt)} 회차 좌석 관리`}
                      >
                        좌석
                      </Link>
                    </li>
                  ))}
                  {upcomingSchedules.length > UPCOMING_LIMIT && (
                    <li className="perf-schedule-more">
                      외 {upcomingSchedules.length - UPCOMING_LIMIT}회차 — [전체 회차]에서 확인
                    </li>
                  )}
                </ul>
              )}
            </section>

            {/* KOPIS 공연은 새벽 동기화가 덮어쓰므로 관리자 등록 공연(TO...)만 수정 */}
            {detail.editable ? (
              <div className="perf-edit-actions">
                <button type="button" className="admin-btn admin-btn-outline" onClick={openEdit} disabled={saving}>
                  공연 정보 수정
                </button>
                <button type="button" className="admin-btn perf-delete-btn" onClick={handleDelete} disabled={saving}>
                  {saving ? '삭제 중...' : '삭제'}
                </button>
              </div>
            ) : (
              <p className="admin-form-help perf-edit-help">KOPIS에서 가져온 공연은 수정할 수 없습니다.</p>
            )}


            <div className="admin-form-actions">
              <button type="button" className="admin-btn" onClick={() => setDetail(null)}>
                닫기
              </button>
              <Link
                className="admin-btn admin-btn-primary"
                to={`/admin/performances/${detail.performanceId}/schedules`}
                state={listState}
              >
                회차 관리
              </Link>
            </div>
          </aside>
        )}
      </div>

       {/* 공연 등록·수정 (모달)
          바깥(어두운 배경)을 눌러도 닫히지 않는다 → [닫기] 버튼으로만 닫힘
          (입력 중에 바깥을 잘못 누르거나, 글자를 드래그하다 바깥에서 마우스를 떼면 입력한 내용이 날아가던 문제) */}
      {isCreateOpen && (
        <div className="admin-modal-backdrop">
          <div
            className="admin-modal admin-modal-lg"
            role="dialog"
            aria-modal="true"
            aria-labelledby="perf-modal-title"
          >
            {/* 제목 + 닫기(✕): 스크롤해도 위에 붙어 있음 */}
            <div className="admin-modal-header">
              <h2 id="perf-modal-title">{editingId ? `공연 수정 (${editingId})` : '공연 등록'}</h2>
              <button
                type="button"
                className="admin-modal-close"
                onClick={closeCreate}
                disabled={saving}
                aria-label="닫기"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleCreate} className="admin-form">
              <label>
                공연명 *
                <input name="title" value={createForm.title} onChange={handleCreateChange} maxLength={200} />
              </label>

              <div className="admin-form-row">
                <label>
                  장르 *
                  <select name="genre" value={createForm.genre} onChange={handleCreateChange}>
                    <option value="" disabled>
                      장르 선택
                    </option>
                    {GENRES.filter((g) => g !== '').map((g) => (
                      <option key={g} value={g}>
                        {g}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  공연장 *
                  <select name="venueId" value={createForm.venueId} onChange={handleCreateChange}>
                    <option value="" disabled>
                      {venues.length === 0 ? '공연장 불러오는 중...' : '공연장 선택'}
                    </option>
                    {venues.map((v) => (
                      <option key={v.venueId} value={v.venueId}>
                        {v.name}
                        {v.area ? ` (${v.area})` : ''}
                      </option>
                    ))}
                  </select>
                </label>
              </div>

              {/* 세부 공연장(홀): 회차를 만들 때 이 홀의 좌석 배치도로 좌석이 생긴다 */}
              {createForm.venueId && (placesLoading || places.length > 0) && (
                <label>
                  세부 공연장(홀) *
                  <select
                    name="placeId"
                    value={createForm.placeId}
                    onChange={handleCreateChange}
                    disabled={placesLoading}
                  >
                    <option value="" disabled>
                      {placesLoading ? '세부 공연장 불러오는 중...' : '세부 공연장 선택'}
                    </option>
                    {places.map((p) => (
                      <option key={p.placeId} value={p.placeId}>
                        {p.name}
                        {p.seatCount > 0 ? ` · 좌석 ${p.seatCount.toLocaleString()}석` : ' · 좌석 정보 없음'}
                      </option>
                    ))}
                  </select>
                </label>
              )}
              {selectedPlace && selectedPlace.seatCount === 0 && (
                <p className="admin-form-help admin-error">
                  이 홀은 좌석 배치도가 없어 회차를 등록해도 좌석이 만들어지지 않습니다 (예매 불가).
                </p>
              )}
              {editingId && (
                <p className="admin-form-help">
                  회차가 등록된 공연은 공연장·세부 공연장을 바꿀 수 없습니다. (회차를 먼저 취소해 주세요)
                </p>
              )}

              <div className="admin-form-row">
                <label>
                  공연 시작일 *
                  <input
                    type="date"
                    name="startDate"
                    value={createForm.startDate}
                    max={createForm.endDate || undefined}
                    onChange={handleCreateChange}
                  />
                </label>
                <label>
                  공연 종료일 *
                  <input
                    type="date"
                    name="endDate"
                    value={createForm.endDate}
                    min={createForm.startDate || undefined}
                    onChange={handleCreateChange}
                  />
                </label>
              </div>
              <p className="admin-form-help">
                상태는 기간으로 자동 정해집니다
                {editingId && ' (회차가 있으면 공연장 변경·회차 밖으로 기간 줄이기는 안 됩니다)'}
                {createState && (
                  <>
                    {' '}→ <span className={`admin-badge ${STATE_BADGE[createState] ?? ''}`}>{STATE_NAME[createState]}</span>
                  </>
                )}
              </p>

              <div className="admin-form-row">
                <label>
                  관람 시간
                  <input
                    name="runtime"
                    value={createForm.runtime}
                    onChange={handleCreateChange}
                    maxLength={50}
                    placeholder="예: 2시간 30분"
                  />
                </label>
                <label>
                  관람 연령 (만 나이, 숫자만 · 0 = 전체 관람가)
                  <input
                    name="ageMin"
                    inputMode="numeric"
                    value={createForm.ageMin}
                    onChange={handleCreateChange}
                    maxLength={2}
                    placeholder="예: 8"
                  />
                  <span className="admin-form-help">
                    {legacy.age
                      ? `기존 값 "${legacy.age}"를 읽을 수 없어 다시 입력해야 합니다.`
                      : `저장될 문구: ${toAgeText(createForm.ageMin) ?? '(없음)'}`}
                  </span>
                </label>
              </div>

              <div className="admin-form-row">
                <label>
                  출연진
                  <input name="cast" value={createForm.cast} onChange={handleCreateChange} maxLength={2000} />
                </label>
                <label>
                  제작사
                  <input name="producer" value={createForm.producer} onChange={handleCreateChange} maxLength={200} />
                </label>
              </div>

              {/* 가격 안내: 홀을 고르면 그 홀의 좌석 등급에서 고름 (저장할 때 "VIP석 150,000원, ..." 글자로 바뀜) */}
              <PerformancePriceFields
                rows={createForm.priceRows}
                onChange={(priceRows) => setCreateForm((prev) => ({ ...prev, priceRows }))}
                unreadableText={legacy.price}
                gradeOptions={placeGrades}
                gradesLoading={gradesLoading}
              />

              <label>
                공연 시간 안내
                <input
                  name="timeGuidance"
                  value={createForm.timeGuidance}
                  onChange={handleCreateChange}
                  maxLength={1000}
                  placeholder="예: 화~금 19:30, 토·일 14:00"
                />
              </label>
              {/* 기존 공연 수정일 때만 이미지 관리 표시 */}
              {editingId && detail && (
                <>
                  <div className="admin-modal-section-divider" />

                  <h3 className="admin-section-title">
                    공연 이미지 관리
                  </h3>

                  <PerformanceImageManage
                    detail={detail}
                    onRefresh={refreshDetail}
                  />
                </>
              )}
              {/* 신규 공연 등록 이미지 */}
              {!editingId && (
                <>
                  <div className="admin-modal-section-divider" />

                  <h3 className="admin-section-title">공연 이미지 등록</h3>

                  {/* POSTER */}
                  <section className="perf-image-section">
                    <h4>포스터 이미지 (POSTER)</h4>

                    <label className="admin-field">
                      포스터 파일 업로드
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/gif,image/webp"
                        onChange={(e) => {
                          const file = e.target.files?.[0] ?? null;
                          setPosterFile(file);

                          if (file) {
                            setCreateForm((prev) => ({
                              ...prev,
                              posterUrl: '',
                            }));
                          }
                        }}
                        disabled={saving}
                      />
                    </label>

                    {posterFile && posterPreviewUrl && (
                      <div style={{ marginTop: '12px' }}>
                        <p className="admin-form-help">
                          선택한 파일: {posterFile.name}
                        </p>

                        <div
                          style={{
                            display: 'inline-block',
                            padding: '8px',
                            border: '1px solid #ddd',
                            borderRadius: '8px',
                            background: '#fff',
                          }}
                        >
                          <img
                            src={posterPreviewUrl}
                            alt="포스터 미리보기"
                            style={{
                              display: 'block',
                              width: '160px',
                              maxHeight: '230px',
                              objectFit: 'contain',
                            }}
                          />
                        </div>
                      </div>
                    )}

                    <label className="admin-field">
                      포스터 외부 URL
                      <input
                        type="url"
                        name="posterUrl"
                        value={createForm.posterUrl}
                        onChange={handleCreateChange}
                        maxLength={1000}
                        placeholder="https://..."
                        disabled={saving || !!posterFile}
                      />
                    </label>

                    <p className="admin-form-help">
                      파일 업로드 또는 외부 URL 중 하나를 선택해 주세요.
                    </p>
                  </section>

                  {/* INTRO */}
                  <section className="perf-image-section">
                    <h4>공연 개요 이미지 (INTRO)</h4>

                    <label className="admin-field">
                      개요 이미지 파일 추가 (여러 장 선택 가능)
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/gif,image/webp"
                        multiple
                        onChange={(e) => setIntroFiles(Array.from(e.target.files ?? []))}
                        disabled={saving}
                      />
                    </label>

                    {introPreviewUrls.length > 0 && (
                      <div
                        style={{
                          display: 'flex',
                          flexWrap: 'wrap',
                          gap: '12px',
                          marginTop: '12px',
                        }}
                      >
                        {introPreviewUrls.map(({ file, url }, index) => (
                          <div
                            key={`${file.name}-${index}`}
                            style={{
                              width: '150px',
                              padding: '8px',
                              border: '1px solid #ddd',
                              borderRadius: '8px',
                              background: '#fff',
                            }}
                          >
                            <img
                              src={url}
                              alt={`공연 개요 이미지 ${index + 1}`}
                              style={{
                                display: 'block',
                                width: '100%',
                                height: '150px',
                                objectFit: 'contain',
                              }}
                            />

                            <p
                              className="admin-form-help"
                              style={{
                                marginTop: '8px',
                                overflowWrap: 'anywhere',
                              }}
                            >
                              {index + 1}. {file.name}
                            </p>
                          </div>
                        ))}
                      </div>
                    )}

                    <label className="admin-field">
                      개요 이미지 외부 URL
                      <input
                        type="url"
                        value={introUrl}
                        onChange={(e) => setIntroUrl(e.target.value)}
                        maxLength={1000}
                        placeholder="https://..."
                        disabled={saving}
                      />
                    </label>

                    <p className="admin-form-help">
                      INTRO는 파일과 외부 URL을 함께 등록할 수 있습니다.
                    </p>
                  </section>
                </>
              )}

              <div className="admin-form-actions">
                <button type="button" className="admin-btn" onClick={closeCreate} disabled={saving}>
                  취소
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={saving}>
                  {saving ? '저장 중...' : editingId ? '수정' : '등록'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
}