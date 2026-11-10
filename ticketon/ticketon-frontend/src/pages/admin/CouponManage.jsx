import { useCallback, useEffect, useState } from 'react';
import {
    getAdminCoupons,
    getAdminCoupon,
    createAdminCoupon,
    updateAdminCoupon,
    deactivateAdminCoupon,
    issueAdminCoupon,
} from '../../services/adminService';
import { getMemberEvents } from '../../services/eventService';
import { useSearchParams } from 'react-router-dom';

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

const INITIAL_ISSUE_FORM = {
    loginId: '',
    nickname: '',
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

const getErrorMessage = (error) => (
    error?.response?.data?.message ||
    error?.message ||
    '요청 처리 중 오류가 발생했습니다.'
);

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
    const [isUnlimitedQuantity, setIsUnlimitedQuantity] = useState(false);

    // 직접 발급 모달 상태
    const [isIssueModalOpen, setIsIssueModalOpen] = useState(false);
    const [issueForm, setIssueForm] = useState(INITIAL_ISSUE_FORM);
    const [issueCouponId, setIssueCouponId] = useState('');
    const [issueSaving, setIssueSaving] = useState(false);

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

    /*
     * 이벤트 관리에서 넘어온 경우 (/admin/coupons?eventId=3)
     * - 기존 이벤트 쿠폰이 있으면 수정 폼
     * - 없으면 이벤트 정보를 채운 등록 폼
     */
    const [searchParams, setSearchParams] = useSearchParams();
    const fromEventId = searchParams.get('eventId');

    useEffect(() => {
        if (!fromEventId || loading || eventsLoading) return;

        setSearchParams((prev) => {
            const next = new URLSearchParams(prev);
            next.delete('eventId');
            return next;
        }, { replace: true });

        const existing = coupons.find(
            (coupon) => Number(coupon.eventId) === Number(fromEventId)
        );

        if (existing) {
            openEditForm(existing.couponId);
            return;
        }

        const event = events.find(
            (item) => Number(item.eventId) === Number(fromEventId)
        );

        setForm({
            ...INITIAL_FORM,
            eventId: fromEventId,
            name: event ? `${event.title} 쿠폰` : '',
            validFrom: event?.startAt ? String(event.startAt).slice(0, 16) : '',
            validUntil: event?.endAt ? String(event.endAt).slice(0, 16) : '',
        });

        setEditingCouponId(null);
        setIssuedCount(0);
        setIsUnlimitedQuantity(false);
        setError('');
        setIsFormOpen(true);

        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [fromEventId, loading, eventsLoading]);

    const getEventTitle = (eventId) => {
        if (eventId == null) return '일반 쿠폰';

        const event = events.find(
            (item) => Number(item.eventId) === Number(eventId)
        );

        return event
            ? `${event.title} (ID: ${event.eventId})`
            : `이벤트 ID: ${eventId}`;
    };

    const handleChange = (event) => {
        const { name, value } = event.target;

        const integerFields = [
            'discountValue',
            'minOrderAmount',
            'maxDiscountAmount',
            'totalQuantity',
            'eventId',
        ];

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
        setIsUnlimitedQuantity(false);
        setIsFormOpen(false);
        setError('');
    };

    const openCreateForm = () => {
        setForm(INITIAL_FORM);
        setEditingCouponId(null);
        setIssuedCount(0);
        setIsUnlimitedQuantity(false);
        setError('');
        setIsFormOpen(true);
    };

    const openEditForm = async (couponId) => {
        setError('');

        try {
            const coupon = await getAdminCoupon(couponId);

            if (!coupon) {
                setError('쿠폰 정보를 찾을 수 없습니다.');
                return;
            }

            setEditingCouponId(coupon.couponId);
            setIssuedCount(Number(coupon.issuedCount ?? 0));
            setIsUnlimitedQuantity(coupon.totalQuantity == null);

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

            window.scrollTo({
                top: 0,
                behavior: 'smooth',
            });
        } catch (err) {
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

        if (!isUnlimitedQuantity) {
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
        }

        return '';
    };

    /*
     * 정률 쿠폰 등록·수정 확인
     */
    const confirmCouponSubmission = () => {
        if (form.discountType !== 'RATE') {
            return window.confirm(
                `"${form.name.trim()}" 쿠폰을 ${isEditing ? '수정' : '등록'}하시겠습니까?`
            );
        }

        const rate = Number(form.discountValue);
        const maxDiscount = Number(form.maxDiscountAmount);
        const minOrder = Number(form.minOrderAmount || 0);

        const exampleOrderAmount = Math.max(100000, minOrder);
        const calculatedDiscount = Math.floor(
            exampleOrderAmount * rate / 100
        );
        const actualDiscount = Math.min(
            calculatedDiscount,
            maxDiscount
        );

        let warningLevel = '일반 확인';
        let warningMessage = '';

        if (rate >= 50) {
            warningLevel = '위험 경고';
            warningMessage =
                '50% 이상의 높은 할인율입니다. 쿠폰 비용과 수익성을 반드시 확인해 주세요.';
        } else if (rate >= 30) {
            warningLevel = '강한 경고';
            warningMessage =
                '30% 이상의 높은 할인율입니다. 예상 할인 비용을 충분히 검토해 주세요.';
        } else if (rate >= 20) {
            warningLevel = '주의';
            warningMessage =
                '20% 이상의 할인율입니다. 최대 할인 금액과 적용 조건을 확인해 주세요.';
        } else {
            warningMessage =
                '할인율과 최대 할인 금액을 확인해 주세요.';
        }

        const warning = [
            `[${warningLevel}]`,
            '',
            warningMessage,
            '',
            `쿠폰명: ${form.name.trim()}`,
            `할인율: ${rate}%`,
            `최대 할인 금액: ${maxDiscount.toLocaleString()}원`,
            `최소 주문 금액: ${minOrder.toLocaleString()}원`,
            '',
            '[할인 계산 예시]',
            `주문 금액: ${exampleOrderAmount.toLocaleString()}원`,
            `계산상 할인액: ${calculatedDiscount.toLocaleString()}원`,
            `실제 적용 할인액: ${actualDiscount.toLocaleString()}원`,
            '',
            `유효기간: ${formatDate(form.validFrom)} ~ ${formatDate(form.validUntil)}`,
            `발급 수량: ${isUnlimitedQuantity ? '무제한' : `${Number(form.totalQuantity).toLocaleString()}개`}`,
            '',
            '위 조건으로 진행하시겠습니까?',
        ].join('\n');

        if (!window.confirm(warning)) {
            return false;
        }

        return window.confirm(
            `"${form.name.trim()}" 정률 쿠폰을 최종 ${isEditing ? '수정' : '등록'}하시겠습니까?`
        );
    };

    const handleSubmit = async (event) => {
        event.preventDefault();

        const validationMessage = validateForm();

        if (validationMessage) {
            setError(validationMessage);
            return;
        }

        // 확인을 취소하면 API를 호출하지 않는다.
        if (!confirmCouponSubmission()) {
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
            totalQuantity: isUnlimitedQuantity
                ? null
                : Number(form.totalQuantity),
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
        if (coupon.totalQuantity == null) {
            return null;
        }

        const total = Number(coupon.totalQuantity);
        const issued = Number(coupon.issuedCount ?? 0);

        return Math.max(0, total - issued);
    };

    const getStatusClass = (status) => {
        switch (status) {
            case 'ACTIVE':
                return 'badge-active';
            case 'EXPIRED':
            case 'INACTIVE':
            case 'EXHAUSTED':
                return 'badge-hidden';
            default:
                return '';
        }
    };

    /*
     * 직접 발급 모달 열기
     */
    const openIssueModal = () => {
        setIssueForm(INITIAL_ISSUE_FORM);
        setIssueCouponId('');
        setError('');
        setIsIssueModalOpen(true);
    };

    /*
     * 직접 발급 모달 닫기
     */
    const closeIssueModal = () => {
        if (issueSaving) return;

        setIsIssueModalOpen(false);
        setIssueForm(INITIAL_ISSUE_FORM);
        setIssueCouponId('');
    };

    /*
     * 직접 발급 입력값 변경
     */
    const handleIssueChange = (event) => {
        const { name, value } = event.target;

        setIssueForm((prev) => ({
            ...prev,
            [name]: value,
        }));
    };

    /*
     * 회원에게 쿠폰 직접 발급
     */
    const handleDirectIssue = async (event) => {
        event.preventDefault();

        if (!issueCouponId) {
            setError('발급할 쿠폰을 선택해 주세요.');
            return;
        }

        if (!issueForm.loginId.trim()) {
            setError('회원 로그인 ID를 입력해 주세요.');
            return;
        }

        if (!issueForm.nickname.trim()) {
            setError('회원 닉네임을 입력해 주세요.');
            return;
        }

        const selectedCoupon = coupons.find(
            (coupon) => Number(coupon.couponId) === Number(issueCouponId)
        );

        if (!selectedCoupon) {
            setError('선택한 쿠폰 정보를 찾을 수 없습니다.');
            return;
        }

        const confirmed = window.confirm(
            `다음 회원에게 쿠폰을 발급하시겠습니까?\n\n` +
            `쿠폰: ${selectedCoupon.name}\n` +
            `로그인 ID: ${issueForm.loginId.trim()}\n` +
            `닉네임: ${issueForm.nickname.trim()}\n\n` +
            '로그인 ID와 닉네임이 동일 회원의 정보인지 확인한 후 발급됩니다.'
        );

        if (!confirmed) return;

        setIssueSaving(true);
        setError('');

        try {
            await issueAdminCoupon(Number(issueCouponId), {
                loginId: issueForm.loginId.trim(),
                nickname: issueForm.nickname.trim(),
            });

            window.alert('쿠폰이 정상적으로 발급되었습니다.');

            closeIssueModal();
            await loadCoupons();
        } catch (err) {
            setError(getErrorMessage(err));
        } finally {
            setIssueSaving(false);
        }
    };

    return (
        <div className="admin-page">
            <div className="admin-page-header">
                <div>
                    <p className="admin-breadcrumb">관리자 › 쿠폰 관리</p>
                    <h1>쿠폰 관리</h1>
                    <p className="admin-card-hint">
                        쿠폰을 등록하고 발급 현황을 관리할 수 있습니다.
                    </p>
                </div>

                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                    <button
                        type="button"
                        className="admin-btn admin-btn-outline admin-btn-lg"
                        onClick={openIssueModal}
                    >
                        회원 쿠폰 직접 발급
                    </button>

                    <button
                        type="button"
                        className="admin-btn admin-btn-primary admin-btn-lg"
                        onClick={openCreateForm}
                    >
                        + 쿠폰 등록
                    </button>
                </div>
            </div>

            {error && !isIssueModalOpen && (
                <div className="admin-message admin-error" role="alert">
                    {error}
                </div>
            )}

            {isFormOpen && (
                <section className="admin-card">
                    <div className="admin-card-header">
                        <h2 className="admin-card-title">
                            {isEditing ? '쿠폰 수정' : '신규 쿠폰 등록'}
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
                        {hasIssuedCoupons && (
                            <div className="admin-member-filter">
                                이미 {issuedCount}개의 쿠폰이 발급되었습니다.
                                이름과 설명을 수정할 수 있으며, 총 발급 수량은
                                발급 수량보다 적게 설정할 수 없습니다.
                            </div>
                        )}

                        <form className="admin-form" onSubmit={handleSubmit}>
                            <div className="admin-form-row">
                                <div className="admin-field">
                                    <label htmlFor="coupon-name">
                                        쿠폰명 *
                                    </label>
                                    <input
                                        id="coupon-name"
                                        name="name"
                                        value={form.name}
                                        onChange={handleChange}
                                        maxLength={100}
                                        required
                                    />
                                </div>

                                <div className="admin-field">
                                    <label htmlFor="coupon-event">
                                        연결 이벤트
                                    </label>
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
                                        <p className="admin-form-help">
                                            이벤트 목록을 불러오는 중입니다.
                                        </p>
                                    )}

                                    {!eventsLoading && events.length === 0 && (
                                        <p className="admin-form-help">
                                            등록된 이벤트가 없습니다.
                                        </p>
                                    )}
                                </div>
                            </div>

                            <div className="admin-field">
                                <label htmlFor="coupon-description">
                                    쿠폰 설명
                                </label>
                                <textarea
                                    id="coupon-description"
                                    name="description"
                                    value={form.description}
                                    onChange={handleChange}
                                    rows={3}
                                    maxLength={500}
                                />
                            </div>

                            <div className="admin-form-row">
                                <div className="admin-field">
                                    <label htmlFor="coupon-discount-type">
                                        할인 유형 *
                                    </label>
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

                                <div className="admin-field">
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
                            </div>

                            <div className="admin-form-row">
                                <div className="admin-field">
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
                                    <div className="admin-field">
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
                            </div>

                            <div className="admin-form-row">
                                <div className="admin-field">
                                    <label htmlFor="coupon-valid-from">
                                        사용 시작일 *
                                    </label>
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

                                <div className="admin-field">
                                    <label htmlFor="coupon-valid-until">
                                        사용 종료일 *
                                    </label>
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
                            </div>

                            <div className="admin-field">
                                <label htmlFor="coupon-total-quantity">
                                    총 발급 수량
                                </label>

                                <label
                                    htmlFor="coupon-unlimited-quantity"
                                    style={{
                                        display: 'flex',
                                        alignItems: 'center',
                                        gap: '8px',
                                        margin: '8px 0',
                                        cursor: 'pointer',
                                    }}
                                >
                                    <input
                                        id="coupon-unlimited-quantity"
                                        type="checkbox"
                                        checked={isUnlimitedQuantity}
                                        onChange={(e) => {
                                            setIsUnlimitedQuantity(e.target.checked);

                                            if (e.target.checked) {
                                                setForm((prev) => ({
                                                    ...prev,
                                                    totalQuantity: '',
                                                }));
                                            }
                                        }}
                                    />
                                    무제한 발급
                                </label>

                                <input
                                    id="coupon-total-quantity"
                                    name="totalQuantity"
                                    type="text"
                                    inputMode="numeric"
                                    pattern="[0-9]*"
                                    value={form.totalQuantity}
                                    onChange={handleChange}
                                    disabled={isUnlimitedQuantity}
                                    required={!isUnlimitedQuantity}
                                />

                                {isUnlimitedQuantity && (
                                    <p className="admin-form-help">
                                        발급 수량 제한 없이 쿠폰을 발급합니다.
                                    </p>
                                )}

                                {hasIssuedCoupons && !isUnlimitedQuantity && (
                                    <p className="admin-form-help">
                                        최소 {issuedCount}개 이상 입력해야 합니다.
                                    </p>
                                )}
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
                                            : '쿠폰 등록'}
                                </button>
                            </div>
                        </form>
                    </div>
                </section>
            )}

            <section className="admin-card">
                <div className="admin-card-header">
                    <h2 className="admin-card-title">
                        쿠폰 목록
                        <small>총 {coupons.length}개</small>
                    </h2>

                    <button
                        type="button"
                        className="admin-btn admin-btn-outline"
                        onClick={loadCoupons}
                        disabled={loading}
                    >
                        새로고침
                    </button>
                </div>

                {loading ? (
                    <div className="admin-empty">
                        쿠폰 목록을 불러오는 중입니다.
                    </div>
                ) : coupons.length === 0 ? (
                    <div className="admin-empty">
                        등록된 쿠폰이 없습니다.
                    </div>
                ) : (
                    <div className="admin-table-wrap">
                        <table className="admin-table">
                            <thead>
                                <tr>
                                    <th>쿠폰 정보</th>
                                    <th className="text-center">할인</th>
                                    <th className="text-center">유효기간</th>
                                    <th className="text-center">발급 현황</th>
                                    <th className="text-center">상태</th>
                                    <th className="text-center">관리</th>
                                </tr>
                            </thead>

                            <tbody>
                                {coupons.map((coupon) => {
                                    const total = coupon.totalQuantity == null
                                        ? null
                                        : Number(coupon.totalQuantity);

                                    const issued = Number(coupon.issuedCount ?? 0);
                                    const remaining = getRemainingQuantity(coupon);

                                    return (
                                        <tr
                                            key={coupon.couponId}
                                            className={`is-clickable ${editingCouponId === coupon.couponId ? 'is-selected' : ''}`}
                                            onClick={() => openEditForm(coupon.couponId)}
                                            tabIndex={0}
                                            onKeyDown={(e) => {
                                                if (
                                                    e.key === 'Enter' &&
                                                    e.target === e.currentTarget
                                                ) {
                                                    openEditForm(coupon.couponId);
                                                }
                                            }}
                                        >
                                            <td>
                                                <strong>{coupon.name}</strong>
                                                <div className="cell-sub">
                                                    쿠폰 ID: {coupon.couponId}
                                                    <span style={{ margin: '0 15px' }}>|</span>
                                                    {getEventTitle(coupon.eventId)}
                                                </div>

                                                {coupon.description && (
                                                    <div className="cell-sub">
                                                        {coupon.description}
                                                    </div>
                                                )}
                                            </td>

                                            <td className="nowrap text-center">
                                                <strong>
                                                    {coupon.discountType === 'RATE'
                                                        ? `${coupon.discountValue}%`
                                                        : `${Number(
                                                            coupon.discountValue
                                                        ).toLocaleString()}원`}
                                                </strong>

                                                {coupon.discountType === 'RATE' &&
                                                    coupon.maxDiscountAmount != null && (
                                                        <div className="cell-sub">
                                                            최대{' '}
                                                            {Number(
                                                                coupon.maxDiscountAmount
                                                            ).toLocaleString()}
                                                            원
                                                        </div>
                                                    )}
                                            </td>

                                            <td className="nowrap text-center">
                                                <div>{formatDate(coupon.validFrom)}</div>
                                                <div className="cell-sub">
                                                    ~ {formatDate(coupon.validUntil)}
                                                </div>
                                            </td>

                                            <td className="nowrap text-center">
                                                <strong>
                                                    {issued.toLocaleString()} /{' '}
                                                    {total == null
                                                        ? '무제한'
                                                        : `${total.toLocaleString()}개`}
                                                </strong>

                                                <div className="cell-sub">
                                                    잔여{' '}
                                                    {remaining == null
                                                        ? '무제한'
                                                        : `${remaining.toLocaleString()}개`}
                                                </div>
                                            </td>

                                            <td className="nowrap text-center">
                                                <span className={`admin-badge ${getStatusClass(coupon.status)}`}>
                                                    {STATUS_LABEL[coupon.status] ||
                                                        coupon.status ||
                                                        '-'}
                                                </span>
                                            </td>

                                            <td
                                                className="nowrap text-center"
                                                onClick={(e) => e.stopPropagation()}
                                            >
                                                <button
                                                    type="button"
                                                    className="admin-btn"
                                                    onClick={() => openEditForm(coupon.couponId)}
                                                >
                                                    수정
                                                </button>

                                                {coupon.status === 'ACTIVE' && (
                                                    <button
                                                        type="button"
                                                        className="admin-btn perf-delete-btn"
                                                        onClick={() => handleDeactivate(coupon)}
                                                    >
                                                        비활성화
                                                    </button>
                                                )}
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>

            {/* 회원 쿠폰 직접 발급 모달 */}
            {isIssueModalOpen && (
                <div
                    className="admin-modal-backdrop"
                    onClick={closeIssueModal}
                >
                    <div
                        className="admin-modal"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby="direct-coupon-issue-title"
                        onClick={(e) => e.stopPropagation()}
                    >
                        <div className="admin-card-header">
                            <h2
                                className="admin-card-title"
                                id="direct-coupon-issue-title"
                            >
                                회원 쿠폰 직접 발급
                            </h2>

                            <button
                                type="button"
                                className="admin-btn admin-btn-text"
                                onClick={closeIssueModal}
                                disabled={issueSaving}
                            >
                                닫기
                            </button>
                        </div>

                        <div className="admin-card-body">
                            {error && (
                                <div className="admin-message admin-error" role="alert">
                                    {error}
                                </div>
                            )}

                            <p className="admin-card-hint">
                                회원의 로그인 ID와 닉네임을 모두 입력해야 합니다.
                                두 정보가 동일 회원의 정보인지 서버에서 확인합니다.
                            </p>

                            <form
                                className="admin-form"
                                onSubmit={handleDirectIssue}
                            >
                                <div className="admin-field">
                                    <label htmlFor="direct-issue-coupon">
                                        발급 쿠폰 *
                                    </label>

                                    <select
                                        id="direct-issue-coupon"
                                        value={issueCouponId}
                                        onChange={(e) => setIssueCouponId(e.target.value)}
                                        required
                                    >
                                        <option value="">쿠폰을 선택해 주세요.</option>

                                        {coupons
                                            .filter((coupon) => coupon.status === 'ACTIVE')
                                            .map((coupon) => (
                                                <option
                                                    key={coupon.couponId}
                                                    value={coupon.couponId}
                                                >
                                                    {coupon.name}
                                                    {' / '}
                                                    {coupon.discountType === 'RATE'
                                                        ? `${coupon.discountValue}%`
                                                        : `${Number(coupon.discountValue).toLocaleString()}원`}
                                                    {' / '}
                                                    {coupon.totalQuantity == null
                                                        ? '무제한'
                                                        : `${coupon.issuedCount ?? 0}/${coupon.totalQuantity}개`}
                                                </option>
                                            ))}
                                    </select>
                                </div>

                                <div className="admin-field">
                                    <label htmlFor="direct-issue-login-id">
                                        회원 로그인 ID *
                                    </label>

                                    <input
                                        id="direct-issue-login-id"
                                        name="loginId"
                                        value={issueForm.loginId}
                                        onChange={handleIssueChange}
                                        placeholder="회원 로그인 ID"
                                        maxLength={255}
                                        autoComplete="off"
                                        required
                                    />
                                </div>

                                <div className="admin-field">
                                    <label htmlFor="direct-issue-nickname">
                                        회원 닉네임 *
                                    </label>

                                    <input
                                        id="direct-issue-nickname"
                                        name="nickname"
                                        value={issueForm.nickname}
                                        onChange={handleIssueChange}
                                        placeholder="회원 닉네임"
                                        maxLength={50}
                                        autoComplete="off"
                                        required
                                    />
                                </div>

                                <div className="admin-form-help">
                                    이미 발급된 쿠폰은 중복 발급되지 않습니다.
                                    쿠폰의 유효기간과 발급 가능 수량도 확인합니다.
                                </div>

                                <div className="admin-form-actions">
                                    <button
                                        type="button"
                                        className="admin-btn admin-btn-outline"
                                        onClick={closeIssueModal}
                                        disabled={issueSaving}
                                    >
                                        취소
                                    </button>

                                    <button
                                        type="submit"
                                        className="admin-btn admin-btn-primary"
                                        disabled={issueSaving}
                                    >
                                        {issueSaving ? '발급 중...' : '쿠폰 발급'}
                                    </button>
                                </div>
                            </form>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
}

export default CouponManage;