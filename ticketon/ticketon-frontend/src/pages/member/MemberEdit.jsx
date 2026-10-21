import { useState, useEffect } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import {
    api, errorText, sendCode, confirmCode, formatPhone, formatDateTime, PASSWORD_PATTERN, PHONE_PATTERN,
} from "../../api/api";
import "./Member.css";

/*
<MemberEdit />       → 회원정보 수정 (일반 회원): 닉네임·휴대폰, 비밀번호 변경, 회원 탈퇴
<MemberEdit admin /> → 회원 상세 / 수정 (관리자): 닉네임·권한·상태, 로그인 기기, 강제 로그아웃
*/
export default function MemberEdit({ admin = false }) {
    return admin ? <AdminEdit /> : <MyEdit />;
}

/* ===================== 일반 회원 ===================== */
function MyEdit() {
    const update = useAuth((s) => s.update);
    const logout = useAuth((s) => s.logout);
    const navigate = useNavigate();

    const [form, setForm] = useState(null); // { email, nickname, phone, originPhone, code }
    const [phoneVerify, setPhoneVerify] = useState({ sent: false, verified: false });
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    const [pw, setPw] = useState({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
    const [pwMessage, setPwMessage] = useState("");

    const [withdrawPw, setWithdrawPw] = useState("");
    const [withdrawMessage, setWithdrawMessage] = useState("");

    useEffect(() => {
        let live = true;
        api.get("/members/me")
            .then((r) => {
                if (live) {
                    const m = r.data.data;
                    setForm({
                        email: m.email,
                        nickname: m.nickname,
                        phone: formatPhone(m.phone ?? ""),
                        originPhone: m.phone ?? "",
                        code: "",
                    });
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
    }, []);

    if (!form) {
        return (
            <section className="panel">
                <Message text={message || "불러오는 중…"} />
            </section>
        );
    }

    const phoneDigits = form.phone.replace(/\D/g, "");
    const phoneChanged = phoneDigits !== "" && phoneDigits !== form.originPhone;

    const change = (e) => {
        const { name } = e.target;
        const value = name === "phone" ? formatPhone(e.target.value) : e.target.value;
        setForm({
            ...form,
            [name]: value,
        });
        if (name === "phone") setPhoneVerify({ sent: false, verified: false });
    };

    async function sendPhoneCode() {
        setMessage("");
        try {
            await sendCode("phone-change", "SMS", phoneDigits);
            setPhoneVerify({ sent: true, verified: false });
            setMessage("인증번호를 문자로 보냈습니다. (5분 이내 입력)");
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function confirmPhoneCode() {
        setMessage("");
        try {
            await confirmCode("SMS", phoneDigits, form.code);
            setPhoneVerify({ sent: true, verified: true });
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    // PATCH /api/members/me { nickname, phone }
    async function save(e) {
        e.preventDefault();
        if (phoneChanged && !phoneVerify.verified) {
            setMessage("변경할 번호로 문자 인증을 완료해주세요.");
            return;
        }
        setBusy(true);
        try {
            const { data } = await api.patch("/members/me", { nickname: form.nickname, phone: phoneDigits });
            const m = data.data;
            setForm({ ...form, nickname: m.nickname, phone: formatPhone(m.phone ?? ""), originPhone: m.phone ?? "", code: "" });
            setPhoneVerify({ sent: false, verified: false });
            update(m);
            setMessage("저장되었습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // PATCH /api/members/me/password { currentPassword, newPassword } → 다른 기기는 로그아웃
    async function changePassword(e) {
        e.preventDefault();
        if (pw.newPassword !== pw.newPasswordConfirm) {
            setPwMessage("새 비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        setBusy(true);
        try {
            await api.patch("/members/me/password", {
                currentPassword: pw.currentPassword,
                newPassword: pw.newPassword,
            });
            setPw({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
            setPwMessage("비밀번호를 변경했습니다. 다른 기기에서는 로그아웃됩니다.");
        } catch (e) {
            setPwMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // POST /api/members/me/withdrawal { password }
    async function withdraw(e) {
        e.preventDefault();
        if (!window.confirm("정말 탈퇴하시겠습니까? 포인트와 선호 장르 정보가 모두 사라집니다.")) {
            return;
        }
        setBusy(true);
        try {
            await api.post("/members/me/withdrawal", { password: withdrawPw });
            navigate("/");
            logout();
        } catch (e) {
            setWithdrawMessage(errorText(e));
            setBusy(false);
        }
    }

    return (
        <section className="panel narrow member">
            <h1>회원정보 수정</h1>
            <form onSubmit={save}>
                <label>
                    이메일
                    <input value={form.email} readOnly />
                </label>
                <label>
                    닉네임
                    <input name="nickname" value={form.nickname} onChange={change} required minLength={2} maxLength={20} />
                </label>
                <label>
                    휴대폰 번호<span className="optional">(비우면 삭제)</span>
                    <span className="row">
                        <input
                            name="phone"
                            type="tel"
                            value={form.phone}
                            onChange={change}
                            readOnly={phoneVerify.verified}
                            pattern={PHONE_PATTERN}
                            title="예) 010-1234-5678"
                            placeholder="010-1234-5678"
                        />
                        {phoneChanged && !phoneVerify.verified && (
                            <button type="button" className="secondary" onClick={sendPhoneCode}>
                                {phoneVerify.sent ? "재전송" : "인증번호 받기"}
                            </button>
                        )}
                    </span>
                </label>
                {phoneVerify.sent && !phoneVerify.verified && (
                    <label>
                        휴대폰 인증번호
                        <span className="row">
                            <input
                                name="code"
                                value={form.code}
                                onChange={change}
                                inputMode="numeric"
                                maxLength={6}
                                placeholder="숫자 6자리"
                            />
                            <button type="button" onClick={confirmPhoneCode} disabled={form.code.length !== 6}>
                                확인
                            </button>
                        </span>
                    </label>
                )}
                {phoneVerify.verified && <p className="ok">휴대폰 인증이 완료되었습니다.</p>}
                <Message text={message} />
                <button disabled={busy}>저장</button>
            </form>

            <form className="section" onSubmit={changePassword}>
                <h2>비밀번호 변경</h2>
                <label>
                    현재 비밀번호
                    <input
                        type="password"
                        value={pw.currentPassword}
                        onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })}
                        required
                        autoComplete="current-password"
                    />
                </label>
                <label>
                    새 비밀번호
                    <input
                        type="password"
                        value={pw.newPassword}
                        onChange={(e) => setPw({ ...pw, newPassword: e.target.value })}
                        required
                        pattern={PASSWORD_PATTERN}
                        title="영문, 숫자, 특수문자를 모두 포함해 8~20자"
                        autoComplete="new-password"
                    />
                </label>
                <label>
                    새 비밀번호 확인
                    <input
                        type="password"
                        value={pw.newPasswordConfirm}
                        onChange={(e) => setPw({ ...pw, newPasswordConfirm: e.target.value })}
                        required
                        autoComplete="new-password"
                    />
                </label>
                <p className="muted">영문, 숫자, 특수문자를 모두 포함해 8~20자</p>
                <Message text={pwMessage} />
                <button disabled={busy}>비밀번호 변경</button>
            </form>

            <form className="withdraw" onSubmit={withdraw}>
                <h2>회원 탈퇴</h2>
                <p>탈퇴하면 보유 포인트와 선호 장르 정보가 사라지며 되돌릴 수 없습니다.</p>
                <label>
                    현재 비밀번호
                    <input
                        type="password"
                        required
                        value={withdrawPw}
                        onChange={(e) => setWithdrawPw(e.target.value)}
                        autoComplete="current-password"
                    />
                </label>
                <Message text={withdrawMessage} />
                <button className="danger" disabled={busy}>
                    탈퇴하기
                </button>
            </form>
        </section>
    );
}

/* ===================== 관리자 ===================== */
function AdminEdit() {
    const { memberId } = useParams();
    const user = useAuth((s) => s.user);
    const update = useAuth((s) => s.update);

    const [form, setForm] = useState(null); // MemberDto
    const [tokens, setTokens] = useState([]); // RefreshTokenDto[] (로그인 기기)
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    const path = `/admin/members/${encodeURIComponent(memberId)}`;
    useEffect(() => {
        let live = true;
        Promise.all([api.get(path), api.get(`${path}/tokens`)])
            .then(([m, t]) => {
                if (live) {
                    setForm(m.data.data);
                    setTokens(t.data.data);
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
    }, [path]);

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });

    // PUT /api/admin/members/{id} { nickname, role, status } → 권한·상태가 바뀌면 그 회원은 강제 로그아웃
    async function save(e) {
        e.preventDefault();
        setBusy(true);
        try {
            const { data } = await api.put(path, {
                nickname: form.nickname,
                role: form.role,
                status: form.status,
            });
            setForm(data.data);
            if (data.data.memberId === user.memberId) {
                update(data.data);
            }
            const t = await api.get(`${path}/tokens`);
            setTokens(t.data.data);
            setMessage("저장되었습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // DELETE /api/admin/members/{id}/tokens → 모든 기기 강제 로그아웃
    async function revokeAll() {
        if (!window.confirm("이 회원을 모든 기기에서 로그아웃시킬까요?")) {
            return;
        }
        setBusy(true);
        try {
            await api.delete(`${path}/tokens`);
            setTokens([]);
            setMessage("모든 기기에서 로그아웃시켰습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    if (!form) {
        return (
            <section className="panel">
                <Message text={message || "불러오는 중…"} />
            </section>
        );
    }

    const withdrawn = form.status === "WITHDRAWN";

    return (
        <section className="panel narrow member">
            <h1>회원 상세 / 수정</h1>
            <form onSubmit={save}>
                <label>
                    회원 번호
                    <input value={form.memberId} readOnly />
                </label>
                <label>
                    이메일
                    <input value={form.email} readOnly />
                </label>
                <label>
                    닉네임
                    <input name="nickname" value={form.nickname} onChange={change} readOnly={withdrawn} required minLength={2} maxLength={20} />
                </label>
                <label>
                    권한
                    <select name="role" value={form.role} onChange={change} disabled={withdrawn}>
                        <option value="USER">회원</option>
                        <option value="ADMIN">관리자</option>
                    </select>
                </label>
                <label>
                    상태
                    {withdrawn ? (
                        <input value="탈퇴 (변경 불가)" readOnly />
                    ) : (
                        <select name="status" value={form.status} onChange={change}>
                            <option value="ACTIVE">정상</option>
                            <option value="SUSPENDED">정지</option>
                        </select>
                    )}
                </label>
                <p className="muted">
                    휴대폰 {form.phone ? formatPhone(form.phone) : "미등록"} · 포인트 {(form.pointBalance ?? 0).toLocaleString()}P ·
                    가입 {formatDateTime(form.createdAt)} · 최근 로그인 {formatDateTime(form.lastLoginAt)}
                </p>
                <Message text={message} />
                {!withdrawn && <button disabled={busy}>저장</button>}
            </form>

            <div className="section">
                <h2>로그인 기기 ({tokens.length})</h2>
                {tokens.length ? (
                    <ul className="tokens">
                        {tokens.map((t) => (
                            <li key={t.refreshTokenId}>
                                로그인 {formatDateTime(t.createdAt)} · 만료 {formatDateTime(t.expiresAt)}
                            </li>
                        ))}
                    </ul>
                ) : (
                    <p className="muted">로그인한 기기가 없습니다.</p>
                )}
                <button type="button" className="danger" onClick={revokeAll} disabled={busy || !tokens.length}>
                    강제 로그아웃
                </button>
            </div>
            <Link className="back" to="/admin/members">
                ← 목록으로
            </Link>
        </section>
    );
}

/* 안내 메시지 (수업 예제 components/Message.jsx) — text 가 비어 있으면 아무것도 그리지 않는다 */
function Message({ text }) {
    return text ? (
        <p className="message" role="status">
            {text}
        </p>
    ) : null;
}
