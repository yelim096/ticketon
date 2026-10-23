import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../../api/store";
import { api, errorText, formatPhone, formatDateTime, notice } from "../../api/api";
import "./Member.css";

/*
<MyPage />       → 마이페이지 (일반 회원): 내 정보 + 선호 장르
<MyPage admin /> → 회원 관리 (관리자): 회원 목록 검색·상태 필터·페이징
*/
export default function MyPage({ admin = false }) {
    return admin ? <MemberList /> : <MyInfo />;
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

/* 내 정보 (GET /api/members/me) + 선호 장르 (GET·PUT /api/members/me/preferences) */
function MyInfo() {
    const update = useAuth((s) => s.update);
    const [info, setInfo] = useState(null);
    const [selected, setSelected] = useState([]);
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        let live = true;
        Promise.all([api.get("/members/me"), api.get("/members/me/preferences")])
            .then(([me, prefs]) => {
                if (live) {
                    setInfo(me.data.data);
                    update(me.data.data); // 헤더의 닉네임 등도 최신으로
                    setSelected(prefs.data.data.map((p) => p.category));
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
    }, [update]);

    const toggle = (code) => {
        setMessage("");
        setSelected(selected.includes(code) ? selected.filter((c) => c !== code) : [...selected, code]);
    };

    async function savePreferences() {
        setBusy(true);
        try {
            const { data } = await api.put(
                "/members/me/preferences",
                selected.map((category) => ({ category }))
            );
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
        return (
            <section className="panel member">
                <Message text={message || notice.info("불러오는 중…")} />
            </section>
        );
    }

    return (
        <section className="panel wide member">
            <h1>마이페이지</h1>
            <div className="member-grid">
                <div className="member-card">
                    <div className="profile">
                        <span className="avatar" aria-hidden="true">{info.nickname.slice(0, 1)}</span>
                        <div>
                            <p className="profile-name">{info.nickname}</p>
                            <p className="muted">
                                {info.id}
                                {info.email && ` · ${info.email}`}
                            </p>
                        </div>
                        <Link className="button secondary" to="/mypage/edit">
                            회원정보 수정
                        </Link>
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
                    </dl>
                </div>
                <div className="member-card">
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
        </section>
    );
}

/* 회원 관리 목록 (GET /api/admin/members?q=&status=&page=&size=) */
function MemberList() {
    const [input, setInput] = useState("");
    const [q, setQ] = useState("");
    const [status, setStatus] = useState("");
    const [page, setPage] = useState(0);
    const [result, setResult] = useState(null); // { content: [MemberDto], page: { size, number, totalElements, totalPages } }
    const [message, setMessage] = useState("");

    useEffect(() => {
        let live = true;
        api.get("/admin/members", {
            params: {
                q,
                status: status || undefined,
                page,
                size: 10,
            },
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

    const totalPages = Math.max(1, result?.page.totalPages ?? 1);

    return (
        <section className="panel member">
            <h1>회원 관리</h1>
            <form
                className="search"
                onSubmit={(e) => {
                    e.preventDefault();
                    setQ(input);
                    setPage(0);
                }}
            >
                <input
                    aria-label="아이디·이메일·닉네임 검색"
                    placeholder="아이디, 이메일 또는 닉네임으로 검색"
                    value={input}
                    onChange={(e) => setInput(e.target.value)}
                />
                <select
                    aria-label="회원 상태"
                    value={status}
                    onChange={(e) => {
                        setStatus(e.target.value);
                        setPage(0);
                    }}
                >
                    <option value="">전체 상태</option>
                    <option value="ACTIVE">정상</option>
                    <option value="SUSPENDED">정지</option>
                    <option value="WITHDRAWN">탈퇴</option>
                </select>
                <button>검색</button>
            </form>
            <Message text={message} />
            {!result && !message ? (
                <p>불러오는 중…</p>
            ) : (
                result && (
                    <>
                        <p className="muted">전체 {result.page.totalElements}명</p>
                        <div className="table-wrap">
                            <table>
                                <thead>
                                    <tr>
                                        <th>번호</th>
                                        <th>아이디</th>
                                        <th>이메일</th>
                                        <th>닉네임</th>
                                        <th>권한</th>
                                        <th>상태</th>
                                        <th>최근 로그인</th>
                                        <th>관리</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    {result.content.map((m) => (
                                        <tr key={m.memberId}>
                                            <td>{m.memberId}</td>
                                            <td>{m.id}</td>
                                            <td>{m.email ?? "-"}</td>
                                            <td>{m.nickname}</td>
                                            <td>{m.role === "ADMIN" ? "관리자" : "회원"}</td>
                                            <td>
                                                <span className={`status status-${m.status}`}>{STATUS_TEXT[m.status]}</span>
                                            </td>
                                            <td>{formatDateTime(m.lastLoginAt)}</td>
                                            <td>
                                                <Link to={`/admin/members/${m.memberId}`}>상세 / 수정</Link>
                                            </td>
                                        </tr>
                                    ))}
                                    {!result.content.length && (
                                        <tr>
                                            <td colSpan={7}>검색 결과가 없습니다.</td>
                                        </tr>
                                    )}
                                </tbody>
                            </table>
                        </div>
                        <div className="pagination">
                            <button disabled={page === 0} onClick={() => setPage(page - 1)}>
                                이전
                            </button>
                            <span>
                                {page + 1} / {totalPages}
                            </span>
                            <button disabled={page + 1 >= totalPages} onClick={() => setPage(page + 1)}>
                                다음
                            </button>
                        </div>
                    </>
                )
            )}
        </section>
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
