
import { useCallback, useEffect, useMemo, useState } from 'react';
import {
    getAdminEvents,
    getAdminEvent,
    createAdminEvent,
    updateAdminEvent,
} from '../../services/adminService';

const INITIAL_FORM = {
    title: '',
    description: '',
    imageUrl: '',
    startAt: '',
    endAt: '',
    status: 'UPCOMING',
};

const STATUS_OPTIONS = [
    { value: 'UPCOMING', label: '진행 예정' },
    { value: 'ONGOING', label: '진행 중' },
    { value: 'ENDED', label: '종료' },
];

const STATUS_LABEL = {
    UPCOMING: '진행 예정',
    ONGOING: '진행 중',
    ENDED: '종료',
};

// 날짜를 YYYY-MM-DD 형식으로 변환
const toDateText = (date) => {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');

    return `${year}-${month}-${day}`;
};

// 날짜에 일수 더하기
const addDays = (date, days) => (
    new Date(date.getFullYear(), date.getMonth(), date.getDate() + days)
);

// 빠른 기간 선택
const PRESETS = [
    {
        key: '7d',
        label: '최근 7일',
        range: (today) => ({
            from: addDays(today, -6),
            to: today,
        }),
    },
    {
        key: '30d',
        label: '최근 30일',
        range: (today) => ({
            from: addDays(today, -29),
            to: today,
        }),
    },
    {
        key: 'month',
        label: '이번 달',
        range: (today) => ({
            from: new Date(today.getFullYear(), today.getMonth(), 1),
            to: today,
        }),
    },
    {
        key: '12m',
        label: '최근 12개월',
        range: (today) => ({
            from: new Date(today.getFullYear(), today.getMonth() - 11, 1),
            to: today,
        }),
    },
];

// 빠른 기간 선택값 생성
const presetSearch = (key) => {
    const preset = PRESETS.find((item) => item.key === key);
    const { from, to } = preset.range(new Date());

    return {
        from: toDateText(from),
        to: toDateText(to),
    };
};

const formatDate = (value) => {
    if (!value) return '-';
    return String(value).replace('T', ' ').slice(0, 16);
};

const toDateTimeLocal = (value) => {
    if (!value) return '';
    return String(value).slice(0, 16);
};

const getErrorMessage = (error) => (
    error?.response?.data?.message ||
    error?.message ||
    '요청 처리 중 오류가 발생했습니다.'
);

