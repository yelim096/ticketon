import { useState, useEffect } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import {
    api, errorText, sendCode, confirmCode, formatPhone, formatDateTime, PASSWORD_PATTERN, PHONE_PATTERN,
} from "../../api/api";
import "./Member.css";

/*
<MemberEdit />       → 회원정보 수정 (일반 회원): 닉네임·이메일·휴대폰(변경 시 인증), 비밀번호 변경, 회원 탈퇴
                       안내·결과 메시지는 화면에 쓰지 않고 알림창(alert)으로 보여준다
<MemberEdit admin /> → 회원 상세 / 수정 (관리자): 닉네임·권한·상태, 로그인 기기, 강제 로그아웃, 탈퇴 처리
*/
export default function MemberEdit({ admin = false }) {
    return admin ? <AdminEdit /> : <MyEdit />;
}

/* ===================== 일반 회원 ===================== */

// 저장 전 형식 확인 (알림창으로 안내하기 위해 브라우저 기본 검사 대신 사용)
const EMAIL_REGEX = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PHONE_REGEX = /^01[0-9]{8,9}$/;

// 서버 응답(MemberDto) → 회원정보 수정 화면 상태
const toForm = (m) => ({
    id: m.id,
    nickname: m.nickname,
    email: m.email ?? "",
    originEmail: m.email ?? "",
    phone: formatPhone(m.phone ?? ""),
    originPhone: m.phone ?? "",
});

