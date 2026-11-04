import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '../../api/store';
import { errorText } from '../../api/api';
import {
    getMemberEvents,
    getMemberEvent,
    issueEventCoupon,
} from '../../services/eventService';
import './EventsPage.css';


/*
 * assets/event 폴더의 이미지를 한 번에 불러온다 (Vite import.meta.glob)
 *  - eager: true      → 처음부터 다 불러옴 (이미지 주소만 가져오므로 가벼움)
 *  - import: 'default'→ 빌드된 이미지 주소(문자열)만 받음
 * 결과 예) { '../../assets/event/event-01.png': '/assets/event-01-a1b2c3.png', ... }
 */
const eventImageFiles = import.meta.glob('../../assets/event/*.{png,jpg,jpeg,webp}', {
    eager: true,
    import: 'default',
});

// 파일 이름 → 이미지 주소  예) 'event-01.png' → '/assets/event-01-a1b2c3.png'
const eventImageByName = Object.fromEntries(
    Object.entries(eventImageFiles).map(([path, url]) => [path.split('/').pop(), url])
);

const defaultEventImage = eventImageByName['ticketon-event-default.png'];

/*
 * DB image_url → 실제로 보여 줄 이미지 주소
 *  - 비어 있으면 기본 이미지
 *  - http(s):// 로 시작하는 외부 주소는 그대로
 *  - '/images/events/event-01.png' 또는 'event-01.png' → 파일 이름(event-01.png)으로 assets/event 에서 찾음
 *  - assets 에 없는 파일이면 원래 주소 그대로 (public 폴더 이미지 등)
 */