function EventManage() {
    const [events, setEvents] = useState([]);
    const [loading, setLoading] = useState(true);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState('');

    const [isFormOpen, setIsFormOpen] = useState(false);
    const [editingEventId, setEditingEventId] = useState(null);
    const [form, setForm] = useState(INITIAL_FORM);

    // 검색 조건
    const [datePreset, setDatePreset] = useState('7d');
    const [dateSearch, setDateSearch] = useState(() => presetSearch('7d'));
    const [statusFilter, setStatusFilter] = useState('ALL');

    const isEditing = editingEventId !== null;

    const loadEvents = useCallback(async () => {
        setLoading(true);
        setError('');

        try {
            const result = await getAdminEvents();
            setEvents(Array.isArray(result) ? result : []);
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        loadEvents();
    }, [loadEvents]);

    // 빠른 기간 선택
    const chooseDatePreset = (key) => {
        setDatePreset(key);
        setDateSearch(presetSearch(key));
    };

    // 직접 날짜 선택
    const changeDateSearch = (name, value) => {
        setDatePreset('');

        setDateSearch((prev) => ({
            ...prev,
            [name]: value,
        }));
    };

    // 검색 조건 초기화
    const resetSearch = () => {
        setDatePreset('7d');
        setDateSearch(presetSearch('7d'));
        setStatusFilter('ALL');
    };

    // 기간 및 상태 필터링
    const filteredEvents = useMemo(() => {
        return events.filter((item) => {
            // 이벤트 시작일 기준 검색
            const eventStartDate = item.startAt
                ? String(item.startAt).slice(0, 10)
                : '';

            if (dateSearch.from && (!eventStartDate || eventStartDate < dateSearch.from)) {
                return false;
            }

            if (dateSearch.to && (!eventStartDate || eventStartDate > dateSearch.to)) {
                return false;
            }

            // 이벤트 상태 검색
            if (statusFilter !== 'ALL' && item.status !== statusFilter) {
                return false;
            }

            return true;
        });
    }, [events, dateSearch, statusFilter]);

    const handleChange = (event) => {
        const { name, value } = event.target;

        setForm((prev) => ({
            ...prev,
            [name]: value,
        }));
    };

    const resetForm = () => {
        setForm(INITIAL_FORM);
        setEditingEventId(null);
        setIsFormOpen(false);
        setError('');
    };

    const openCreateForm = () => {
        setForm(INITIAL_FORM);
        setEditingEventId(null);
        setError('');
        setIsFormOpen(true);
    };

    const openEditForm = async (eventId) => {
    setError('');

    try {
        const event = await getAdminEvent(eventId);

        if (!event) {
            setError('이벤트 정보를 찾을 수 없습니다.');
            return;
        }

        setEditingEventId(event.eventId);

        setForm({
            title: event.title ?? '',
            description: event.description ?? '',
            imageUrl: event.imageUrl ?? '',
            startAt: toDateTimeLocal(event.startAt),
            endAt: toDateTimeLocal(event.endAt),
            status: event.status ?? 'UPCOMING',
        });

        setIsFormOpen(true);

        // 브라우저 최상단으로 부드럽게 이동
        window.scrollTo({
            top: 0,
            behavior: 'smooth',
        });
    } catch (err) {
        setError(getErrorMessage(err));
    }
};

    const validateForm = () => {
        if (!form.title.trim()) {
            return '이벤트 제목을 입력해 주세요.';
        }

        if (form.title.trim().length > 200) {
            return '이벤트 제목은 200자 이내로 입력해 주세요.';
        }

        if (form.imageUrl.length > 500) {
            return '이미지 URL은 500자 이내로 입력해 주세요.';
        }

        if (!form.startAt || !form.endAt) {
            return '이벤트 시작 및 종료 일시를 입력해 주세요.';
        }

        if (new Date(form.startAt) >= new Date(form.endAt)) {
            return '이벤트 종료 일시는 시작 일시보다 늦어야 합니다.';
        }

        if (!STATUS_OPTIONS.some((option) => option.value === form.status)) {
            return '이벤트 상태를 선택해 주세요.';
        }

        return '';
    };

    const handleSubmit = async (event) => {
        event.preventDefault();

        const validationMessage = validateForm();

        if (validationMessage) {
            setError(validationMessage);
            return;
        }

        const payload = {
            title: form.title.trim(),
            description: form.description.trim(),
            imageUrl: form.imageUrl.trim(),
            startAt: form.startAt,
            endAt: form.endAt,
            status: form.status,
        };

        setSaving(true);
        setError('');

        try {
            if (isEditing) {
                await updateAdminEvent(editingEventId, payload);
            } else {
                await createAdminEvent(payload);
            }

            resetForm();
            await loadEvents();
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setSaving(false);
        }
    };

    const getStatusClass = (status) => {
        switch (status) {
            case 'ONGOING':
                return 'status-waiting';
            case 'ENDED':
                return 'badge-hidden';
            default:
                return '';
        }
    };

    return (
        <div className="admin-page">
            <div className="admin-page-header">
                <div>
                    <p className="admin-breadcrumb">관리자 › 이벤트 관리</p>
                    <h1>이벤트 관리</h1>
                    <p className="admin-card-hint">
                        이벤트를 등록하고 운영 정보를 관리할 수 있습니다.
                    </p>
                </div>

                <button
                    type="button"
                    className="admin-btn admin-btn-primary admin-btn-lg"
                    onClick={openCreateForm}
                >
                    + 이벤트 등록
                </button>
            </div>

            {error && (
                <div className="admin-message admin-error" role="alert">
                    {error}
                </div>
            )}

            {/* 이벤트 등록 및 수정 */}
            {isFormOpen && (
                <section className="admin-card">
                    <div className="admin-card-header">
                        <h2 className="admin-card-title">
                            {isEditing ? '이벤트 수정' : '신규 이벤트 등록'}
                        </h2>

                        <button
                            type="button"
                            className="admin-btn admin-btn-text"
                            onClick={resetForm}
                            disabled={saving}
                        >
                            닫기
                        </button>
                    </div>

                    <div className="admin-card-body">
                        <form className="admin-form" onSubmit={handleSubmit}>
                            <div className="admin-field">
                                <label htmlFor="event-title">
                                    이벤트 제목 *
                                </label>
                                <input
                                    id="event-title"
                                    name="title"
                                    value={form.title}
                                    onChange={handleChange}
                                    maxLength={200}
                                    required
                                />
                            </div>

                            <div className="admin-field">
                                <label htmlFor="event-description">
                                    이벤트 설명
                                </label>
                                <textarea
                                    id="event-description"
                                    name="description"
                                    value={form.description}
                                    onChange={handleChange}
                                    rows={4}
                                />
                            </div>

                            <div className="admin-field">
                                <label htmlFor="event-image-url">
                                    이미지 URL
                                </label>
                                <input
                                    id="event-image-url"
                                    name="imageUrl"
                                    type="url"
                                    value={form.imageUrl}
                                    onChange={handleChange}
                                    maxLength={500}
                                    placeholder="https://example.com/image.jpg"
                                />
                            </div>

                            <div className="admin-form-row">
                                <div className="admin-field">
                                    <label htmlFor="event-start-at">
                                        시작 일시 *
                                    </label>
                                    <input
                                        id="event-start-at"
                                        name="startAt"
                                        type="datetime-local"
                                        value={form.startAt}
                                        onChange={handleChange}
                                        required
                                    />
                                </div>

                                <div className="admin-field">
                                    <label htmlFor="event-end-at">
                                        종료 일시 *
                                    </label>
                                    <input
                                        id="event-end-at"
                                        name="endAt"
                                        type="datetime-local"
                                        value={form.endAt}
                                        onChange={handleChange}
                                        required
                                    />
                                </div>
                            </div>

                            <div className="admin-field">
                                <label htmlFor="event-status">
                                    이벤트 상태 *
                                </label>
                                <select
                                    id="event-status"
                                    name="status"
                                    value={form.status}
                                    onChange={handleChange}
                                    required
                                >
                                    {STATUS_OPTIONS.map((option) => (
                                        <option
                                            key={option.value}
                                            value={option.value}
                                        >
                                            {option.label}
                                        </option>
                                    ))}
                                </select>
                            </div>

                            <div className="admin-form-actions">
                                <button
                                    type="button"
                                    className="admin-btn admin-btn-outline"
                                    onClick={resetForm}
                                    disabled={saving}
                                >
                                    취소
                                </button>

                                <button
                                    type="submit"
                                    className="admin-btn admin-btn-primary"
                                    disabled={saving}
                                >
                                    {saving
                                        ? '저장 중...'
                                        : isEditing
                                            ? '수정 저장'
                                            : '이벤트 등록'}
                                </button>
                            </div>
                        </form>
                    </div>
                </section>
            )}

            {/* 이벤트 검색 */}
            <section className="admin-card">
                <div className="admin-card-body admin-filter">
                    <div className="admin-field">
                        빠른 기간 선택

                        <div
                            className="admin-tabs admin-sales-presets"
                            role="tablist"
                            aria-label="이벤트 시작일 빠른 검색"
                        >
                            {PRESETS.map((preset) => (
                                <button
                                    key={preset.key}
                                    type="button"
                                    role="tab"
                                    className="admin-tab"
                                    aria-selected={datePreset === preset.key}
                                    onClick={() => chooseDatePreset(preset.key)}
                                >
                                    {preset.label}
                                </button>
                            ))}
                        </div>
                    </div>

                    <div className="admin-field">
                        이벤트 시작일

                        <div className="admin-date-range">
                            <input
                                type="date"
                                aria-label="이벤트 시작일 검색 시작"
                                value={dateSearch.from}
                                max={dateSearch.to || undefined}
                                onChange={(e) => changeDateSearch('from', e.target.value)}
                            />

                            <span>~</span>

                            <input
                                type="date"
                                aria-label="이벤트 시작일 검색 종료"
                                value={dateSearch.to}
                                min={dateSearch.from || undefined}
                                onChange={(e) => changeDateSearch('to', e.target.value)}
                            />
                        </div>
                    </div>

                    <label className="admin-field">
                        이벤트 상태

                        <select
                            value={statusFilter}
                            onChange={(e) => setStatusFilter(e.target.value)}
                        >
                            <option value="ALL">전체</option>
                            {STATUS_OPTIONS.map((option) => (
                                <option key={option.value} value={option.value}>
                                    {option.label}
                                </option>
                            ))}
                        </select>
                    </label>

                    <div className="admin-field">
                        <span> </span>
                        <button
                            type="button"
                            className="admin-btn admin-btn-outline"
                            onClick={resetSearch}
                        >
                            검색 조건 초기화
                        </button>
                    </div>
                </div>
            </section>

            {/* 이벤트 목록 */}
            <section className="admin-card">
                <div className="admin-card-header">
                    <h2 className="admin-card-title">
                        이벤트 목록
                        <small>
                            검색 결과 {filteredEvents.length}개 / 전체 {events.length}개
                        </small>
                    </h2>

                    <button
                        type="button"
                        className="admin-btn admin-btn-outline"
                        onClick={loadEvents}
                        disabled={loading}
                    >
                        새로고침
                    </button>
                </div>

                {loading ? (
                    <div className="admin-empty">
                        이벤트 목록을 불러오는 중입니다.
                    </div>
                ) : filteredEvents.length === 0 ? (
                    <div className="admin-empty">
                        검색 조건에 해당하는 이벤트가 없습니다.
                    </div>
                ) : (
                    <div className="admin-table-wrap">
                        <table className="admin-table">
                            <thead>
                                <tr>
                                    <th>이벤트 정보</th>
                                    <th>운영 기간</th>
                                    <th>상태</th>
                                    <th>등록일</th>
                                    <th>관리</th>
                                </tr>
                            </thead>

                            <tbody>
                                {filteredEvents.map((item) => (
                                    <tr key={item.eventId}>
                                        <td>
                                            <strong>{item.title}</strong>
                                            <div className="cell-sub">
                                                이벤트 ID: {item.eventId}
                                            </div>

                                            {item.description && (
                                                <div className="cell-sub">
                                                    {item.description}
                                                </div>
                                            )}
                                        </td>

                                        <td className="nowrap">
                                            <div>{formatDate(item.startAt)}</div>
                                            <div className="cell-sub">
                                                ~ {formatDate(item.endAt)}
                                            </div>
                                        </td>

                                        <td>
                                            <span className={`admin-badge ${getStatusClass(item.status)}`}>
                                                {STATUS_LABEL[item.status] || item.status || '-'}
                                            </span>
                                        </td>

                                        <td className="nowrap">
                                            {formatDate(item.createdAt)}
                                        </td>

                                        <td>
                                            <button
                                                type="button"
                                                className="admin-btn"
                                                onClick={() => openEditForm(item.eventId)}
                                            >
                                                수정
                                            </button>
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>
        </div>
    );
}

export default EventManage;