function MyEdit() {
    const update = useAuth((s) => s.update);
    const logout = useAuth((s) => s.logout);
    const isAdmin = useAuth((s) => s.user?.role === "ADMIN");
    const navigate = useNavigate();

    const [form, setForm] = useState(null); // { id, nickname, email, originEmail, phone, originPhone }
    // 새로 등록·변경한 이메일/휴대폰의 인증 완료 여부
    const [verified, setVerified] = useState({ EMAIL: false, SMS: false });
    const [loadError, setLoadError] = useState("");
    const [busy, setBusy] = useState(false);

    const [pw, setPw] = useState({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
    const [withdrawPw, setWithdrawPw] = useState("");

    useEffect(() => {
        let live = true;
        api.get("/members/me")
            .then((r) => {
                if (live) {
                    setForm(toForm(r.data.data));
                }
            })
            .catch((e) => {
                if (live) {
                    setLoadError(errorText(e));
                }
            });
        return () => {
            live = false;
        };
    }, []);

    if (!form) {
        return (
            <section className="panel">
                <Message text={loadError || "불러오는 중…"} />
            </section>
        );
    }

    const emailValue = form.email.trim().toLowerCase();
    const phoneDigits = form.phone.replace(/\D/g, "");
    // 비우면 삭제, 값이 바뀌었으면 인증 필요
    const emailChanged = emailValue !== "" && emailValue !== form.originEmail;
    const phoneChanged = phoneDigits !== "" && phoneDigits !== form.originPhone;

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });

    /*
    PATCH /api/members/me { nickname, email, phone } — 빈 값은 삭제
    저장 전 확인 (상황별 알림)
    1) 이메일·휴대폰을 모두 비움        → 둘 중 하나는 등록
    2) 이메일을 입력만 하고 인증 안 함  → 이메일 인증 요청
    3) 휴대폰을 입력만 하고 인증 안 함  → 휴대폰 인증 요청
    */
    async function save(e) {
        e.preventDefault();
        const nickname = form.nickname.trim();
        if (nickname.length < 2 || nickname.length > 20) {
            alert("닉네임은 2~20자로 입력해주세요.");
            return;
        }
        if (emailValue && !EMAIL_REGEX.test(emailValue)) {
            alert("올바른 이메일 형식이 아닙니다.");
            return;
        }
        if (phoneDigits && !PHONE_REGEX.test(phoneDigits)) {
            alert("휴대폰 번호 형식이 올바르지 않습니다. (예: 010-1234-5678)");
            return;
        }
        // 마지막 남은 연락처 삭제 방지 (처음부터 둘 다 없는 관리자 계정은 예외)
        if (!emailValue && !phoneDigits && (form.originEmail || form.originPhone)) {
            alert("이메일과 휴대폰 번호 중 하나는 등록되어 있어야 합니다.");
            return;
        }
        if (emailChanged && !verified.EMAIL) {
            alert(form.originEmail
                ? "이메일을 변경하려면 이메일 인증을 완료해주세요."
                : "이메일을 등록하려면 이메일 인증을 완료해주세요.");
            return;
        }
        if (phoneChanged && !verified.SMS) {
            alert(form.originPhone
                ? "휴대폰 번호를 변경하려면 휴대폰 인증을 완료해주세요."
                : "휴대폰 번호를 등록하려면 휴대폰 인증을 완료해주세요.");
            return;
        }
        setBusy(true);
        try {
            const { data } = await api.patch("/members/me", {
                nickname: form.nickname,
                email: emailValue,
                phone: phoneDigits,
            });
            setForm(toForm(data.data));
            setVerified({ EMAIL: false, SMS: false });
            update(data.data);
            alert("저장되었습니다.");
        } catch (e) {
            alert(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // PATCH /api/members/me/password { currentPassword, newPassword } → 다른 기기는 로그아웃
    async function changePassword(e) {
        e.preventDefault();
        if (!pw.currentPassword) {
            alert("현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!new RegExp(`^${PASSWORD_PATTERN}$`).test(pw.newPassword)) {
            alert("새 비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~20자로 입력해주세요.");
            return;
        }
        if (pw.newPassword !== pw.newPasswordConfirm) {
            alert("새 비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        setBusy(true);
        try {
            await api.patch("/members/me/password", {
                currentPassword: pw.currentPassword,
                newPassword: pw.newPassword,
            });
            setPw({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
            alert("비밀번호를 변경했습니다. 다른 기기에서는 로그아웃됩니다.");
        } catch (e) {
            alert(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // POST /api/members/me/withdrawal { password }
    async function withdraw(e) {
        e.preventDefault();
        if (!withdrawPw) {
            alert("탈퇴하려면 현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!window.confirm("정말 탈퇴하시겠습니까? 포인트와 선호 장르 정보가 모두 사라집니다.")) {
            return;
        }
        setBusy(true);
        try {
            await api.post("/members/me/withdrawal", { password: withdrawPw });
            navigate("/");
            logout();
        } catch (e) {
            alert(errorText(e));
            setBusy(false);
        }
    }

    return (
        <section className="panel narrow member">
            <h1>회원정보 수정</h1>
            <form onSubmit={save} noValidate>
                <label>
                    아이디
                    <input value={form.id} readOnly />
                </label>
                <label>
                    닉네임
                    <input name="nickname" value={form.nickname} onChange={change} required minLength={2} maxLength={20} />
                </label>
                <ContactField
                    key={`EMAIL-${form.originEmail}`}
                    type="EMAIL"
                    value={form.email}
                    onChange={(value) => {
                        setForm({ ...form, email: value });
                        setVerified({ ...verified, EMAIL: false });
                    }}
                    target={emailValue}
                    changed={emailChanged}
                    verified={verified.EMAIL}
                    onVerified={() => setVerified({ ...verified, EMAIL: true })}
                />
                <ContactField
                    key={`SMS-${form.originPhone}`}
                    type="SMS"
                    value={form.phone}
                    onChange={(value) => {
                        setForm({ ...form, phone: formatPhone(value) });
                        setVerified({ ...verified, SMS: false });
                    }}
                    target={phoneDigits}
                    changed={phoneChanged}
                    verified={verified.SMS}
                    onVerified={() => setVerified({ ...verified, SMS: true })}
                />
                <button disabled={busy}>저장</button>
            </form>

            <form className="section" onSubmit={changePassword} noValidate>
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
                <button disabled={busy}>비밀번호 변경</button>
            </form>

            {/* 관리자 계정은 탈퇴할 수 없다 (서버에서도 막음) */}
            {!isAdmin && (
                <form className="withdraw" onSubmit={withdraw} noValidate>
                    <h2>회원 탈퇴</h2>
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
                    <button className="danger" disabled={busy}>
                        탈퇴하기
                    </button>
                </form>
            )}
        </section>
    );
}

/*
이메일 / 휴대폰 번호 입력 + (값이 바뀌었으면) 인증번호 받기 → 확인. 결과는 알림창(alert)으로 보여준다
type: "EMAIL" → email-change,  "SMS" → phone-change
*/
function ContactField({ type, value, onChange, target, changed, verified, onVerified }) {
    const [sent, setSent] = useState(false);
    const [code, setCode] = useState("");
    const isEmail = type === "EMAIL";

    async function send() {
        try {
            await sendCode(isEmail ? "email-change" : "phone-change", type, target);
            setSent(true);
            alert(isEmail
                ? "인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)"
                : "인증번호를 문자로 보냈습니다. (5분 이내 입력)");
        } catch (e) {
            alert(errorText(e));
        }
    }

    async function confirm() {
        try {
            await confirmCode(type, target, code);
            onVerified();
            alert(isEmail ? "이메일 인증이 완료되었습니다." : "휴대폰 인증이 완료되었습니다.");
        } catch (e) {
            alert(errorText(e));
        }
    }

    return (
        <>
            <label>
                {isEmail ? "이메일" : "휴대폰 번호"}
                <span className="row">
                    <input
                        name={isEmail ? "email" : "phone"}
                        type={isEmail ? "email" : "tel"}
                        value={value}
                        onChange={(e) => {
                            setSent(false);
                            setCode("");
                            onChange(e.target.value);
                        }}
                        readOnly={verified}
                        maxLength={isEmail ? 100 : 13}
                        pattern={isEmail ? undefined : PHONE_PATTERN}
                        title={isEmail ? undefined : "예) 010-1234-5678"}
                        placeholder={isEmail ? "name@example.com" : "010-1234-5678"}
                        autoComplete={isEmail ? "email" : "tel"}
                    />
                    {changed && !verified && (
                        <button type="button" className="secondary" onClick={send}>
                            {sent ? "재전송" : "인증번호 받기"}
                        </button>
                    )}
                </span>
            </label>
            {sent && !verified && (
                <label>
                    {isEmail ? "이메일" : "휴대폰"} 인증번호
                    <span className="row">
                        <input
                            value={code}
                            onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
                            inputMode="numeric"
                            maxLength={6}
                            placeholder="숫자 6자리"
                        />
                        <button type="button" onClick={confirm} disabled={code.length !== 6}>
                            확인
                        </button>
                    </span>
                </label>
            )}
        </>
    );
}

/* ===================== 관리자 ===================== */

// 최고 관리자 아이디 — 백엔드 app.admin.id(ADMIN_ID) 와 같게. 이 계정은 권한·상태 고정
const SUPER_ADMIN_ID = "admin";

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
            alert("저장되었습니다.");
        } catch (e) {
            alert(errorText(e));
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

    // POST /api/admin/members/{id}/withdrawal → 관리자 탈퇴 처리 (되돌릴 수 없음)
    async function withdrawMember() {
        if (!window.confirm(
            `${form.nickname}(${form.id}) 회원을 탈퇴 처리할까요?\n` +
            "이메일·휴대폰·선호 장르가 삭제되고 모든 기기에서 로그아웃되며, 되돌릴 수 없습니다.")) {
            return;
        }
        setBusy(true);
        try {
            const { data } = await api.post(`${path}/withdrawal`);
            setForm(data.data);
            setTokens([]);
            alert("탈퇴 처리되었습니다.");
        } catch (e) {
            alert(errorText(e));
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
    // 권한·상태 고정: 최고 관리자 계정, 또는 로그인한 관리자 본인 (서버에서도 막음)
    const roleFixed = form.id === SUPER_ADMIN_ID || form.memberId === user.memberId;
    // 탈퇴 처리 가능: 탈퇴 전 + 일반 회원(관리자 계정은 권한을 먼저 회원으로 변경) + 본인 아님
    const canWithdraw = !withdrawn && form.role === "USER" && form.memberId !== user.memberId;

    return (
        <section className="panel narrow member">
            <h1>회원 상세 / 수정</h1>
            <form onSubmit={save}>
                <label>
                    회원 번호
                    <input value={form.memberId} readOnly />
                </label>
                <label>
                    아이디
                    <input value={form.id} readOnly />
                </label>
                <label>
                    이메일
                    <input value={form.email ?? "미등록"} readOnly />
                </label>
                <label>
                    닉네임
                    <input name="nickname" value={form.nickname} onChange={change} readOnly={withdrawn} required minLength={2} maxLength={20} />
                </label>
                <label>
                    권한
                    {roleFixed ? (
                        <input value="관리자 (변경 불가)" readOnly />
                    ) : (
                        <select name="role" value={form.role} onChange={change} disabled={withdrawn}>
                            <option value="USER">회원</option>
                            <option value="ADMIN">관리자</option>
                        </select>
                    )}
                </label>
                <label>
                    상태
                    {withdrawn ? (
                        <input value="탈퇴 (변경 불가)" readOnly />
                    ) : roleFixed ? (
                        <input value="정상 (변경 불가)" readOnly />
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
                {/* 관리자 본인 정보에서는 숨김 (본인을 강제 로그아웃하지 않도록) */}
                {form.memberId !== user.memberId && (
                    <button type="button" className="danger" onClick={revokeAll} disabled={busy || !tokens.length}>
                        강제 로그아웃
                    </button>
                )}
            </div>
            {canWithdraw && (
                <div className="section withdraw">
                    <h2>회원 탈퇴 처리</h2>
                    <button type="button" className="danger" onClick={withdrawMember} disabled={busy}>
                        탈퇴 처리
                    </button>
                </div>
            )}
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