const resolveEventImage = (imageUrl) => {
    if (!imageUrl) return defaultEventImage;
    if (/^(https?:)?\/\//.test(imageUrl)) return imageUrl;
    const fileName = imageUrl.split('/').pop();
    return eventImageByName[fileName] ?? imageUrl;
};

const EVENT_STATUS_LABEL = {
    UPCOMING: '진행 예정',
    ACTIVE: '진행 중',
    ONGOING: '진행 중',
    ENDED: '종료',
};

const COUPON_STATUS_LABEL = {
    ACTIVE: '발급 가능',
    AVAILABLE: '발급 가능',
    INACTIVE: '비활성',
    EXPIRED: '기간 만료',
    EXHAUSTED: '수량 소진',
    SOLD_OUT: '수량 소진',
};

const formatDate = (value) => {
    if (!value) return '-';

    return String(value).replace('T', ' ').slice(0, 16);
};

const formatPrice = (value) => {
    if (value === null || value === undefined || value === '') {
        return '-';
    }

    return `${Number(value).toLocaleString()}원`;
};

const getDiscountText = (coupon) => {
    if (!coupon) return '';

    if (coupon.discountType === 'RATE') {
        return `${Number(coupon.discountValue).toLocaleString()}% 할인`;
    }

    return `${Number(coupon.discountValue).toLocaleString()}원 할인`;
};

const getEventStatus = (status) => {
    const normalizedStatus = String(status || '').toUpperCase();

    return EVENT_STATUS_LABEL[normalizedStatus] || '상태 확인 중';
};

const getCouponStatus = (status) => {
    return COUPON_STATUS_LABEL[status] || status || '상태 확인 중';
};

function EventsPage() {
    const { eventId } = useParams();
    const navigate = useNavigate();
    const location = useLocation();

    const user = useAuth((state) => state.user);
    const isLoggedIn = !!user;
    const isAdmin = user?.role === 'ADMIN';

    const [events, setEvents] = useState([]);
    const [event, setEvent] = useState(null);

    // 종료된 이벤트는 목록의 가장 아래에 표시
    const sortedEvents = [...events].sort((a, b) => {
        const aEnded = String(a.status || '').toUpperCase() === 'ENDED';
        const bEnded = String(b.status || '').toUpperCase() === 'ENDED';

        if (aEnded && !bEnded) return 1;
        if (!aEnded && bEnded) return -1;
        return 0;
    });

    const [loading, setLoading] = useState(true);
    const [issuing, setIssuing] = useState(false);

    const [error, setError] = useState('');
    const [message, setMessage] = useState('');

    // 이벤트 목록 조회
    const loadEvents = useCallback(async () => {
        setLoading(true);
        setError('');

        try {
            const result = await getMemberEvents();

            // 배열 또는 페이징 응답 모두 처리
            const eventList = Array.isArray(result)
                ? result
                : result?.content || [];

            setEvents(eventList);
        } catch (err) {
            setError(errorText(err));
        } finally {
            setLoading(false);
        }
    }, []);

    // 이벤트 상세 조회
    const loadEvent = useCallback(async () => {
        setLoading(true);
        setError('');

        try {
            const result = await getMemberEvent(eventId);
            setEvent(result);
        } catch (err) {
            setEvent(null);
            setError(errorText(err));
        } finally {
            setLoading(false);
        }
    }, [eventId]);

    useEffect(() => {
        if (eventId) {
            loadEvent();
        } else {
            loadEvents();
        }
    }, [eventId, loadEvent, loadEvents]);

    // 쿠폰 발급 버튼
    const handleIssue = async (coupon) => {
        // 비로그인 회원은 로그인 페이지로 이동
        if (!isLoggedIn) {
            navigate('/login', {
                state: {
                    from: location,
                },
            });
            return;
        }

        // 관리자 계정은 쿠폰을 발급받을 수 없음
        if (isAdmin) {
            setError('관리자 계정은 쿠폰을 발급받을 수 없습니다.');
            return;
        }

        if (issuing || !coupon || !event) {
            return;
        }

        setIssuing(true);
        setError('');
        setMessage('');

        try {
            await issueEventCoupon(coupon.couponId);

            // 발급 성공 시 현재 화면의 발급 정보 갱신
            setEvent((prev) => {
                if (!prev?.coupon) return prev;

                return {
                    ...prev,
                    coupon: {
                        ...prev.coupon,
                        alreadyIssued: true,
                        issuedCount: Number(prev.coupon.issuedCount || 0) + 1,
                        remainingQuantity: Math.max(
                            0,
                            Number(prev.coupon.remainingQuantity || 0) - 1
                        ),
                    },
                };
            });

            setMessage('쿠폰이 정상적으로 발급되었습니다.');
        } catch (err) {
            setError(errorText(err));
        } finally {
            setIssuing(false);
        }
    };

    // 이벤트 목록 화면
    if (!eventId) {
        return (
            <main className="events-page">
                <section className="events-header">
                    <span className="events-eyebrow">TICKETON EVENT</span>
                    <h1>이벤트</h1>
                    <p>TicketON에서 진행하는 다양한 이벤트와 쿠폰 혜택을 만나보세요.</p>
                </section>

                {error && (
                    <div className="events-error" role="alert">
                        {error}
                    </div>
                )}

                {loading ? (
                    <div className="events-empty">
                        이벤트 목록을 불러오는 중입니다.
                    </div>
                ) : events.length === 0 ? (
                    <div className="events-empty">
                        현재 등록된 이벤트가 없습니다.
                    </div>
                ) : (
                    <section className="events-list">
                        {sortedEvents.map((item) => (
                            <Link
                                to={`/events/${item.eventId}`}
                                className={`event-card ${String(item.status || '').toUpperCase() === 'ENDED' ? 'event-card--ended' : ''}`}
                                key={item.eventId}
                            >
                                <div className="event-card-image">
                                    <img
                                        src={resolveEventImage(item.imageUrl)}
                                        alt={item.title}
                                        onError={(e) => {
                                            e.currentTarget.onerror = null;
                                            e.currentTarget.src = defaultEventImage;
                                        }}
                                    />
                                </div>

                                <div className="event-card-content">
                                    <span className={`event-status event-status--${String(item.status || '').toLowerCase()}`}>
                                        {getEventStatus(item.status)}
                                    </span>

                                    <h2>{item.title}</h2>

                                    <p className="event-card-description">
                                        {item.description || '이벤트 내용을 확인해 보세요.'}
                                    </p>

                                    <div className="event-card-date">
                                        {formatDate(item.startAt)}
                                        <span>~</span>
                                        {formatDate(item.endAt)}
                                    </div>

                                    {item.coupon && (
                                        <div className="event-card-coupon">
                                            <span>쿠폰 혜택</span>
                                            <strong>{item.coupon.name}</strong>
                                            <b>{getDiscountText(item.coupon)}</b>
                                        </div>
                                    )}

                                    <span className="event-card-more">
                                        이벤트 자세히 보기 →
                                    </span>
                                </div>
                            </Link>
                        ))}
                    </section>
                )}
            </main>
        );
    }

    // 이벤트 상세 화면
    const coupon = event?.coupon;

    const remainingQuantity = Number(coupon?.remainingQuantity ?? 0);
    const issuedCount = Number(coupon?.issuedCount ?? 0);
    const totalQuantity = Number(coupon?.totalQuantity ?? 0);

    const isAlreadyIssued = coupon?.alreadyIssued === true;
    const isSoldOut = remainingQuantity <= 0;
    const isEventEnded = event?.status === 'ENDED';
    const isEventUpcoming = event?.status === 'UPCOMING';

    const isCouponActive =
        coupon?.status === 'ACTIVE' ||
        coupon?.status === 'AVAILABLE';

    const canIssue =
        !!coupon &&
        !isAdmin &&
        isCouponActive &&
        !isAlreadyIssued &&
        !isSoldOut &&
        !isEventEnded &&
        !isEventUpcoming;

    let issueButtonText = '쿠폰 발급받기';

    if (issuing) {
        issueButtonText = '발급 처리 중...';
    } else if (isAdmin) {
        issueButtonText = '관리자 계정은 발급받을 수 없습니다.';
    } else if (isAlreadyIssued) {
        issueButtonText = '이미 발급받은 쿠폰입니다.';
    } else if (isSoldOut) {
        issueButtonText = '쿠폰 수량 소진';
    } else if (isEventEnded) {
        issueButtonText = '종료된 이벤트입니다.';
    } else if (isEventUpcoming) {
        issueButtonText = '이벤트 시작 전입니다.';
    } else if (!isCouponActive) {
        issueButtonText = '발급할 수 없는 쿠폰입니다.';
    }

    return (
        <main className="events-page">
            <Link to="/events" className="events-back">
                ← 이벤트 목록
            </Link>

            {error && (
                <div className="events-error" role="alert">
                    {error}
                </div>
            )}

            {loading ? (
                <div className="events-empty">
                    이벤트 정보를 불러오는 중입니다.
                </div>
            ) : !event ? (
                <div className="events-empty">
                    이벤트 정보를 찾을 수 없습니다.
                </div>
            ) : (
                <article className="event-detail">
                    <section className="event-detail-header">
                        <span className={`event-status event-status--${String(event.status || '').toLowerCase()}`}>
                            {getEventStatus(event.status)}
                        </span>

                        <h1>{event.title}</h1>

                        <p className="event-detail-period">
                            이벤트 기간
                            <strong>
                                {formatDate(event.startAt)}
                                {' ~ '}
                                {formatDate(event.endAt)}
                            </strong>
                        </p>
                    </section>

                    <div className="event-detail-image">
                        <img
                            src={resolveEventImage(event.imageUrl)}
                            alt={event.title}
                            onError={(e) => {
                                e.currentTarget.onerror = null;
                                e.currentTarget.src = defaultEventImage;
                            }}
                        />
                    </div>

                    <section className="event-description-section">
                        <h2>이벤트 안내</h2>
                        <p>{event.description || '등록된 이벤트 설명이 없습니다.'}</p>
                    </section>

                    {coupon ? (
                        <section className="event-coupon-section">
                            <div className="event-coupon-heading">
                                <div>
                                    <span className="events-eyebrow">SPECIAL BENEFIT</span>
                                    <h2>이벤트 쿠폰</h2>
                                </div>

                                <span className="event-coupon-discount">
                                    {getDiscountText(coupon)}
                                </span>
                            </div>

                            <div className="event-coupon-card">
                                <h3>{coupon.name}</h3>

                                {coupon.description && (
                                    <p className="event-coupon-description">
                                        {coupon.description}
                                    </p>
                                )}

                                <div className="event-coupon-info">
                                    <div>
                                        <span>할인 유형</span>
                                        <strong>
                                            {coupon.discountType === 'RATE'
                                                ? '정률 할인'
                                                : '정액 할인'}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>할인 금액 / 할인율</span>
                                        <strong>{getDiscountText(coupon)}</strong>
                                    </div>

                                    <div>
                                        <span>최소 주문 금액</span>
                                        <strong>{formatPrice(coupon.minOrderAmount)}</strong>
                                    </div>

                                    {coupon.discountType === 'RATE' && (
                                        <div>
                                            <span>최대 할인 금액</span>
                                            <strong>{formatPrice(coupon.maxDiscountAmount)}</strong>
                                        </div>
                                    )}

                                    <div>
                                        <span>쿠폰 유효기간</span>
                                        <strong>
                                            {formatDate(coupon.validFrom)}
                                            {' ~ '}
                                            {formatDate(coupon.validUntil)}
                                        </strong>
                                    </div>

                                    <div>
                                        <span>전체 발급 수량</span>
                                        <strong>{totalQuantity.toLocaleString()}개</strong>
                                    </div>

                                    <div>
                                        <span>현재 발급 수량</span>
                                        <strong>{issuedCount.toLocaleString()}개</strong>
                                    </div>

                                    <div>
                                        <span>남은 수량</span>
                                        <strong>{remainingQuantity.toLocaleString()}개</strong>
                                    </div>
                                </div>

                                <div className="event-coupon-progress">
                                    <div className="event-coupon-progress-track">
                                        <div
                                            className="event-coupon-progress-bar"
                                            style={{
                                                width: `${totalQuantity > 0
                                                    ? Math.min(100, (issuedCount / totalQuantity) * 100)
                                                    : 0}%`,
                                            }}
                                        />
                                    </div>
                                    <span>
                                        {totalQuantity > 0
                                            ? `${Math.min(100, Math.round((issuedCount / totalQuantity) * 100))}% 발급`
                                            : '발급 수량 정보 없음'}
                                    </span>
                                </div>

                                {message && (
                                    <div className="events-success" role="status">
                                        {message}
                                    </div>
                                )}

                                {error && (
                                    <div className="events-error" role="alert">
                                        {error}
                                    </div>
                                )}

                                <button
                                    type="button"
                                    className="event-issue-button"
                                    disabled={!canIssue || issuing}
                                    onClick={() => handleIssue(coupon)}
                                >
                                    {issueButtonText}
                                </button>

                                {!isLoggedIn && canIssue && (
                                    <p className="event-login-guide">
                                        로그인 후 쿠폰을 발급받을 수 있습니다.
                                    </p>
                                )}

                                {isAlreadyIssued && (
                                    <p className="event-issued-guide">
                                        이 쿠폰은 이미 발급받았습니다. 마이페이지에서 확인할 수 있습니다.
                                    </p>
                                )}
                            </div>
                        </section>
                    ) : (
                        <div className="events-empty">
                            이 이벤트에 연결된 쿠폰이 없습니다.
                        </div>
                    )}
                </article>
            )}
        </main>
    );
}

export default EventsPage;