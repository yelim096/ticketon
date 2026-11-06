import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import {
    getAdminEvents,
    getAdminEvent,
    createAdminEvent,
    updateAdminEvent,
    uploadAdminEventImage,
    deleteAdminEventImage,
} from '../../services/adminService';
import { useNavigate } from 'react-router-dom'; 

const INITIAL_FORM = {
    title: '',
    description: '',
    imageUrl: '',
    startAt: '',
    endAt: '',
    status: 'UPCOMING',
};
// 목록에서 긴 설명은 앞부분만 보여 준다 (전체는 마우스를 올리면 보임)
const DESCRIPTION_PREVIEW = 30;
const previewText = (text) =>
    text.length > DESCRIPTION_PREVIEW ? `${text.slice(0, DESCRIPTION_PREVIEW)}...` : text;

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

// 컴포넌트 밖 (STATUS_LABEL 아래)
// 운영 기간으로 상태 미리보기 (백엔드 calculateStatus 와 같은 기준)
const previewStatus = (startAt, endAt) => {
    if (!startAt || !endAt) return '기간을 입력하면 자동으로 정해집니다';
    const now = new Date();
    if (now < new Date(startAt)) return STATUS_LABEL.UPCOMING;
    if (now > new Date(endAt)) return STATUS_LABEL.ENDED;
    return STATUS_LABEL.ONGOING;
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
        key: 'all',
        label: '전체',
        range: () => null,
    },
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

