
import { useCallback, useEffect, useState } from 'react';
import {
    getAdminEvents,
    getAdminEvent,
    createAdminEvent,
    updateAdminEvent,
} from '../../services/adminService';
import './EventManage.css';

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

    return (
        <div className="event-manage">
            <div className="event-page-header">
                <div>
                    <h1>이벤트 관리</h1>
                    <p>이벤트를 등록하고 운영 정보를 관리할 수 있습니다.</p>
                </div>

                <button
                    type="button"
                    className="event-primary-btn"
                    onClick={openCreateForm}
                >
                    + 이벤트 등록
                </button>
            </div>

            {error && (
                <div className="event-error-message" role="alert">
                    {error}
                </div>
            )}

            {isFormOpen && (
                <section className="event-form-section">
                    <div className="event-section-header">
                        <h2>{isEditing ? '이벤트 수정' : '신규 이벤트 등록'}</h2>

                        <button
                            type="button"
                            className="event-close-btn"
                            onClick={resetForm}
                            disabled={saving}
                        >
                            닫기
                        </button>
                    </div>

                    <form onSubmit={handleSubmit}>
                        <div className="event-form-grid">
                            <div className="event-field event-field-full">
                                <label htmlFor="event-title">이벤트 제목 *</label>
                                <input
                                    id="event-title"
                                    name="title"
                                    value={form.title}
                                    onChange={handleChange}
                                    maxLength={200}
                                    required
                                />
                            </div>

                            <div className="event-field event-field-full">
                                <label htmlFor="event-description">이벤트 설명</label>
                                <textarea
                                    id="event-description"
                                    name="description"
                                    value={form.description}
                                    onChange={handleChange}
                                    rows={4}
                                />
                            </div>

                            <div className="event-field event-field-full">
                                <label htmlFor="event-image-url">이미지 URL</label>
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

                            <div className="event-field">
                                <label htmlFor="event-start-at">시작 일시 *</label>
                                <input
                                    id="event-start-at"
                                    name="startAt"
                                    type="datetime-local"
                                    value={form.startAt}
                                    onChange={handleChange}
                                    required
                                />
                            </div>

                            <div className="event-field">
                                <label htmlFor="event-end-at">종료 일시 *</label>
                                <input
                                    id="event-end-at"
                                    name="endAt"
                                    type="datetime-local"
                                    value={form.endAt}
                                    onChange={handleChange}
                                    required
                                />
                            </div>

                            <div className="event-field">
                                <label htmlFor="event-status">이벤트 상태 *</label>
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
                        </div>

                        <div className="event-form-actions">
                            <button
                                type="button"
                                className="event-secondary-btn"
                                onClick={resetForm}
                                disabled={saving}
                            >
                                취소
                            </button>

                            <button
                                type="submit"
                                className="event-primary-btn"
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
                </section>
            )}

            <section className="event-list-section">
                <div className="event-section-header">
                    <div>
                        <h2>이벤트 목록</h2>
                        <span className="event-count">
                            총 {events.length}개
                        </span>
                    </div>

                    <button
                        type="button"
                        className="event-secondary-btn"
                        onClick={loadEvents}
                        disabled={loading}
                    >
                        새로고침
                    </button>
                </div>

                {loading ? (
                    <div className="event-empty">
                        이벤트 목록을 불러오는 중입니다.
                    </div>
                ) : events.length === 0 ? (
                    <div className="event-empty">
                        등록된 이벤트가 없습니다.
                    </div>
                ) : (
                    <div className="event-table-wrapper">
                        <table className="event-table">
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
                                {events.map((item) => (
                                    <tr key={item.eventId}>
                                        <td>
                                            <div className="event-name">
                                                {item.title}
                                            </div>
                                            <div className="event-subtext">
                                                이벤트 ID: {item.eventId}
                                            </div>
                                            {item.description && (
                                                <div className="event-description">
                                                    {item.description}
                                                </div>
                                            )}
                                        </td>

                                        <td>
                                            <div>{formatDate(item.startAt)}</div>
                                            <div className="event-subtext">
                                                ~ {formatDate(item.endAt)}
                                            </div>
                                        </td>

                                        <td>
                                            <span className={`event-status event-status-${item.status?.toLowerCase()}`}>
                                                {STATUS_LABEL[item.status] || item.status || '-'}
                                            </span>
                                        </td>

                                        <td>{formatDate(item.createdAt)}</td>

                                        <td>
                                            <button
                                                type="button"
                                                className="event-small-btn"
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
