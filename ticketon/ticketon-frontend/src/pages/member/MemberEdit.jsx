import { useState, useEffect } from "react";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import {
    api, errorText, sendCode, confirmCode, formatPhone, formatDateTime, notice, contactFormatError,
    PASSWORD_PATTERN, PHONE_PATTERN,
} from "../../api/api";
import "../admin/Admin.css";
import "./Member.css";
import AdminPointPanel from "../admin/AdminPointPanel";
import AdminMemberSummary from "../admin/AdminMemberSummary";
import AddressField from "./AddressField";

/*
<MemberEdit />       → 회원정보 수정 (일반 회원): 닉네임·이메일·휴대폰(변경 시 인증), 비밀번호 변경, 회원 탈퇴
                       입력 오류·진행 안내는 폼 아래에, 완료(저장·변경·탈퇴 처리)는 알림창, 위험 동작 전에는 확인창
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
    zipCode: m.zipCode ?? "",
    address: m.address ?? "",
    addressDetail: m.addressDetail ?? "",
    marketingAgreed: Boolean(m.marketingAgreed),
    marketingAgreedAt: m.marketingAgreedAt ?? null,
});

const ZIP_REGEX = /^\d{5}$/;

function MyEdit() {
    const update = useAuth((s) => s.update);
    const logout = useAuth((s) => s.logout);
    const isAdmin = useAuth((s) => s.user?.role === "ADMIN");

    const [form, setForm] = useState(null); // { id, nickname, email, originEmail, phone, originPhone }
    // 새로 등록·변경한 이메일/휴대폰의 인증 완료 여부
    const [verified, setVerified] = useState({ EMAIL: false, SMS: false });
    const [loadError, setLoadError] = useState("");
    const [busy, setBusy] = useState(false);
    // 입력 오류·진행 안내는 각 폼 아래에 표시 (완료·위험 동작만 알림창)
    const [message, setMessage] = useState("");

    const [pw, setPw] = useState({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
    const [pwMessage, setPwMessage] = useState("");

    const [withdrawPw, setWithdrawPw] = useState("");
    const [withdrawMessage, setWithdrawMessage] = useState("");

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
            <section className="panel member">
                <Message text={loadError || notice.info("불러오는 중…")} />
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
        setMessage("");
        const nickname = form.nickname.trim();
        if (nickname.length < 2 || nickname.length > 20) {
            setMessage("닉네임은 2~20자로 입력해주세요.");
            return;
        }
        if (emailValue && !EMAIL_REGEX.test(emailValue)) {
            setMessage("올바른 이메일 형식이 아닙니다.");
            return;
        }
        if (phoneDigits && !PHONE_REGEX.test(phoneDigits)) {
            setMessage("휴대폰 번호 형식이 올바르지 않습니다. (예: 010-1234-5678)");
            return;
        }
        const zipCode = form.zipCode.trim();
        const address = form.address.trim();
        const addressDetail = form.addressDetail.trim();
        if (zipCode && !ZIP_REGEX.test(zipCode)) {
            setMessage("우편번호는 숫자 5자리입니다. 주소 검색으로 입력해 주세요.");
            return;
        }
        if (!address && (zipCode || addressDetail)) {
            setMessage("기본 주소를 입력해 주세요. 상세 주소만 저장할 수는 없습니다.");
            return;
        }
        // 마지막 남은 연락처 삭제 방지 (처음부터 둘 다 없는 관리자 계정은 예외)
        if (!emailValue && !phoneDigits && (form.originEmail || form.originPhone)) {
            setMessage("이메일과 휴대폰 번호 중 하나는 등록되어 있어야 합니다.");
            return;
        }
        if (emailChanged && !verified.EMAIL) {
            setMessage(form.originEmail
                ? "이메일을 변경하려면 이메일 인증을 완료해주세요."
                : "이메일을 등록하려면 이메일 인증을 완료해주세요.");
            return;
        }
        if (phoneChanged && !verified.SMS) {
            setMessage(form.originPhone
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
                // 주소는 선택. 빈 값으로 보내면 삭제된다
                zipCode,
                address,
                addressDetail,
                // 마케팅 정보 수신 동의 (선택) — 바꾸면 동의 일시가 새로 기록된다
                marketingAgreed: form.marketingAgreed,
            });
            setForm(toForm(data.data));
            setVerified({ EMAIL: false, SMS: false });
            update(data.data);
            setMessage("");
            alert("저장되었습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // PATCH /api/members/me/password { currentPassword, newPassword } → 다른 기기는 로그아웃
    async function changePassword(e) {
        e.preventDefault();
        setPwMessage("");
        if (!pw.currentPassword) {
            setPwMessage("현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!new RegExp(`^${PASSWORD_PATTERN}$`).test(pw.newPassword)) {
            setPwMessage("새 비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~20자로 입력해주세요.");
            return;
        }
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
            setPwMessage("");
            alert("비밀번호를 변경했습니다. 다른 기기에서는 로그아웃됩니다.");
        } catch (e) {
            setPwMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // POST /api/members/me/withdrawal { password }
    async function withdraw(e) {
        e.preventDefault();
        setWithdrawMessage("");
        if (!withdrawPw) {
            setWithdrawMessage("탈퇴하려면 현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!window.confirm("정말 탈퇴하시겠습니까? 포인트와 선호 장르 정보가 모두 사라집니다.")) {
            return;
        }
        setBusy(true);
        try {
            await api.post("/members/me/withdrawal", { password: withdrawPw });
            alert("탈퇴가 완료되었습니다. 그동안 이용해 주셔서 감사합니다.");
            // 로그아웃 상태로 홈을 새로 연다.
            // (navigate 로 이동하면 로그아웃이 먼저 반영돼 로그인 필요 페이지 규칙에 따라 /login 으로 튕길 수 있음)
            logout();
            window.location.replace("/");
        } catch (e) {
            setWithdrawMessage(errorText(e));
            setBusy(false);
        }
    }

    return (
        <section className="panel wide member">
            <h1>회원정보 수정</h1>
            <div className="member-grid">
                <div className="member-card">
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
                            onMessage={setMessage}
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
                            onMessage={setMessage}
                        />
                        <AddressField
                            zipCode={form.zipCode}
                            address={form.address}
                            addressDetail={form.addressDetail}
                            onChange={(next) => setForm({ ...form, ...next })}
                            onMessage={setMessage}
                        />
                        <label className="member-check">
                            <input
                                type="checkbox"
                                checked={form.marketingAgreed}
                                onChange={(e) => setForm({ ...form, marketingAgreed: e.target.checked })}
                            />
                            <span>
                                마케팅 정보 수신 동의 (선택)
                                <small>
                                    {form.marketingAgreedAt
                                        ? `${String(form.marketingAgreedAt).slice(0, 10)} 동의 · 공연 소식과 할인 혜택을 이메일·문자로 받아요.`
                                        : "공연 소식과 할인 혜택을 이메일·문자로 받아요."}
                                </small>
                            </span>
                        </label>
                        <Message text={message} />
                        <button disabled={busy}>저장</button>
                    </form>
                </div>
                <div className="member-card">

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
                        <Message text={pwMessage} />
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
                            <Message text={withdrawMessage} />
                            <button className="danger" disabled={busy}>
                                탈퇴하기
                            </button>
                        </form>
                    )}
                </div>
            </div>
        </section>
    );
}

/*
이메일 / 휴대폰 번호 입력 + (값이 바뀌었으면) 인증번호 받기 → 확인. 안내·오류는 onMessage 로 폼 아래에 표시
type: "EMAIL" → email-change,  "SMS" → phone-change
*/
function ContactField({ type, value, onChange, target, changed, verified, onVerified, onMessage }) {
    const [sent, setSent] = useState(false);
    const [code, setCode] = useState("");
    const isEmail = type === "EMAIL";

    async function send() {
        onMessage("");
        const formatError = contactFormatError(type, target);
        if (formatError) {
            onMessage(formatError);
            return;
        }
        try {
            await sendCode(isEmail ? "email-change" : "phone-change", type, target);
            setSent(true);
            onMessage(notice.info(isEmail
                ? "인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)"
                : "인증번호를 문자로 보냈습니다. (5분 이내 입력)"));
        } catch (e) {
            onMessage(errorText(e));
        }
    }

    async function confirm() {
        onMessage("");
        try {
            await confirmCode(type, target, code);
            onVerified();
            onMessage(notice.success(isEmail ? "이메일 인증이 완료되었습니다." : "휴대폰 인증이 완료되었습니다."));
        } catch (e) {
            onMessage(errorText(e));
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
const STATUS_TEXT = { ACTIVE: "정상", SUSPENDED: "정지", DORMANT: "휴면", WITHDRAWN: "탈퇴" };
// 상태 → 뱃지 색 (Admin.css 공용 뱃지: 정상은 기본, 정지는 빨간 테두리, 탈퇴는 흐리게)
const STATUS_BADGE = { SUSPENDED: "status-waiting", DORMANT: "status-expired", WITHDRAWN: "badge-hidden" };

function AdminEdit() {
    const { memberId } = useParams();
    const user = useAuth((s) => s.user);
    const update = useAuth((s) => s.update);

    const [form, setForm] = useState(null); // MemberDto
    const [tokens, setTokens] = useState([]); // RefreshTokenDto[] (로그인 기기)
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const [showTokens, setShowTokens] = useState(false); // 로그인 기기 목록 펼침 여부 (처음엔 접어 둠)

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
            setMessage("");
            alert("저장되었습니다.");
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
            setMessage("");
            alert("모든 기기에서 로그아웃시켰습니다.");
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
            setMessage("");
            alert("탈퇴 처리되었습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    if (!form) {
        return (
            <section className="admin-page">
                <p className="admin-breadcrumb">관리자 › 회원 › 회원 관리</p>
                <div className="admin-page-header">
                    <h1>회원 상세 / 수정</h1>
                </div>
                <div className="admin-card">
                    <p className={`admin-empty ${message ? "admin-error" : ""}`}>{message || "불러오는 중..."}</p>
                </div>
            </section>
        );
    }

    const withdrawn = form.status === "WITHDRAWN";
    // 권한·상태 고정: 최고 관리자 계정, 또는 로그인한 관리자 본인 (서버에서도 막음)
    const roleFixed = form.id === SUPER_ADMIN_ID || form.memberId === user.memberId;
    // 탈퇴 처리 가능: 탈퇴 전 + 일반 회원(관리자 계정은 권한을 먼저 회원으로 변경) + 본인 아님
    const canWithdraw = !withdrawn && form.role === "USER" && form.memberId !== user.memberId;

    /* 공연 관리 화면과 같은 구성: 왼쪽 정보·수정 카드 + 오른쪽 로그인 기기·탈퇴 처리 카드 */
    return (
        <section className="admin-page">
            <p className="admin-breadcrumb">
                관리자 › 회원 › <Link to="/admin/members">회원 관리</Link> › 회원 상세
            </p>
            <div className="admin-page-header">
                <h1>회원 상세 / 수정</h1>
                <div className="admin-page-actions">
                    {/* 이 회원의 예매만 보기 (관리자 예매 관리 화면, 회원 번호로 정확히 거름) */}
                    <Link
                        className="admin-btn admin-btn-outline admin-btn-lg"
                        to={`/admin/bookings?memberId=${form.memberId}&member=${encodeURIComponent(form.id)}`}
                    >
                        예매 내역
                    </Link>
                    <Link className="admin-btn admin-btn-lg" to="/admin/members">
                        목록으로
                    </Link>
                </div>
            </div>

            <div className="admin-split member-admin">
                {/* 왼쪽: 회원 정보 + 수정 → 그 아래 활동 요약 */}
                <div className="member-admin-main">
                {/* 회원 정보 + 수정 */}
                <div className="admin-card">
                    <div className="admin-card-header">
                        <h2 className="admin-card-title">
                            {form.nickname}
                            <small>{form.id}</small>
                        </h2>
                        <span className={`admin-badge ${STATUS_BADGE[form.status] ?? ""}`}>{STATUS_TEXT[form.status]}</span>
                    </div>
                    <div className="admin-card-body">
                        <dl className="admin-dl member-admin-summary">
                            <dt>휴대폰</dt>
                            <dd>{form.phone ? formatPhone(form.phone) : "미등록"}</dd>
                            <dt>포인트</dt>
                            <dd>{(form.pointBalance ?? 0).toLocaleString()} P</dd>
                            <dt>가입일</dt>
                            <dd>{formatDateTime(form.createdAt)}</dd>
                            <dt>최근 로그인</dt>
                            <dd>{formatDateTime(form.lastLoginAt)}</dd>
                            <dt>주소</dt>
                            <dd className="member-admin-summary__wide">
                                {form.address
                                    ? `${form.zipCode ? `(${form.zipCode}) ` : ""}${form.address}${form.addressDetail ? ` ${form.addressDetail}` : ""}`
                                    : "미등록"}
                            </dd>
                        </dl>

                        <form className="admin-form" onSubmit={save}>
                            <div className="admin-form-row">
                                <label>
                                    회원 번호
                                    <input value={form.memberId} readOnly />
                                </label>
                                <label>
                                    아이디
                                    <input value={form.id} readOnly />
                                </label>
                            </div>
                            <div className="admin-form-row">
                                <label>
                                    이메일
                                    <input value={form.email ?? "미등록"} readOnly />
                                </label>
                                <label>
                                    닉네임
                                    <input name="nickname" value={form.nickname} onChange={change} readOnly={withdrawn} required minLength={2} maxLength={20} />
                                </label>
                            </div>
                            <div className="admin-form-row">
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
                                            {/* 휴면은 1년 미접속 시 자동 전환. 관리자가 정상으로 풀거나 직접 휴면 처리할 수 있다 */}
                                            <option value="DORMANT">휴면</option>
                                        </select>
                                    )}
                                </label>
                            </div>
                            <p className="admin-form-help">권한이나 상태를 바꾸면 그 회원은 모든 기기에서 로그아웃됩니다.</p>
                            {message && (
                                <p className="admin-message admin-error" role="alert">
                                    {message}
                                </p>
                            )}
                            {!withdrawn && (
                                <div className="member-admin-save">
                                    <button className="admin-btn admin-btn-primary admin-btn-lg" disabled={busy}>
                                        {busy ? "저장 중..." : "저장"}
                                    </button>
                                </div>
                            )}
                        </form>
                    </div>
                </div>

                    {/* 활동 요약: 예매·결제·문의 숫자 (관리자 코드, 데이터는 카드가 따로 불러옴) */}
                    <AdminMemberSummary memberId={form.memberId} loginId={form.id} />
                </div>

                {/* 오른쪽: 로그인 기기 · 탈퇴 처리 */}
                <div className="member-admin-side">
                    <div className="admin-card">
                        <div className="admin-card-header">
                            <h2 className="admin-card-title">
                                로그인 기기<small>{tokens.length}대</small>
                            </h2>
                            <div className="member-admin-token-actions">
                                {/* 기기 목록은 접어 두고, 보기를 눌렀을 때만 펼침 */}
                                {tokens.length > 0 && (
                                    <button
                                        type="button"
                                        className="admin-btn admin-btn-text"
                                        onClick={() => setShowTokens((v) => !v)}
                                        aria-expanded={showTokens}
                                    >
                                        {showTokens ? "접기" : "보기"}
                                    </button>
                                )}
                                {/* 관리자 본인 정보에서는 숨김 (본인을 강제 로그아웃하지 않도록) */}
                                {form.memberId !== user.memberId && (
                                    <button type="button" className="admin-btn member-admin-danger" onClick={revokeAll} disabled={busy || !tokens.length}>
                                        강제 로그아웃
                                    </button>
                                )}
                            </div>
                        </div>
                        {tokens.length === 0 ? (
                            <p className="admin-empty">로그인한 기기가 없습니다.</p>
                        ) : (
                            showTokens && (
                                <ul className="member-admin-tokens">
                                    {tokens.map((t) => (
                                        <li key={t.refreshTokenId}>
                                            <span>로그인 {formatDateTime(t.createdAt)}</span>
                                            <span>만료 {formatDateTime(t.expiresAt)}</span>
                                        </li>
                                    ))}
                                </ul>
                            )
                        )}
                    </div>

                    {/* 포인트 지급·회수 (5번 정연서) */}
                    <AdminPointPanel
                        memberId={form.memberId}
                        disabled={withdrawn}
                        onBalanceChange={(pointBalance) => setForm((prev) => ({ ...prev, pointBalance }))}
                    />

                    {canWithdraw && (
                        <div className="admin-card">
                            <div className="admin-card-header">
                                <h2 className="admin-card-title">회원 탈퇴 처리</h2>
                            </div>
                            <div className="admin-card-body">
                                <p className="admin-form-help">
                                    이메일·휴대폰·선호 장르가 삭제되고 모든 기기에서 로그아웃되며, 되돌릴 수 없습니다.
                                </p>
                                <button type="button" className="admin-btn admin-btn-lg member-admin-danger member-admin-withdraw" onClick={withdrawMember} disabled={busy}>
                                    탈퇴 처리
                                </button>
                            </div>
                        </div>
                    )}
                </div>
            </div>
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