// presetSearch: '전체'면 기간 조건 없음
const presetSearch = (key) => {
    const preset = PRESETS.find((item) => item.key === key);
    const range = preset.range(new Date());

    if (!range) {
        return { from: '', to: '' };
    }

    return {
        from: toDateText(range.from),
        to: toDateText(range.to),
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
    const navigate = useNavigate();
    const [events, setEvents] = useState([]);
    const [loading, setLoading] = useState(true);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState('');

    const [isFormOpen, setIsFormOpen] = useState(false);
    const [editingEventId, setEditingEventId] = useState(null);
    const [form, setForm] = useState(INITIAL_FORM);

    // 이미지 파일 업로드 및 미리보기 상태
    const [imageFile, setImageFile] = useState(null);
    const [imagePreview, setImagePreview] = useState('');
    const imageFileInputRef = useRef(null);

    // 검색 조건
    const [datePreset, setDatePreset] = useState('all');
    const [dateSearch, setDateSearch] = useState(() => presetSearch('all'));
    const [statusFilter, setStatusFilter] = useState('ALL');

    const isEditing = editingEventId !== null;

    // 선택한 이미지 파일을 브라우저에서 미리보기로 표시한다.
    // 파일이 바뀌거나 컴포넌트가 사라지면 이전 미리보기 URL을 해제한다.
    useEffect(() => {
        if (!imageFile) {
            setImagePreview('');
            return;
        }

        const previewUrl = URL.createObjectURL(imageFile);
        setImagePreview(previewUrl);

        return () => {
            URL.revokeObjectURL(previewUrl);
        };
    }, [imageFile]);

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
        setDatePreset('all');
        setDateSearch(presetSearch('all'));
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

    // 외부 이미지 URL을 입력하면 선택된 파일 업로드는 취소한다.
    const handleImageUrlChange = (event) => {
        const { value } = event.target;

        setImageFile(null);

        if (imageFileInputRef.current) {
            imageFileInputRef.current.value = '';
        }

        setForm((prev) => ({
            ...prev,
            imageUrl: value,
        }));
    };

    // 이미지 파일 선택 시 형식과 크기를 프론트에서 먼저 확인한다.
    // 실제 파일 형식 검증은 백엔드에서도 수행해야 한다.
    const handleImageFileChange = (event) => {
        const file = event.target.files?.[0];

        if (!file) return;

        const allowedExtensions = ['jpg', 'jpeg', 'png', 'gif', 'webp'];
        const extension = file.name.split('.').pop()?.toLowerCase();

        const allowedMimeTypes = [
            'image/jpeg',
            'image/png',
            'image/gif',
            'image/webp',
        ];

        if (
            !allowedExtensions.includes(extension) ||
            (file.type && !allowedMimeTypes.includes(file.type))
        ) {
            setError('JPG, PNG, GIF, WEBP 형식의 이미지만 등록할 수 있습니다.');
            event.target.value = '';
            return;
        }

        if (file.size > 10 * 1024 * 1024) {
            setError('이미지는 10MB 이하로 등록해 주세요.');
            event.target.value = '';
            return;
        }

        setError('');
        setImageFile(file);
    };

    const resetForm = () => {
        setForm(INITIAL_FORM);
        setEditingEventId(null);
        setImageFile(null);
        setImagePreview('');
        setIsFormOpen(false);
        setError('');

        if (imageFileInputRef.current) {
            imageFileInputRef.current.value = '';
        }
    };

    const openCreateForm = () => {
        setForm(INITIAL_FORM);
        setEditingEventId(null);
        setImageFile(null);
        setImagePreview('');
        setError('');

        if (imageFileInputRef.current) {
            imageFileInputRef.current.value = '';
        }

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
        setImageFile(null);
        setImagePreview('');

        if (imageFileInputRef.current) {
            imageFileInputRef.current.value = '';
        }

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

        setSaving(true);
        setError('');

        let uploadedImageUrl = null;
        let eventSaved = false;

        try {
          let created = null;
            // 파일을 선택한 경우 먼저 서버에 업로드한다.
            // 업로드 응답의 경로를 기존 Event.image_url에 저장한다.
            let imageUrl = form.imageUrl.trim();

            if (imageFile) {
                uploadedImageUrl = await uploadAdminEventImage(imageFile);
                imageUrl = uploadedImageUrl;
            }

            const payload = {
                title: form.title.trim(),
                description: form.description.trim(),
                imageUrl,
                startAt: form.startAt,
                endAt: form.endAt,
                status: form.status,
            };

            if (isEditing) {
                await updateAdminEvent(editingEventId, payload);
            } else {
                created = await createAdminEvent(payload);
            }

            eventSaved = true;

            resetForm();

            // 새 이벤트를 등록하면 바로 쿠폰 만들기로 이어 간다
            // (쿠폰 관리에서 이벤트 선택·기간이 미리 채워진 등록 폼이 열림)
            if (created?.eventId
                && window.confirm('이벤트가 등록되었습니다.\n이 이벤트의 쿠폰을 바로 만들까요?')) {
                navigate(`/admin/coupons?eventId=${created.eventId}`);
                return;
            }

            await loadEvents();
        } catch (err) {
            // 업로드는 성공했지만 이벤트 저장이 실패한 경우에만
            // 서버에 저장된 미사용 이미지의 정리를 요청한다.
            // 백엔드에서도 DB 참조 여부를 확인한 뒤 삭제해야 한다.
            if (uploadedImageUrl && !eventSaved) {
                try {
                    await deleteAdminEventImage(uploadedImageUrl);
                } catch (deleteError) {
                    console.error('업로드 이미지 정리 실패:', deleteError);
                }
            }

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
                                    외부 이미지 URL
                                </label>
                                <input
                                    id="event-image-url"
                                    name="imageUrl"
                                    type="text"
                                    value={form.imageUrl}
                                    onChange={handleImageUrlChange}
                                    maxLength={500}
                                    placeholder="https://example.com/image.jpg"
                                />
                                <small>
                                    외부 이미지 주소를 입력하거나 아래에서 이미지 파일을 선택할 수 있습니다.
                                    파일을 선택하면 업로드한 이미지가 우선 적용됩니다.
                                </small>
                            </div>

                            <div className="admin-field">
                                <label htmlFor="event-image-file">
                                    이미지 파일 업로드
                                </label>
                                <input
                                    ref={imageFileInputRef}
                                    id="event-image-file"
                                    type="file"
                                    accept="image/jpeg,image/png,image/gif,image/webp"
                                    onChange={handleImageFileChange}
                                />
                                <small>
                                    JPG, PNG, GIF, WEBP 형식 / 최대 10MB
                                </small>

                                {imageFile && (
                                    <div style={{ marginTop: '8px' }}>
                                        <div className="cell-sub">
                                            선택 파일: {imageFile.name}
                                        </div>
                                        <button
                                            type="button"
                                            className="admin-btn admin-btn-outline"
                                            onClick={() => {
                                                setImageFile(null);
                                                setImagePreview('');

                                                if (imageFileInputRef.current) {
                                                    imageFileInputRef.current.value = '';
                                                }
                                            }}
                                            disabled={saving}
                                        >
                                            선택 파일 취소
                                        </button>
                                    </div>
                                )}

                                {(imagePreview || form.imageUrl) && (
                                    <div style={{ marginTop: '12px' }}>
                                        <img
                                            src={imagePreview || form.imageUrl}
                                            alt="이벤트 이미지 미리보기"
                                            style={{
                                                display: 'block',
                                                maxWidth: '240px',
                                                maxHeight: '300px',
                                                objectFit: 'contain',
                                                border: '1px solid #ddd',
                                                borderRadius: '8px',
                                            }}
                                            onError={(event) => {
                                                event.currentTarget.style.display = 'none';
                                            }}
                                        />
                                    </div>
                                )}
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

                            {/* 상태는 운영 기간으로 자동 계산 (백엔드가 저장할 때 다시 계산하므로 선택칸 대신 표시만) */}
                            <div className="admin-field">
                                <label htmlFor="event-status">이벤트 상태</label>
                                <input
                                    id="event-status"
                                    value={previewStatus(form.startAt, form.endAt)}
                                    readOnly
                                />
                                <span className="admin-form-help">운영 기간에 따라 자동으로 정해집니다.</span>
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
                                    <th className="text-left">운영 기간</th>
                                    <th className="text-center">상태</th>
                                    <th className="text-center">등록일</th>
                                    <th className="text-center">관리</th>
                                </tr>
                            </thead>

                            <tbody>
                                {filteredEvents.map((item) => (
                                     <tr
                                        key={item.eventId}
                                        className={`is-clickable ${editingEventId === item.eventId ? 'is-selected' : ''}`}
                                        onClick={() => openEditForm(item.eventId)}
                                        tabIndex={0}
                                        onKeyDown={(e) => {
                                            if (e.key === 'Enter' && e.target === e.currentTarget) openEditForm(item.eventId);
                                        }}
                                    >
                                        <td>
                                            <strong>{item.title}</strong>
                                            <div className="cell-sub">
                                                이벤트 ID: {item.eventId}
                                            </div>

                                            {item.description && (
                                                <div className="cell-sub" title={item.description}>
                                                    {previewText(item.description)}
                                                </div>
                                            )}
                                        </td>

                                        <td className="nowrap">
                                            <div>{formatDate(item.startAt)}</div>
                                            <div className="cell-sub">
                                                ~ {formatDate(item.endAt)}
                                            </div>
                                        </td>

                                        <td className="nowrap text-center">
                                            <span className={`admin-badge ${getStatusClass(item.status)}`}>
                                                {STATUS_LABEL[item.status] || item.status || '-'}
                                            </span>
                                        </td>

                                        <td className="nowrap text-center">
                                            {formatDate(item.createdAt)}
                                        </td>

                                         <td className="nowrap text-center" onClick={(e) => e.stopPropagation()}>
                                            <button
                                                type="button"
                                                className="admin-btn"
                                                onClick={() => openEditForm(item.eventId)}
                                            >
                                                수정
                                            </button>
                                            {/* 쿠폰이 없으면 등록 폼, 이미 있으면 그 쿠폰 수정 폼이 열린다 */}
                                            <button
                                                type="button"
                                                className="admin-btn"
                                                onClick={() => navigate(`/admin/coupons?eventId=${item.eventId}`)}
                                            >
                                                쿠폰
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
