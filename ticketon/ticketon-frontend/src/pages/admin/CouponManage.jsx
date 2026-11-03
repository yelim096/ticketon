import { useCallback, useEffect, useState } from 'react';
import {
    getAdminCoupons,
    getAdminCoupon,
    createAdminCoupon,
    updateAdminCoupon,
    deactivateAdminCoupon,
} from '../../services/adminService';
import './CouponManage.css';
import { getMemberEvents } from '../../services/eventService';

const INITIAL_FORM = {
    eventId: '',
    name: '',
    description: '',
    discountType: 'FIXED',
    discountValue: '',
    minOrderAmount: '0',
    maxDiscountAmount: '',
    validFrom: '',
    validUntil: '',
    totalQuantity: '',
};

const STATUS_LABEL = {
    ACTIVE: '활성',
    INACTIVE: '비활성',
    EXPIRED: '기간 만료',
    EXHAUSTED: '수량 소진',
};

const formatDate = (value) => {
    if (!value) return '-';

    return String(value).replace('T', ' ').slice(0, 16);
};

const getErrorMessage = (error) => {
    return (
        error?.response?.data?.message ||
        error?.message ||
        '요청 처리 중 오류가 발생했습니다.'
    );
};

function CouponManage() {
    const [events, setEvents] = useState([]);
    const [eventsLoading, setEventsLoading] = useState(false);
    const [coupons, setCoupons] = useState([]);
    const [loading, setLoading] = useState(true);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState('');

    const [isFormOpen, setIsFormOpen] = useState(false);
    const [editingCouponId, setEditingCouponId] = useState(null);
    const [issuedCount, setIssuedCount] = useState(0);
    const [form, setForm] = useState(INITIAL_FORM);

    const isEditing = editingCouponId !== null;
    const hasIssuedCoupons = issuedCount > 0;

    const loadCoupons = useCallback(async () => {
        setLoading(true);
        setError('');

        try {
            const result = await getAdminCoupons();
            setCoupons(Array.isArray(result) ? result : []);
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setLoading(false);
        }
    }, []);
    const getEventTitle = (eventId) => {
        if (eventId == null) return '일반 쿠폰';

        const event = events.find(
            (item) => Number(item.eventId) === Number(eventId)
        );

        return event
            ? `${event.title} (ID: ${event.eventId})`
            : `이벤트 ID: ${eventId}`;
    };
    const loadEvents = useCallback(async () => {
        setEventsLoading(true);

        try {
            const result = await getMemberEvents();
            setEvents(Array.isArray(result) ? result : []);
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setEventsLoading(false);
        }
    }, []);
    useEffect(() => {
        loadCoupons();
        loadEvents();
    }, [loadCoupons, loadEvents]);

    const handleChange = (event) => {
        const { name, value } = event.target;

        const integerFields = [
            'discountValue',
            'minOrderAmount',
            'maxDiscountAmount',
            'totalQuantity',
            'eventId',
        ];

        // 숫자 입력 항목은 정수만 허용
        if (
            integerFields.includes(name) &&
            value !== '' &&
            !/^\d+$/.test(value)
        ) {
            return;
        }

        setForm((prev) => ({
            ...prev,
            [name]: value,
        }));
    };

    const resetForm = () => {
        setForm(INITIAL_FORM);
        setEditingCouponId(null);
        setIssuedCount(0);
        setIsFormOpen(false);
        setError('');
    };

    const openCreateForm = () => {
        setForm(INITIAL_FORM);
        setEditingCouponId(null);
        setIssuedCount(0);
        setError('');
        setIsFormOpen(true);
    };


    const openEditForm = async (couponId) => {
        console.log('[쿠폰 수정] 상세 조회 시작:', couponId);
        setError('');

        try {
            const coupon = await getAdminCoupon(couponId);

            console.log('[쿠폰 수정] 상세 조회 결과:', coupon);

            if (!coupon) {
                setError('쿠폰 정보를 찾을 수 없습니다.');
                return;
            }

            setEditingCouponId(coupon.couponId);
            setIssuedCount(Number(coupon.issuedCount ?? 0));

            setForm({
                eventId: coupon.eventId ?? '',
                name: coupon.name ?? '',
                description: coupon.description ?? '',
                discountType: coupon.discountType ?? 'FIXED',
                discountValue: coupon.discountValue ?? '',
                minOrderAmount: coupon.minOrderAmount ?? '0',
                maxDiscountAmount: coupon.maxDiscountAmount ?? '',
                validFrom: coupon.validFrom
                    ? String(coupon.validFrom).slice(0, 16)
                    : '',
                validUntil: coupon.validUntil
                    ? String(coupon.validUntil).slice(0, 16)
                    : '',
                totalQuantity: coupon.totalQuantity ?? '',
            });

            setIsFormOpen(true);
        } catch (err) {
            console.error('[쿠폰 수정] 상세 조회 실패:', err);
            setError(getErrorMessage(err));
        }
    };


    const validateForm = () => {
        if (!form.name.trim()) {
            return '쿠폰명을 입력해 주세요.';
        }

        if (
            !form.discountValue ||
            !Number.isInteger(Number(form.discountValue)) ||
            Number(form.discountValue) <= 0
        ) {
            return '할인 금액 또는 할인율은 1 이상의 정수로 입력해 주세요.';
        }

        if (
            form.discountType === 'RATE' &&
            Number(form.discountValue) > 100
        ) {
            return '할인율은 100%를 초과할 수 없습니다.';
        }

        if (
            form.discountType === 'RATE' &&
            (
                !form.maxDiscountAmount ||
                !Number.isInteger(Number(form.maxDiscountAmount)) ||
                Number(form.maxDiscountAmount) <= 0
            )
        ) {
            return '최대 할인 금액은 1 이상의 정수로 입력해 주세요.';
        }

        if (
            form.minOrderAmount !== '' &&
            (
                !Number.isInteger(Number(form.minOrderAmount)) ||
                Number(form.minOrderAmount) < 0
            )
        ) {
            return '최소 주문 금액은 0 이상의 정수로 입력해 주세요.';
        }

        if (
            !form.validFrom ||
            !form.validUntil ||
            new Date(form.validFrom) >= new Date(form.validUntil)
        ) {
            return '쿠폰 유효기간을 올바르게 설정해 주세요.';
        }

        if (
            !form.totalQuantity ||
            !Number.isInteger(Number(form.totalQuantity)) ||
            Number(form.totalQuantity) < 1
        ) {
            return '총 발급 수량은 1 이상의 정수로 입력해 주세요.';
        }

        if (Number(form.totalQuantity) < issuedCount) {
            return `총 발급 수량은 이미 발급된 ${issuedCount}개보다 적을 수 없습니다.`;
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
            eventId: form.eventId === '' ? null : Number(form.eventId),
            name: form.name.trim(),
            description: form.description.trim(),
            discountType: form.discountType,
            discountValue: Number(form.discountValue),
            minOrderAmount:
                form.minOrderAmount === '' ? 0 : Number(form.minOrderAmount),
            maxDiscountAmount:
                form.discountType === 'RATE'
                    ? Number(form.maxDiscountAmount)
                    : null,
            validFrom: form.validFrom,
            validUntil: form.validUntil,
            totalQuantity: Number(form.totalQuantity),
        };

        setSaving(true);
        setError('');

        try {
            if (isEditing) {
                await updateAdminCoupon(editingCouponId, payload);
            } else {
                await createAdminCoupon(payload);
            }

            resetForm();
            await loadCoupons();
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setSaving(false);
        }
    };

    const handleDeactivate = async (coupon) => {
        const confirmed = window.confirm(
            `"${coupon.name}" 쿠폰을 비활성화하시겠습니까?\n비활성화 후에는 신규 발급이 제한됩니다.`
        );

        if (!confirmed) return;

        setError('');

        try {
            await deactivateAdminCoupon(coupon.couponId);
            await loadCoupons();
        } catch (err) {
            setError(getErrorMessage(err));
        }
    };

    const getRemainingQuantity = (coupon) => {
        const total = Number(coupon.totalQuantity ?? 0);
        const issued = Number(coupon.issuedCount ?? 0);

        return Math.max(0, total - issued);
    };

    return (
        <div className="coupon-manage">
            <div className="coupon-page-header">
                <div>
                    <h1>쿠폰 관리</h1>
                    <p>쿠폰을 등록하고 발급 현황을 관리할 수 있습니다.</p>
                </div>

                <button
                    type="button"
                    className="coupon-primary-btn"
                    onClick={openCreateForm}
                >
                    + 쿠폰 등록
                </button>
            </div>

            {error && (
                <div className="coupon-error-message" role="alert">
                    {error}
                </div>
            )}

            {isFormOpen && (
                <section className="coupon-form-section">
                    <div className="coupon-section-header">
                        <h2>{isEditing ? '쿠폰 수정' : '신규 쿠폰 등록'}</h2>
                        <button
                            type="button"
                            className="coupon-close-btn"
                            onClick={resetForm}
                            disabled={saving}
                        >
                            닫기
                        </button>
                    </div>

                    {hasIssuedCoupons && (
                        <div className="coupon-notice">
                            이미 {issuedCount}개의 쿠폰이 발급되었습니다.
                            이름과 설명만 수정할 수 있으며, 총 발급 수량은
                            발급 수량보다 적게 설정할 수 없습니다.
                        </div>
                    )}

                    <form onSubmit={handleSubmit}>
                        <div className="coupon-form-grid">
                            <div className="coupon-field">
                                <label htmlFor="coupon-name">쿠폰명 *</label>
                                <input
                                    id="coupon-name"
                                    name="name"
                                    value={form.name}
                                    onChange={handleChange}
                                    maxLength={100}
                                    required
                                />
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-event">연결 이벤트</label>

                                <select
                                    id="coupon-event"
                                    name="eventId"
                                    value={form.eventId}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons || eventsLoading}
                                >
                                    <option value="">이벤트 연결 안 함</option>

                                    {events.map((item) => (
                                        <option
                                            key={item.eventId}
                                            value={item.eventId}
                                        >
                                            {item.title} (ID: {item.eventId})
                                        </option>
                                    ))}
                                </select>

                                {eventsLoading && (
                                    <small>이벤트 목록을 불러오는 중입니다.</small>
                                )}

                                {!eventsLoading && events.length === 0 && (
                                    <small>등록된 이벤트가 없습니다.</small>
                                )}
                            </div>

                            <div className="coupon-field coupon-field-full">
                                <label htmlFor="coupon-description">쿠폰 설명</label>
                                <textarea
                                    id="coupon-description"
                                    name="description"
                                    value={form.description}
                                    onChange={handleChange}
                                    rows="3"
                                    maxLength={500}
                                />
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-discount-type">할인 유형 *</label>
                                <select
                                    id="coupon-discount-type"
                                    name="discountType"
                                    value={form.discountType}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons}
                                >
                                    <option value="FIXED">정액 할인</option>
                                    <option value="RATE">정률 할인</option>
                                </select>
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-discount-value">
                                    {form.discountType === 'FIXED'
                                        ? '할인 금액 *'
                                        : '할인율(%) *'}
                                </label>
                                <input
                                    id="coupon-discount-value"
                                    name="discountValue"
                                    type="text"
                                    inputMode="numeric"
                                    pattern="[0-9]*"
                                    value={form.discountValue}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons}
                                    required
                                />
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-min-order">
                                    최소 주문 금액
                                </label>
                                <input
                                    id="coupon-min-order"
                                    name="minOrderAmount"
                                    type="text"
                                    inputMode="numeric"
                                    pattern="[0-9]*"
                                    value={form.minOrderAmount}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons}
                                />
                            </div>

                            {form.discountType === 'RATE' && (
                                <div className="coupon-field">
                                    <label htmlFor="coupon-max-discount">
                                        최대 할인 금액 *
                                    </label>
                                    <input
                                        id="coupon-max-discount"
                                        name="maxDiscountAmount"
                                        type="text"
                                        inputMode="numeric"
                                        pattern="[0-9]*"
                                        value={form.maxDiscountAmount}
                                        onChange={handleChange}
                                        disabled={hasIssuedCoupons}
                                        required
                                    />
                                </div>
                            )}

                            <div className="coupon-field">
                                <label htmlFor="coupon-valid-from">사용 시작일 *</label>
                                <input
                                    id="coupon-valid-from"
                                    name="validFrom"
                                    type="datetime-local"
                                    value={form.validFrom}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons}
                                    required
                                />
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-valid-until">사용 종료일 *</label>
                                <input
                                    id="coupon-valid-until"
                                    name="validUntil"
                                    type="datetime-local"
                                    value={form.validUntil}
                                    onChange={handleChange}
                                    disabled={hasIssuedCoupons}
                                    required
                                />
                            </div>

                            <div className="coupon-field">
                                <label htmlFor="coupon-total-quantity">
                                    총 발급 수량 *
                                </label>
                                <input
                                    id="coupon-total-quantity"
                                    name="totalQuantity"
                                    type="text"
                                    inputMode="numeric"
                                    pattern="[0-9]*"
                                    value={form.totalQuantity}
                                    onChange={handleChange}
                                    required
                                />
                                {hasIssuedCoupons && (
                                    <small>최소 {issuedCount}개 이상 입력해야 합니다.</small>
                                )}
                            </div>
                        </div>

                        <div className="coupon-form-actions">
                            <button
                                type="button"
                                className="coupon-secondary-btn"
                                onClick={resetForm}
                                disabled={saving}
                            >
                                취소
                            </button>

                            <button
                                type="submit"
                                className="coupon-primary-btn"
                                disabled={saving}
                            >
                                {saving
                                    ? '저장 중...'
                                    : isEditing
                                        ? '수정 저장'
                                        : '쿠폰 등록'}
                            </button>
                        </div>
                    </form>
                </section>
            )}

            <section className="coupon-list-section">
                <div className="coupon-section-header">
                    <div>
                        <h2>쿠폰 목록</h2>
                        <span className="coupon-count">
                            총 {coupons.length}개
                        </span>
                    </div>

                    <button
                        type="button"
                        className="coupon-secondary-btn"
                        onClick={loadCoupons}
                        disabled={loading}
                    >
                        새로고침
                    </button>
                </div>

                {loading ? (
                    <div className="coupon-empty">
                        쿠폰 목록을 불러오는 중입니다.
                    </div>
                ) : coupons.length === 0 ? (
                    <div className="coupon-empty">
                        등록된 쿠폰이 없습니다.
                    </div>
                ) : (
                    <div className="coupon-table-wrapper">
                        <table className="coupon-table">
                            <thead>
                                <tr>
                                    <th>쿠폰 정보</th>
                                    <th>할인</th>
                                    <th>유효기간</th>
                                    <th>발급 현황</th>
                                    <th>상태</th>
                                    <th>관리</th>
                                </tr>
                            </thead>

                            <tbody>
                                {coupons.map((coupon) => {
                                    const total = Number(coupon.totalQuantity ?? 0);
                                    const issued = Number(coupon.issuedCount ?? 0);
                                    const remaining = getRemainingQuantity(coupon);

                                    return (
                                        <tr key={coupon.couponId}>
                                            <td>
                                                <div className="coupon-name">
                                                    {coupon.name}
                                                </div>
                                                <div className="coupon-subtext">
                                                    쿠폰 ID: {coupon.couponId}
                                                    {' · '}
                                                    {getEventTitle(coupon.eventId)}
                                                </div>
                                                {coupon.description && (
                                                    <div className="coupon-description">
                                                        {coupon.description}
                                                    </div>
                                                )}
                                            </td>

                                            <td>
                                                <strong>
                                                    {coupon.discountType === 'RATE'
                                                        ? `${coupon.discountValue}%`
                                                        : `${Number(
                                                            coupon.discountValue
                                                        ).toLocaleString()}원`}
                                                </strong>
                                                {coupon.discountType === 'RATE' &&
                                                    coupon.maxDiscountAmount != null && (
                                                        <div className="coupon-subtext">
                                                            최대{' '}
                                                            {Number(
                                                                coupon.maxDiscountAmount
                                                            ).toLocaleString()}
                                                            원
                                                        </div>
                                                    )}
                                            </td>

                                            <td>
                                                <div>{formatDate(coupon.validFrom)}</div>
                                                <div className="coupon-subtext">
                                                    ~ {formatDate(coupon.validUntil)}
                                                </div>
                                            </td>

                                            <td>
                                                <div className="coupon-quantity">
                                                    {issued.toLocaleString()} /{' '}
                                                    {total.toLocaleString()}개
                                                </div>
                                                <div className="coupon-subtext">
                                                    잔여 {remaining.toLocaleString()}개
                                                </div>
                                            </td>

                                            <td>
                                                <span
                                                    className={`coupon-status ${coupon.status === 'ACTIVE'
                                                        ? 'is-active'
                                                        : 'is-inactive'
                                                        }`}
                                                >
                                                    {STATUS_LABEL[coupon.status] ||
                                                        coupon.status ||
                                                        '-'}
                                                </span>
                                            </td>

                                            <td>
                                                <div className="coupon-row-actions">
                                                    <button
                                                        type="button"
                                                        className="coupon-small-btn"
                                                        onClick={() =>
                                                            openEditForm(coupon.couponId)
                                                        }
                                                    >
                                                        수정
                                                    </button>

                                                    {coupon.status === 'ACTIVE' && (
                                                        <button
                                                            type="button"
                                                            className="coupon-small-btn danger"
                                                            onClick={() =>
                                                                handleDeactivate(coupon)
                                                            }
                                                        >
                                                            비활성화
                                                        </button>
                                                    )}
                                                </div>
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>
        </div>
    );
}

export default CouponManage;