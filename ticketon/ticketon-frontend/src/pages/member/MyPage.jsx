import { useState, useEffect } from "react";
import { Link, useLocation, useParams, useSearchParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import { api, errorText, formatPhone, formatDateTime, notice } from "../../api/api";
import {
    cancelBooking as cancelBookingRequest, getBooking, getBookings, getMyBookingSummary,
    getMyBookings, getMyInfo, getMyPoints, getMyPreferences, saveMyPreferences, searchMembers,
} from "../../services/memberService";
import AdminPagination from "../admin/AdminPagination";
import ErrorPage from "../../components/common/ErrorPage";
import { errorPageStatus, errorRequestId } from "../../components/common/errorPageStatus";
import 'bootstrap-icons/font/bootstrap-icons.css';
import "../admin/Admin.css";
import "./Member.css";

/*
<MyPage />         → 마이페이지 (일반 회원): 내 정보(+ 선호 장르) + 예매 내역 + 포인트 내역
<MyPage booking /> → 예매 상세 / 예매 취소 (일반 회원, /mypage/bookings/:bookingId)
<MyPage admin />   → 회원 관리 (관리자): 회원 목록 검색·상태 필터·페이징
*/
export default function MyPage({ admin = false, booking = false }) {
    if (admin) {
        return <MemberList />;
    }
    return booking ? <BookingDetail /> : <MyInfo />;
}

// 선호 장르 코드. 백엔드 member_preference.category = performance.category 값이므로 공연 담당자와 맞춘다.
const CATEGORIES = [
    { code: "MUSICAL", label: "뮤지컬" },
    { code: "CONCERT", label: "콘서트" },
    { code: "PLAY", label: "연극" },
    { code: "CLASSIC", label: "클래식·오페라" },
    { code: "DANCE", label: "무용" },
    { code: "EXHIBITION", label: "전시" },
    { code: "KIDS", label: "아동·가족" },
];

const STATUS_TEXT = { ACTIVE: "정상", SUSPENDED: "정지", WITHDRAWN: "탈퇴" };

/* ===== 예매
   목록·요약: GET /api/members/me/bookings(/{id}) — 공연명·공연일시·공연장·좌석 수가 함께 온다 (member/mypage 패키지)
   좌석·취소: GET /api/bookings/{id}, POST /api/bookings/{id}/cancel (booking 패키지) ===== */
const BOOKING_STATUS = { PENDING: "결제 대기", CONFIRMED: "예매 확정", CANCELLED: "취소", EXPIRED: "기한 만료" };
const RECENT_COUNT = 6; // 마이페이지에 먼저 보여줄 예매 수
const COUPON_COUNT = 2; // 마이페이지에 먼저 보여줄 쿠폰 수 (2열 × 2줄)

// 예매 API 는 공통 응답({ success, data }) 없이 바로 데이터를 줄 수도 있어서 둘 다 받는다
const bodyOf = (res) => (res.data && typeof res.data === "object" && "success" in res.data ? res.data.data : res.data);
const won = (v) => `${Number(v ?? 0).toLocaleString()}원`;
// 회원 취소 수수료 (백엔드 BookingCancellationPolicy 와 같게 유지)
//  관람일 8일 전 이상 0% / 7~4일 전 20% / 3~1일 전 30% / 당일·이후 취소 불가
//  수수료 = 결제 금액 × 수수료율(%) ÷ 100, 원 단위 반올림 (백엔드 HALF_UP 과 같음)
const cancelPolicyOf = (startAt, paidAmount) => {
    if (!startAt) return null;
    const showDay = new Date(`${startAt.slice(0, 10)}T00:00:00`);   // 관람일 0시
    const today = new Date();
    today.setHours(0, 0, 0, 0);                                      // 오늘 0시
    const days = Math.round((showDay - today) / 86_400_000);
    if (days <= 0) return { days, rate: 0, fee: 0, closed: true };
    const rate = days >= 8 ? 0 : days >= 4 ? 20 : 30;               // 퍼센트(정수)
    return { days, rate, fee: Math.round((Number(paidAmount ?? 0) * rate) / 100), closed: false };
};
// 공연명이 없으면(이전 서버 응답 등) 예매번호로 보여준다
const bookingTitle = (b) => b.performanceTitle ?? `예매번호 ${b.bookingNumber}`;
const signed = (v) => `${v > 0 ? "+" : ""}${Number(v ?? 0).toLocaleString()}P`;
const POINT_PAGE_SIZE = 5;
// 포인트 내역 기간 (개월, 0 = 전체)
const POINT_PERIODS = [
    { months: 0, label: "전체" },
    { months: 1, label: "1개월" },
    { months: 3, label: "3개월" },
    { months: 6, label: "6개월" },
];

// 오늘부터 months 개월 전 날짜 (YYYY-MM-DD, 내 컴퓨터 날짜 기준)
function monthsAgo(months) {
    const d = new Date();
    d.setMonth(d.getMonth() - months);
    const pad = (n) => String(n).padStart(2, "0");
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

// 예매 목록 한 줄 보조 정보: 공연일시 · 공연장 · 좌석 수 (공연 정보가 없는 예전 응답이면 예매일 · 금액)
function bookingMeta(b) {
    if (!b.startAt) {
        return `예매일 ${formatDateTime(b.createdAt)} · ${won(b.finalAmount)}`;
    }
    return [`공연 ${formatDateTime(b.startAt)}`, b.venueName, b.seatCount ? `${b.seatCount}석` : null]
        .filter(Boolean)
        .join(" · ");
}

// 권종 (BookingSeat.ticketType)
const TICKET_TYPE = { GENERAL: "일반", STUDENT: "학생용", DISABLED_VETERAN: "장애인·국가유공자용" };
const TICKET_STATUS = { ISSUED: "사용 가능", USED: "사용 완료", CANCELLED: "취소됨" };

/* 내 정보 (GET /api/members/me) + 선호 장르 (GET·PUT /api/members/me/preferences) */
function MyInfo() {
    const update = useAuth((s) => s.update);
    const [info, setInfo] = useState(null);
    const [selected, setSelected] = useState([]);
    const [message, setMessage] = useState("");
    const [loadError, setLoadError] = useState(null); // 내 정보 불러오기 실패 (axios 오류)
    const [infoReloadKey, setInfoReloadKey] = useState(0); // 에러 화면 '다시 시도' → 내 정보만 다시 불러온다
    const [busy, setBusy] = useState(false);
    const [bookings, setBookings] = useState(null); // 내 예매 목록 (예매 확정 먼저, 그 안에서 최근순)
    const [bookingError, setBookingError] = useState("");
    const [showAll, setShowAll] = useState(false);

    // 예매 내역은 따로 불러온다 (예매 조회가 실패해도 내 정보는 보이도록)
    useEffect(() => {
        let live = true;
        // 공연 정보가 붙은 마이페이지 API 를 먼저 쓰고, 실패하면(아직 없는 서버 등) 예매 API 로 대신한다
        getMyBookings()
            .catch((e) => (e.response?.status === 401 ? Promise.reject(e) : getBookings()))
            .then((r) => {
                if (live) {
                    const list = bodyOf(r) ?? [];
                    // 예매 확정을 위로 모으고, 같은 묶음 안에서는 최근 예매가 위로
                    const confirmedFirst = (b) => (b.status === "CONFIRMED" ? 0 : 1);
                    setBookings([...list].sort((x, y) =>
                        confirmedFirst(x) - confirmedFirst(y)
                        || (y.createdAt ?? "").localeCompare(x.createdAt ?? "")));
                }
            })
            .catch((e) => {
                if (live) {
                    setBookingError(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, []);

    useEffect(() => {
        let live = true;
        Promise.all([getMyInfo(), getMyPreferences()])
            .then(([me, prefs]) => {
                if (live) {
                    setInfo(me.data.data);
                    update(me.data.data); // 헤더의 이름 등도 최신으로
                    setSelected(prefs.data.data.map((p) => p.category));
                }
            })
            .catch((e) => {
                if (live) {
                    setLoadError(e);
                    setMessage(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, [update, infoReloadKey]);

    const toggle = (code) => {
        setMessage("");
        setSelected(selected.includes(code) ? selected.filter((c) => c !== code) : [...selected, code]);
    };

    async function savePreferences() {
        setBusy(true);
        try {
            const { data } = await saveMyPreferences(selected);
            setSelected(data.data.map((p) => p.category));
            setMessage("");
            alert("선호 장르를 저장했습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    if (!info) {
        // 내 정보를 못 불러오면 화면 전체를 그릴 수 없다 → 서버 오류·연결 실패는 에러 화면
        const failed = loadError && errorPageStatus(loadError);
        if (failed) {
            return (
                <ErrorPage
                    status={failed}
                    requestId={errorRequestId(loadError)}
                    onRetry={() => {
                        setLoadError(null);
                        setMessage("");
                        setInfoReloadKey((k) => k + 1);
                    }}
                />
            );
        }
        return (
            <section className="panel member">
                <Message text={message || notice.info("불러오는 중…")} />
            </section>
        );
    }

    const shownBookings = bookings ? (showAll ? bookings : bookings.slice(0, RECENT_COUNT)) : [];

    return (
        <section className="panel wide member mypage">
            <div className="mypage-head">
                <h1>마이페이지</h1>
                <Link className="mypage-more" to="/mypage/wishlist">
                    찜 목록 ›
                </Link>
            </div>
            <div className="member-grid">
                {/* ===== 내 정보 — 누르면 회원정보 수정 페이지로 ===== */}
                <div className="member-card">
                    <div className="mypage-head">
                        <h2>내 정보</h2>
                        <Link className="mypage-more" to="/mypage/edit">
                            회원정보 수정 ›
                        </Link>
                    </div>
                    <Link className="mypage-info" to="/mypage/edit" aria-label="내 정보 — 회원정보 수정으로 이동">
                        <div className="profile">
                            <span className="avatar" aria-hidden="true">
                                <i className="bi bi-person-circle" style={{ fontSize: '55px' }}></i>
                            </span>
                            <div>
                                <p className="profile-name">{info.name}</p>
                                <p className="muted">
                                    {info.id}
                                    {info.email && ` · ${info.email}`}
                                </p>
                            </div>
                        </div>
                        <dl className="info">
                            <div>
                                <dt>보유 포인트</dt>
                                <dd className="point">{(info.pointBalance ?? 0).toLocaleString()} P</dd>
                            </div>
                            <div>
                                <dt>휴대폰</dt>
                                <dd>{info.phone ? formatPhone(info.phone) : "미등록"}</dd>
                            </div>
                            <div>
                                <dt>가입일</dt>
                                <dd>{formatDateTime(info.createdAt)}</dd>
                            </div>
                            <div>
                                <dt>최근 로그인</dt>
                                <dd>{formatDateTime(info.lastLoginAt)}</dd>
                            </div>
                            <div className="info-wide">
                                <dt>주소</dt>
                                <dd>
                                    {info.address
                                        ? `${info.zipCode ? `(${info.zipCode}) ` : ""}${info.address}${info.addressDetail ? ` ${info.addressDetail}` : ""}`
                                        : "미등록"}
                                </dd>
                            </div>
                        </dl>
                    </Link>

                    {/* ===== 선호 장르 — 내 정보 바로 아래 ===== */}
                    <div className="mypage-prefs">
                        <h2>선호 장르</h2>
                        <p className="muted">관심 있는 장르를 고르면 맞춤 공연을 추천해 드려요.</p>
                        <div className="chips">
                            {CATEGORIES.map((c) => (
                                <button
                                    key={c.code}
                                    type="button"
                                    className="chip"
                                    aria-pressed={selected.includes(c.code)}
                                    onClick={() => toggle(c.code)}
                                >
                                    {c.label}
                                </button>
                            ))}
                        </div>
                        <Message text={message} />
                        <button className="save" onClick={savePreferences} disabled={busy}>
                            {busy ? "저장 중…" : "선호 장르 저장"}
                        </button>
                    </div>
                </div>

                {/* ===== 예매 내역 — 누르면 예매 상세 / 예매 취소 페이지로 ===== */}
                <div className="member-card">
                    <div className="mypage-head">
                        <h2>
                            예매 내역
                            {bookings && <small>{bookings.length}건</small>}
                        </h2>
                        <Link className="mypage-more" to="/tickets">
                            내 티켓 ›
                        </Link>
                    </div>

                    {!bookings && !bookingError && <p className="muted mypage-empty">예매 내역을 불러오는 중…</p>}
                    {bookingError && <Message text={bookingError} />}
                    {bookings && !bookings.length && (
                        <div className="mypage-empty">
                            <p className="muted">아직 예매 내역이 없어요.</p>
                            <Link className="button secondary" to="/performances">
                                공연 보러 가기
                            </Link>
                        </div>
                    )}

                    {shownBookings.length > 0 && (
                        <ul className="mypage-bookings">
                            {shownBookings.map((b) => (
                                <li key={b.bookingId}>
                                    <Link to={`/mypage/bookings/${b.bookingId}`} className="mypage-booking">
                                        <span className="mypage-booking-main">
                                            <strong>{bookingTitle(b)}</strong>
                                            <span className="muted">{bookingMeta(b)}</span>
                                        </span>
                                        <span className={`mypage-booking-status is-${b.status}`}>
                                            {BOOKING_STATUS[b.status] ?? b.status}
                                        </span>
                                    </Link>
                                </li>
                            ))}
                        </ul>
                    )}

                    {bookings && bookings.length > RECENT_COUNT && (
                        <button type="button" className="mypage-toggle" onClick={() => setShowAll(!showAll)}>
                            {showAll ? "최근 예매만 보기" : `전체 ${bookings.length}건 보기`}
                        </button>
                    )}
                    {bookings?.some((b) => b.status === "PENDING") && (
                        <p className="muted mypage-hint">결제 대기 중인 예매는 눌러서 결제하거나 취소할 수 있어요.</p>
                    )}
                </div>
            </div>
            {/* ===== 쿠폰함 ===== */}
            <CouponHistory />
            {/* ===== 포인트 내역 (GET /api/members/me/points) — 예매 취소 후 포인트가 돌아왔는지 여기서 확인 ===== */}
            <PointHistory />
        </section>
    );
}

/* 예매 상세 / 예매 취소 (GET /api/bookings/{id} → { booking, seats }, POST /api/bookings/{id}/cancel { reason })
   결제 대기 예매는 수수료 없이 취소하고, 확정 예매는 PG 환불 후 취소한다. */
function BookingDetail() {
    const { bookingId } = useParams();
    const [detail, setDetail] = useState(null); // { booking, seats }
    const [summary, setSummary] = useState(null); // 공연명·공연일시·공연장 (GET /api/members/me/bookings/{id})
    const [seatInfo, setSeatInfo] = useState(null); // 좌석 위치·권종·티켓 (GET /api/members/me/bookings/{id}/seats)
    const [message, setMessage] = useState("");
    const [loadError, setLoadError] = useState(null); // 예매 상세 불러오기 실패 → 없는 예매·서버 오류면 에러 화면
    const [detailReloadKey, setDetailReloadKey] = useState(0); // 에러 화면 '다시 시도' → 예매 상세만 다시 불러온다
    const [reason, setReason] = useState("");
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        let live = true;
        getBooking(bookingId)
            .then((r) => {
                if (live) {
                    setDetail(bodyOf(r));
                    setMessage("");
                }
            })
            .catch((e) => {
                if (live) {
                    setLoadError(e);
                    setMessage(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, [bookingId]);

    // 공연 정보는 따로 불러온다 (실패해도 예매 상세·취소는 그대로 쓸 수 있게 조용히 넘어간다)
    useEffect(() => {
        let live = true;
        getMyBookingSummary(bookingId)
            .then((r) => {
                if (live) {
                    setSummary(bodyOf(r));
                }
            })
            .catch(() => { });
        api.get(`/members/me/bookings/${encodeURIComponent(bookingId)}/seats`)
            .then((r) => {
                if (live) {
                    setSeatInfo(bodyOf(r) ?? null);
                }
            })
            .catch(() => { }); // 못 불러오면 예매 API 의 좌석 정보(등급·가격)로 보여 준다
        return () => {
            live = false;
        };
    }, [bookingId]);

    async function cancelBooking(e) {
        e.preventDefault();
        const confirmed = detail?.booking?.status === "CONFIRMED";
        const policy = confirmed ? cancelPolicyOf(summary?.startAt, detail.booking.finalAmount) : null;
        const prompt = confirmed
            ? `확정된 예매를 취소하고 결제 환불을 요청할까요?\n` +
            (policy && policy.fee > 0
                ? `취소 수수료 ${won(policy.fee)}(${policy.rate}%)를 제외한 ${won(Number(detail.booking.finalAmount ?? 0) - policy.fee)}이 환불됩니다.`
                : `결제 금액 ${won(detail.booking.finalAmount)}이 전액 환불됩니다.`)
            : "이 예매를 취소할까요?\n선점한 좌석이 풀리고 되돌릴 수 없습니다.";
        if (!window.confirm(prompt)) {
            return;
        }
        setBusy(true);
        try {
            const r = await cancelBookingRequest(bookingId, reason.trim());
            const updated = bodyOf(r);
            setDetail((prev) => ({ ...prev, booking: updated ?? prev.booking }));
            setMessage("");
            const usedPoints = Number(detail?.booking?.pointUsed ?? 0);
            alert(updated?.status === "EXPIRED"
                ? "결제 기한이 지나 예매가 만료 처리되었습니다."
                : confirmed
                    ? `예매를 취소했습니다.${Number(detail?.booking?.finalAmount ?? 0) > 0 ? `\n${won(Number(detail.booking.finalAmount ?? 0) - (policy?.fee ?? 0))} 환불을 요청했습니다.${policy?.fee > 0 ? ` (취소 수수료 ${won(policy.fee)} 제외)` : ""}` : ""}${usedPoints > 0 ? `\n사용한 포인트 ${usedPoints.toLocaleString()}P 는 다시 적립됐어요. (마이페이지 > 포인트 내역)` : ""}`
                    : "예매를 취소했습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    if (!detail) {
        const failed = loadError && errorPageStatus(loadError);
        if (failed) {
            const missing = failed === "404" || failed === "403"; // 없는 예매 · 다른 회원의 예매
            return (
                <ErrorPage
                    status={missing ? "404" : failed}
                    title={missing ? "예매 내역을 찾을 수 없어요" : undefined}
                    description={missing ? "예매 번호가 잘못되었거나 내 예매가 아니에요. 마이페이지에서 예매 내역을 확인해 주세요." : undefined}
                    requestId={errorRequestId(loadError)}
                    actions={missing ? [{ label: "마이페이지로", to: "/mypage" }, { label: "홈으로", to: "/" }] : undefined}
                    onRetry={() => {
                        setLoadError(null);
                        setMessage("");
                        setDetailReloadKey((k) => k + 1);
                    }}
                />
            );
        }
        return (
            <section className="panel member mypage">
                <h1>예매 상세</h1>
                <Message text={message || notice.info("불러오는 중…")} />
                <Link className="mypage-back" to="/mypage">
                    ← 마이페이지로
                </Link>
            </section>
        );
    }

    const { booking, seats = [] } = detail;
    const pending = booking.status === "PENDING";
    const discount = Number(booking.couponDiscount ?? 0);
    const pointUsed = Number(booking.pointUsed ?? 0);
    const cancelPolicy = cancelPolicyOf(summary?.startAt, booking.finalAmount);
    const cancelFee = cancelPolicy?.fee ?? 0;

    return (
        <section className="panel wide member mypage">
            <h1>예매 상세</h1>
            <div className="member-grid">
                {/* ===== 예매 정보 · 좌석 ===== */}
                <div className="member-card">
                    <div className="mypage-head">
                        <h2>
                            {summary?.performanceId ? (
                                <Link to={`/performances/${encodeURIComponent(summary.performanceId)}`}>{summary.performanceTitle}</Link>
                            ) : (
                                bookingTitle({ ...booking, performanceTitle: summary?.performanceTitle ?? booking.performanceTitle })
                            )}
                        </h2>
                        <span className={`mypage-booking-status is-${booking.status}`}>
                            {BOOKING_STATUS[booking.status] ?? booking.status}
                        </span>
                    </div>
                    <dl className="info">
                        {summary?.startAt && (
                            <div>
                                <dt>공연일시</dt>
                                <dd>{formatDateTime(summary.startAt)}</dd>
                            </div>
                        )}
                        {summary?.venueName && (
                            <div>
                                <dt>공연장</dt>
                                <dd>{summary.venueName}</dd>
                            </div>
                        )}
                        <div>
                            <dt>예매번호</dt>
                            <dd>{booking.bookingNumber}</dd>
                        </div>
                        <div>
                            <dt>예매일</dt>
                            <dd>{formatDateTime(booking.createdAt)}</dd>
                        </div>
                        {pending && (
                            <div>
                                <dt>결제 기한</dt>
                                <dd className="mypage-due">{formatDateTime(booking.paymentDueAt)}</dd>
                            </div>
                        )}
                        <div>
                            <dt>좌석 수</dt>
                            <dd>{seats.length}석</dd>
                        </div>
                    </dl>

                    <h3 className="mypage-sub">좌석{seatInfo?.some((x) => x.ticketId) ? " · 티켓" : ""}</h3>
                    {seatInfo?.length ? (
                        <ul className="mypage-seats">
                            {seatInfo.map((seat) => (
                                <li key={seat.bookingSeatId}>
                                    <span className="mypage-seat-grade">{seat.seatGrade}</span>
                                    <span className="mypage-seat-main">
                                        <span className="mypage-seat-label">
                                            {seat.floor ? `${seat.floor}층 ` : ""}
                                            {seat.seatLabel || `좌석 ${seat.scheduleSeatId}`}
                                        </span>
                                        <span className="muted">
                                            {TICKET_TYPE[seat.ticketType] ?? "일반"}
                                            {seat.ticketNumber && ` · 티켓 ${seat.ticketNumber} (${TICKET_STATUS[seat.ticketStatus] ?? seat.ticketStatus})`}
                                        </span>
                                    </span>
                                    <strong>{won(seat.seatPrice)}</strong>
                                    {seat.ticketId && seat.ticketStatus === "ISSUED" && (
                                        <Link className="mypage-seat-ticket" to={`/tickets/${seat.ticketId}`}>
                                            QR 티켓
                                        </Link>
                                    )}
                                </li>
                            ))}
                        </ul>
                    ) : seats.length ? (
                        <ul className="mypage-seats">
                            {seats.map((seat) => (
                                <li key={seat.bookingSeatId}>
                                    <span className="mypage-seat-grade">{seat.seatGrade}</span>
                                    <span className="muted">좌석 번호 {seat.scheduleSeatId}</span>
                                    <strong>{won(seat.seatPrice)}</strong>
                                </li>
                            ))}
                        </ul>
                    ) : (
                        <p className="muted">좌석 정보가 없습니다.</p>
                    )}
                </div>

                {/* ===== 결제 금액 · 결제 / 취소 ===== */}
                <div className="member-card">
                    <h2>결제 금액</h2>
                    <dl className="mypage-price">
                        <div>
                            <dt>티켓 금액</dt>
                            <dd>{won(booking.totalAmount)}</dd>
                        </div>
                        {discount > 0 && (
                            <div>
                                <dt>쿠폰 할인</dt>
                                <dd>-{won(discount)}</dd>
                            </div>
                        )}
                        {pointUsed > 0 && (
                            <div>
                                <dt>포인트 사용</dt>
                                <dd>-{won(pointUsed)}</dd>
                            </div>
                        )}
                        <div className="mypage-price-total">
                            <dt>{pending ? "결제할 금액" : "결제 금액"}</dt>
                            <dd>{won(booking.finalAmount)}</dd>
                        </div>
                    </dl>

                    {pending && (
                        <>
                            <Link
                                className="button mypage-pay"
                                to={`/payments/${booking.bookingId}`}
                                state={{ scheduleId: booking.scheduleId }}
                            >
                                결제하기
                            </Link>
                            <form className="mypage-cancel" onSubmit={cancelBooking}>
                                <h2>예매 취소</h2>
                                <p className="muted">결제 전이라 취소 수수료 없이 취소돼요. 선점한 좌석은 바로 풀려요.</p>
                                <label>
                                    취소 사유 (선택)
                                    <input
                                        value={reason}
                                        onChange={(e) => setReason(e.target.value)}
                                        maxLength={100}
                                        placeholder="예: 일정 변경"
                                    />
                                </label>
                                <Message text={message} />
                                <button className="danger" disabled={busy}>
                                    {busy ? "취소 중…" : "예매 취소"}
                                </button>
                            </form>
                        </>
                    )}

                    {booking.status === "CONFIRMED" && (
                        <>
                            <div className="mypage-actions">
                                <Link className="button secondary" to="/tickets">내 티켓 보기</Link>
                            </div>
                            {cancelPolicy?.closed ? (
                                /* 공연 당일·이후: 취소 폼 대신 안내만 (백엔드도 409 로 막음) */
                                <p className="muted mypage-hint">
                                    공연 당일·이후에는 예매를 취소할 수 없어요. 문의는 고객센터 1:1 문의로 남겨 주세요.
                                </p>
                            ) : (
                                <form className="mypage-cancel" onSubmit={cancelBooking}>
                                    <h2>예매 취소 및 환불</h2>
                                    <p className="muted">
                                        관람일 8일 전까지 무료 · 7~4일 전 20% · 3~1일 전 30%의 취소 수수료가 있어요.
                                        취소 후에는 되돌릴 수 없어요.
                                    </p>
                                    {/* 취소하면 돌려받는 것: 결제 금액(수수료 제외) + 사용한 포인트 */}
                                    <dl className="mypage-price mypage-refund">
                                        <div>
                                            <dt>환불 예정 금액</dt>
                                            <dd>{won(Number(booking.finalAmount ?? 0) - cancelFee)}</dd>
                                        </div>
                                        {cancelFee > 0 && (
                                            <div className="mypage-refund-fee">
                                                <dt>취소 수수료 (관람 {cancelPolicy.days}일 전 · {cancelPolicy.rate}%)</dt>
                                                <dd>-{won(cancelFee)}</dd>
                                            </div>
                                        )}
                                        {pointUsed > 0 && (
                                            <div>
                                                <dt>포인트 복구</dt>
                                                <dd>+{pointUsed.toLocaleString()}P</dd>
                                            </div>
                                        )}
                                    </dl>
                                    <label>
                                        취소 사유 (선택)
                                        <input
                                            value={reason}
                                            onChange={(e) => setReason(e.target.value)}
                                            maxLength={100}
                                            placeholder="예: 일정 변경"
                                        />
                                    </label>
                                    <Message text={message} />
                                    <button className="danger" disabled={busy}>
                                        {busy ? "환불 처리 중…" : "예매 취소 및 환불"}
                                    </button>
                                </form>
                            )}
                        </>
                    )}

                    {(booking.status === "CANCELLED" || booking.status === "EXPIRED") && (
                        <p className="muted mypage-hint">
                            {booking.status === "CANCELLED" ? "취소된 예매입니다." : "결제 기한이 지나 만료된 예매입니다."}
                        </p>
                    )}

                    {!pending && booking.status !== "CONFIRMED" && <Message text={message} />}
                </div>
            </div>
            <Link className="mypage-back" to="/mypage">
                ← 마이페이지로
            </Link>
        </section>
    );
}

/* 회원 관리 목록 (GET /api/admin/members?q=&status=&page=&size=)
   공연 관리 화면과 같은 구성: 검색 카드 → 목록 카드(줄 클릭) → 오른쪽 상세 패널 */
const PAGE_SIZE = 10;
// 상태 → 뱃지 색 (Admin.css 공용 뱃지: 정상은 기본, 정지는 빨간 테두리, 탈퇴는 흐리게)
const STATUS_BADGE = { SUSPENDED: "status-waiting", WITHDRAWN: "badge-hidden" };

function MemberList() {
    // 검색어·상태·페이지는 주소에 저장 (?q=kim&status=ACTIVE&page=2)
    // → 회원 상세에서 [목록으로]를 누르거나 뒤로 가기·새로고침해도 보던 목록 그대로
    //   (주소의 page 는 사람이 보는 번호 1, 2, 3… / 서버에 보내는 page 는 0부터)
    const [searchParams, setSearchParams] = useSearchParams();
    const location = useLocation();
    const q = searchParams.get("q") ?? ""; // 조회에 쓰는 검색어
    const status = searchParams.get("status") ?? "";
    const pageParam = Number(searchParams.get("page"));
    const page = Number.isInteger(pageParam) && pageParam > 1 ? pageParam - 1 : 0; // 이상한 값이면 1페이지
    const [input, setInput] = useState(q); // 입력 중인 검색어 (주소에 있던 검색어로 시작)

    // 바꿀 값만 넘기면 나머지는 지금 값 그대로 주소에 저장 (빈 값·1페이지는 주소에서 뺌)
    const updateParams = (next) => {
        const merged = { q, status, page, ...next };
        const params = {};
        if (merged.q) params.q = merged.q;
        if (merged.status) params.status = merged.status;
        if (merged.page > 0) params.page = String(merged.page + 1);
        setSearchParams(params);
    };

    // 상세 화면에 넘겨 줄 "지금 목록 주소" → 상세의 [목록으로]가 여기로 돌아옴
    const listState = { listUrl: location.pathname + location.search };
    const [result, setResult] = useState(null); // { content: [MemberDto], page: { size, number, totalElements, totalPages } }
    const [message, setMessage] = useState("");
    const [detail, setDetail] = useState(null); // 선택한 회원 (목록의 MemberDto)

    useEffect(() => {
        let live = true;
        searchMembers({
            q,
            status: status || undefined,
            page,
            size: PAGE_SIZE,
        })
            .then((r) => {
                if (live) {
                    setResult(r.data.data);
                    setMessage("");
                }
            })
            .catch((e) => {
                if (live) {
                    setMessage(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, [q, status, page]);

    // 조회 버튼: 입력한 검색어로 1페이지부터
    const handleSearch = (e) => {
        e.preventDefault();
        updateParams({ q: input.trim(), page: 0 });
        setDetail(null);
    };

    // 상태는 고르는 즉시 조회
    const changeStatus = (value) => {
        updateParams({ status: value, page: 0 });
        setDetail(null);
    };

    const handleReset = () => {
        setInput("");
        setSearchParams({});
        setDetail(null);
    };

    const changePage = (next) => {
        updateParams({ page: next });
        setDetail(null);
    };

    const members = result?.content ?? [];

    return (
        <section className="admin-page member-admin-list">
            <p className="admin-breadcrumb">관리자 › 회원 › 회원 관리</p>
            <div className="admin-page-header">
                <h1>회원 관리</h1>
            </div>

            {/* 검색 */}
            <div className="admin-card">
                <form onSubmit={handleSearch} className="admin-card-body admin-filter">
                    <label className="admin-field">
                        상태
                        <select value={status} onChange={(e) => changeStatus(e.target.value)}>
                            <option value="">전체</option>
                            <option value="ACTIVE">정상</option>
                            <option value="SUSPENDED">정지</option>
                            <option value="WITHDRAWN">탈퇴</option>
                        </select>
                    </label>
                    <label className="admin-field admin-field-grow">
                        검색어
                        <input
                            value={input}
                            onChange={(e) => setInput(e.target.value)}
                            placeholder="아이디, 이메일 또는 이름으로 검색"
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

            <div className={detail ? "admin-split" : undefined}>
                {/* 목록 */}
                <div className="admin-card">
                    <div className="admin-card-header">
                        <h2 className="admin-card-title">총 {(result?.page.totalElements ?? 0).toLocaleString()}명</h2>
                        <span className="admin-card-hint">줄을 누르면 오른쪽에 상세가 표시됩니다</span>
                    </div>

                    {!result && !message && <p className="admin-empty">불러오는 중...</p>}
                    {message && <p className="admin-empty admin-error">{message}</p>}

                    {result && !message && (
                        <div className="admin-table-wrap">
                            <table className="admin-table">
                                <thead>
                                    <tr>
                                        <th className="text-center">번호</th>
                                        <th className="text-center">아이디</th>
                                        <th className="text-center">이메일</th>
                                        <th className="text-center">이름</th>
                                        <th className="text-center">권한</th>
                                        <th className="text-center">상태</th>
                                        <th className="text-center">최근 로그인</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {members.length === 0 ? (
                                        <tr>
                                            <td colSpan={8} className="admin-empty">검색 결과가 없습니다.</td>
                                        </tr>
                                    ) : (
                                        members.map((m) => (
                                            <tr
                                                key={m.memberId}
                                                style={{ textAlign: "center" }}
                                                className={`is-clickable ${detail?.memberId === m.memberId ? "is-selected" : ""}`}
                                                onClick={() => setDetail(m)}
                                                // 키보드로도 열 수 있게 (Tab으로 이동 → Enter)
                                                tabIndex={0}
                                                onKeyDown={(e) => {
                                                    if (e.key === "Enter") setDetail(m);
                                                }}
                                            >
                                                <td className="nowrap">{m.memberId}</td>
                                                <td className="nowrap">{m.id}</td>
                                                <td>{m.email ?? "-"}</td>
                                                <td>{m.name}</td>
                                                <td className="text-center nowrap">{m.role === "ADMIN" ? "관리자" : "회원"}</td>
                                                <td className="text-center">
                                                    <span className={`admin-badge ${STATUS_BADGE[m.status] ?? ""}`}>{STATUS_TEXT[m.status]}</span>
                                                </td>
                                                <td className="nowrap">{formatDateTime(m.lastLoginAt)}</td>
                                            </tr>
                                        ))
                                    )}
                                </tbody>
                            </table>
                        </div>
                    )}

                    <AdminPagination page={page} totalPages={result?.page.totalPages ?? 0} onChange={changePage} />
                </div>

                {/* 상세 (오른쪽 패널) */}
                {detail && (
                    <aside className="admin-side-panel">
                        <h2>{detail.name}</h2>
                        <p className="admin-side-meta">
                            {detail.id} · 회원 번호 {detail.memberId}
                        </p>

                        <dl className="admin-dl">
                            <dt>이메일</dt>
                            <dd>{detail.email ?? "미등록"}</dd>
                            <dt>휴대폰</dt>
                            <dd>{detail.phone ? formatPhone(detail.phone) : "미등록"}</dd>
                            <dt>권한</dt>
                            <dd>{detail.role === "ADMIN" ? "관리자" : "회원"}</dd>
                            <dt>상태</dt>
                            <dd>
                                <span className={`admin-badge ${STATUS_BADGE[detail.status] ?? ""}`}>{STATUS_TEXT[detail.status]}</span>
                            </dd>
                            <dt>포인트</dt>
                            <dd>{(detail.pointBalance ?? 0).toLocaleString()} P</dd>
                            <dt>가입일</dt>
                            <dd>{formatDateTime(detail.createdAt)}</dd>
                            <dt>최근 로그인</dt>
                            <dd>{formatDateTime(detail.lastLoginAt)}</dd>
                        </dl>

                        <div className="admin-form-actions">
                            <button type="button" className="admin-btn" onClick={() => setDetail(null)}>
                                닫기
                            </button>
                            <Link className="admin-btn admin-btn-primary" to={`/admin/members/${detail.memberId}`} state={listState}>
                                회원 정보 수정
                            </Link>
                        </div>
                    </aside>
                )}
            </div>
        </section>
    );
}


/* 쿠폰함 (GET /api/coupons/my) */
// 쿠폰 상태: 사용 상태를 우선하고, 사용 가능한 쿠폰만 유효기간 확인
// now: 비교 기준 시각 (쿠폰함을 연 순간 한 번만 잡아 넘긴다 — 렌더링 중 Date.now() 호출 금지)
function getCouponStatus(coupon, now) {
    const status = String(coupon.status ?? "").toUpperCase();

    if (status === "USED") {
        return { label: "사용 완료", className: "is-used" };
    }

    if (status === "CANCELLED") {
        return { label: "취소됨", className: "is-cancelled" };
    }

    if (status === "EXPIRED") {
        return { label: "기간 만료", className: "is-expired" };
    }

    if (
        status === "AVAILABLE" &&
        coupon.validUntil &&
        new Date(coupon.validUntil).getTime() < now
    ) {
        return { label: "기간 만료", className: "is-expired" };
    }

    if (status === "AVAILABLE") {
        return { label: "사용 가능", className: "is-available" };
    }

    return { label: status || "상태 확인 필요", className: "is-unknown" };
}
function CouponHistory() {
    const [coupons, setCoupons] = useState(null);
    const [error, setError] = useState("");
    const [now] = useState(() => Date.now()); // 유효기간 비교 기준 시각
    const [showAll, setShowAll] = useState(false);

    useEffect(() => {
        let live = true;

        api.get("/coupons/my")
            .then((r) => {
                if (live) {
                    setCoupons(bodyOf(r) ?? []);
                }
            })
            .catch((e) => {
                if (live) {
                    setError(errorText(e));
                }
            });

        return () => {
            live = false;
        };
    }, []);

    // 사용 가능한 쿠폰을 위로 모은다 (기간이 지난 쿠폰은 사용 가능에서 제외). 같은 묶음 안에서는 받은 순서 그대로
    const isUsable = (coupon) => getCouponStatus(coupon, now).className === "is-available";
    const sortedCoupons = coupons ? [...coupons].sort((x, y) => Number(isUsable(y)) - Number(isUsable(x))) : [];
    const shownCoupons = showAll ? sortedCoupons : sortedCoupons.slice(0, COUPON_COUNT);
    const usableCount = sortedCoupons.filter(isUsable).length;

    // 할인 유형에 따라 표시 문구 구성
    const discountText = (coupon) => {
        const value = Number(coupon.discountValue ?? 0);
        const type = String(coupon.discountType ?? "").toUpperCase();

        if (type.includes("PERCENT") || type.includes("RATE")) {
            return `${value.toLocaleString()}% 할인`;
        }

        return `${value.toLocaleString()}원 할인`;
    };

    return (
        <section className="mypage-coupons">
            <div className="mypage-head">
                <h2>
                    쿠폰함
                    {coupons && <small>{coupons.length}장{usableCount > 0 ? ` · 사용 가능 ${usableCount}장` : ""}</small>}
                </h2>
                <Link className="mypage-more" to="/events">
                    이벤트 보기 ›
                </Link>
            </div>

            {!coupons && !error && (
                <p className="muted">쿠폰을 불러오는 중…</p>
            )}

            {error && <Message text={error} />}

            {coupons && coupons.length === 0 && (
                <div className="mypage-empty">
                    <p className="muted">아직 발급받은 쿠폰이 없어요.</p>
                    <Link className="button secondary" to="/events">
                        이벤트에서 쿠폰 받기
                    </Link>
                </div>
            )}

            {coupons && coupons.length > 0 && (
                <ul className="mypage-coupon-list">
                    {shownCoupons.map((coupon) => {
                        const status = getCouponStatus(coupon, now);

                        return (
                            <li
                                key={coupon.memberCouponId}
                                className="mypage-coupon-item"
                            >
                                <div className="mypage-coupon-info">
                                    <div className="mypage-coupon-top">
                                        <strong>{coupon.couponName}</strong>
                                        <span className={`mypage-coupon-status ${status.className}`}>
                                            {status.label}
                                        </span>
                                    </div>

                                    <strong className="mypage-coupon-discount">
                                        {discountText(coupon)}
                                    </strong>

                                    {coupon.description && (
                                        <p className="muted">
                                            {coupon.description}
                                        </p>
                                    )}

                                    <dl className="mypage-coupon-details">
                                        {Number(coupon.minOrderAmount ?? 0) > 0 && (
                                            <div>
                                                <dt>최소 주문 금액</dt>
                                                <dd>{won(coupon.minOrderAmount)}</dd>
                                            </div>
                                        )}

                                        {coupon.maxDiscountAmount != null && (
                                            <div>
                                                <dt>최대 할인 금액</dt>
                                                <dd>{won(coupon.maxDiscountAmount)}</dd>
                                            </div>
                                        )}

                                        <div>
                                            <dt>발급일</dt>
                                            <dd>{formatDateTime(coupon.issuedAt)}</dd>
                                        </div>

                                        <div>
                                            <dt>유효기간</dt>
                                            <dd>
                                                {formatDateTime(coupon.validFrom)}
                                                {" ~ "}
                                                {formatDateTime(coupon.validUntil)}
                                            </dd>
                                        </div>

                                        {coupon.usedAt && (
                                            <div>
                                                <dt>사용일</dt>
                                                <dd>{formatDateTime(coupon.usedAt)}</dd>
                                            </div>
                                        )}
                                    </dl>
                                </div>
                            </li>
                        );
                    })}
                </ul>
		)}

            {sortedCoupons.length > COUPON_COUNT && (
                <button type="button" className="mypage-toggle" onClick={() => setShowAll(!showAll)}>
                    {showAll ? "접기" : `전체 ${sortedCoupons.length}장 보기`}
                </button>
            )}
        </section>
    );
}


/* 포인트 내역 (GET /api/members/me/points?page=&size=&from=) — 잔액 + 적립·사용·취소 복구 이력, 최근순
   기간(전체·1·3·6개월)을 고르면 from=오늘-n개월 로 처음부터 다시 불러온다 */
function PointHistory() {
    const [data, setData] = useState(null); // { balance, histories, totalElements, page, totalPages }
    const [items, setItems] = useState([]);
    const [error, setError] = useState("");
    const [loading, setLoading] = useState(false);
    const [months, setMonths] = useState(0);

    const paramsOf = (page) => ({ page, size: POINT_PAGE_SIZE, ...(months ? { from: monthsAgo(months) } : {}) });

    useEffect(() => {
        let live = true;
        getMyPoints({ page: 0, size: POINT_PAGE_SIZE, ...(months ? { from: monthsAgo(months) } : {}) })
            .then((r) => {
                if (live) {
                    const d = bodyOf(r);
                    setData(d);
                    setItems(d?.histories ?? []);
                }
            })
            .catch((e) => {
                if (live) {
                    setError(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, [months]);

    async function loadMore() {
        setLoading(true);
        try {
            const r = await getMyPoints(paramsOf(data.page + 1));
            const d = bodyOf(r);
            setData(d);
            setItems((prev) => [...prev, ...(d?.histories ?? [])]);
        } catch (e) {
            setError(errorText(e));
        } finally {
            setLoading(false);
        }
    }

    return (
        <div className="mypage-points">
            <div className="mypage-head">
                <h2>
                    포인트 내역
                    {data && <small>{Number(data.balance ?? 0).toLocaleString()}P 보유</small>}
                </h2>
                <div className="mypage-period" role="group" aria-label="포인트 내역 기간">
                    {POINT_PERIODS.map((p) => (
                        <button
                            key={p.months}
                            type="button"
                            aria-pressed={months === p.months}
                            onClick={() => {
                                setError("");
                                setMonths(p.months);
                            }}
                        >
                            {p.label}
                        </button>
                    ))}
                </div>
            </div>
            {!data && !error && <p className="muted">포인트 내역을 불러오는 중…</p>}
            {error && <Message text={error} />}
            {data && !items.length && (
                <div className="mypage-empty">
                    <p className="muted">{months ? `최근 ${months}개월 동안 포인트 내역이 없어요.` : "아직 포인트 내역이 없어요."}</p>
                </div>
            )}
            {items.length > 0 && (
                <ul className="mypage-point-list">
                    {items.map((h) => (
                        <li key={h.id}>
                            <span className={`mypage-point-type is-${h.type}`}>{h.typeLabel}</span>
                            <span className="mypage-point-desc">
                                {h.description || h.typeLabel}
                                <span className="muted">{formatDateTime(h.createdAt)}</span>
                            </span>
                            <strong className={h.amount < 0 ? "is-minus" : "is-plus"}>{signed(h.amount)}</strong>
                        </li>
                    ))}
                </ul>
            )}
            {data && data.page + 1 < data.totalPages && (
                <button type="button" className="mypage-toggle" onClick={loadMore} disabled={loading}>
                    {loading ? "불러오는 중…" : "더 보기"}
                </button>
            )}
        </div>
    );
}

/* 안내 메시지 (수업 예제 components/Message.jsx) — text 가 비어 있으면 아무것도 그리지 않는다 */
function Message({ text }) {
    // 문자열 = 오류, notice.info()/notice.success() 로 만든 객체 = 안내/완료
    const { text: body, tone = "error" } = typeof text === "string" ? { text } : (text ?? {});
    return body ? (
        <p className={`message message--${tone}`} role={tone === "error" ? "alert" : "status"}>
            {body}
        </p>
    ) : null;
}
