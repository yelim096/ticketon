import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { errorText, notice } from "../../api/api";
import wishlistService from "../../services/wishlistService";
import "./Member.css";

const STATUS_LABEL = {
    "01": "공연 예정",
    "02": "공연 중",
    "03": "공연 완료",
    SCHEDULED: "공연 예정",
    ONGOING: "공연 중",
    COMPLETED: "공연 완료",
    공연예정: "공연 예정",
    공연중: "공연 중",
    공연완료: "공연 완료",
};

function formatDate(value) {
    if (!value) return "-";

    // 날짜만 표시하므로 시간대 변환으로 날짜가 달라지지 않게 문자열을 사용한다.
    return String(value).slice(0, 10).replaceAll("-", ".");
}

function getPeriod(item) {
    const start = formatDate(item.startDate);
    const end = formatDate(item.endDate);

    if (start === "-" && end === "-") return "공연 기간 미정";
    if (start === "-") return `종료일 ${end}`;
    if (end === "-") return `시작일 ${start}`;

    return `${start} ~ ${end}`;
}

function getStatus(value) {
    if (!value) return "상태 미정";
    return STATUS_LABEL[value] ?? value;
}

export default function WishlistPage() {
    const [items, setItems] = useState([]);
    const [loading, setLoading] = useState(true);
    const [deletingId, setDeletingId] = useState(null);
    const [message, setMessage] = useState("");
    const [reloadKey, setReloadKey] = useState(0); // '다시 불러오기' → 1 증가 → 목록만 다시 불러온다

    useEffect(() => {
        let live = true;

        async function loadWishlist() {
            setLoading(true);
            setMessage("");

            try {
                const response = await wishlistService.getWishlist();

                if (!response?.success) {
                    throw new Error(response?.message || "찜 목록을 불러오지 못했습니다.");
                }

                if (live) {
                    setItems(Array.isArray(response.data) ? response.data : []);
                }
            } catch (e) {
                if (live) {
                    setMessage(errorText(e));
                }
            } finally {
                if (live) {
                    setLoading(false);
                }
            }
        }

        loadWishlist();

        return () => {
            live = false;
        };
    }, [reloadKey]);

    async function handleRemove(performanceId) {
        if (!performanceId || deletingId) return;

        setDeletingId(performanceId);
        setMessage("");

        try {
            const response = await wishlistService.removeWishlist(performanceId);

            if (!response?.success) {
                throw new Error(response?.message || "찜 삭제에 실패했습니다.");
            }

            setItems((prev) =>
                prev.filter((item) => item.performanceId !== performanceId)
            );
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setDeletingId(null);
        }
    }

    return (
        <section className="panel wide member mypage wishlist-page">
            <div className="wishlist-header">
                <div>
                    <h1>찜한 공연</h1>
                    <p className="muted">
                        관심 있는 공연을 모아보고 언제든 다시 확인할 수 있어요.
                    </p>
                </div>

                <Link className="wishlist-back" to="/mypage">
                    마이페이지로
                </Link>
            </div>

            {loading && (
                <div className="wishlist-empty">
                    <p className="muted">{notice.info("찜 목록을 불러오는 중…").text}</p>
                </div>
            )}

            {!loading && message && (
                <div className="wishlist-empty">
                    <p className="message message--error" role="alert">
                        {message}
                    </p>
                    <button
                        type="button"
                        className="wishlist-retry"
                        onClick={() => setReloadKey((k) => k + 1)}
                    >
                        다시 불러오기
                    </button>
                </div>
            )}

            {!loading && !message && items.length === 0 && (
                <div className="wishlist-empty">
                    <div className="wishlist-empty-icon" aria-hidden="true">
                        ♡
                    </div>
                    <h2>아직 찜한 공연이 없어요.</h2>
                    <p className="muted">
                        마음에 드는 공연을 찜하고 이곳에서 모아보세요.
                    </p>
                    <Link className="button" to="/performances">
                        공연 둘러보기
                    </Link>
                </div>
            )}

            {!loading && !message && items.length > 0 && (
                <>
                    <div className="wishlist-count">
                        찜한 공연 <strong>{items.length}</strong>개
                    </div>

                    <ul className="wishlist-list">
                        {items.map((item) => (
                            <li className="wishlist-item" key={item.wishlistId}>
                                <Link
                                    className="wishlist-poster"
                                    to={`/performances/${encodeURIComponent(item.performanceId)}`}
                                    aria-label={`${item.title} 상세 보기`}
                                >
                                    {item.posterUrl ? (
                                        <img
                                            src={item.posterUrl}
                                            alt={`${item.title} 포스터`}
                                            loading="lazy"
                                        />
                                    ) : (
                                        <span className="wishlist-no-poster">
                                            TICKET ON
                                        </span>
                                    )}
                                </Link>

                                <div className="wishlist-content">
                                    <div className="wishlist-item-top">
                                        <span className="wishlist-genre">
                                            {item.genreName || "장르 미정"}
                                        </span>
                                        <span className="wishlist-status">
                                            {getStatus(item.prfState)}
                                        </span>
                                    </div>

                                    <Link
                                        className="wishlist-title"
                                        to={`/performances/${encodeURIComponent(item.performanceId)}`}
                                    >
                                        {item.title}
                                    </Link>

                                    <p className="wishlist-period">
                                        {getPeriod(item)}
                                    </p>

                                    <div className="wishlist-item-bottom">
                                        <Link
                                            className="wishlist-detail"
                                            to={`/performances/${encodeURIComponent(item.performanceId)}`}
                                        >
                                            공연 상세 보기 →
                                        </Link>

                                        <button
                                            type="button"
                                            className="wishlist-remove"
                                            onClick={() => handleRemove(item.performanceId)}
                                            disabled={deletingId !== null}
                                            aria-label={`${item.title} 찜 삭제`}
                                        >
                                            {deletingId === item.performanceId
                                                ? "삭제 중…"
                                                : "찜 삭제"}
                                        </button>
                                    </div>
                                </div>
                            </li>
                        ))}
                    </ul>
                </>
            )}
        </section>
    );
}