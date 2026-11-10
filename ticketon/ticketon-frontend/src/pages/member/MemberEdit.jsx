import { useState, useEffect } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import {
    errorText, formatPhone, formatDateTime, notice, contactFormatError,
    PASSWORD_PATTERN, PHONE_PATTERN, NAME_PATTERN, nameError,
} from "../../api/api";
import { confirmCode, sendCode } from "../../services/authService";
import {
    changePassword as changePasswordRequest, getMember, getMemberTokens, getMyInfo, purgeMember as purgeMemberRequest,
    revokeMemberTokens, updateMember, updateMyInfo, withdraw as withdrawRequest,
    withdrawMember as withdrawMemberRequest,
} from "../../services/memberService";
import "../admin/Admin.css";
import "./Member.css";
import AdminPointPanel from "../admin/AdminPointPanel";
import AdminMemberSummary from "../admin/AdminMemberSummary";
import AddressField from "./AddressField";
import WithdrawalNotice from "./WithdrawalNotice";
import ErrorPage from "../../components/common/ErrorPage";
import { errorPageStatus, errorRequestId } from "../../components/common/errorPageStatus";
import FieldError from "../../components/common/FieldError";
import useFieldErrors from "../../hooks/useFieldErrors";
import ClearableInput from "../../components/common/ClearableInput";
import PasswordCheck from "./PasswordCheck";

/*
<MemberEdit />       → 회원정보 수정 (일반 회원): 이름·이메일·휴대폰(변경 시 인증), 비밀번호 변경, 회원 탈퇴
                       들어갈 때마다 비밀번호를 한 번 더 확인한다 (PasswordCheck)
                       입력 오류·진행 안내는 폼 아래에, 완료(저장·변경·탈퇴 처리)는 알림창, 위험 동작 전에는 확인창
<MemberEdit admin /> → 회원 상세 / 수정 (관리자): 권한·상태(이름은 보기만), 로그인 기기, 강제 로그아웃, 탈퇴 처리
*/
export default function MemberEdit({ admin = false }) {
    return admin ? <AdminEdit /> : <VerifiedMyEdit />;
}

// 비밀번호를 다시 확인한 뒤에만 회원정보 수정 화면을 보여 준다
// 확인 결과는 이 화면에 있는 동안만 기억한다 → 다른 곳에 갔다가 다시 들어오거나 새로고침하면 다시 묻는다
function VerifiedMyEdit() {
    const [verified, setVerified] = useState(false);
    return verified ? <MyEdit /> : <PasswordCheck onVerified={() => setVerified(true)} />;
}

/* ===================== 일반 회원 ===================== */

// 저장 전 형식 확인 (알림창으로 안내하기 위해 브라우저 기본 검사 대신 사용)
const EMAIL_REGEX = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PHONE_REGEX = /^01[0-9]{8,9}$/;

// 서버 응답(MemberDto) → 회원정보 수정 화면 상태
const toForm = (m) => ({
    id: m.id,
    name: m.name,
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

// 내 정보 수정 폼에서 칸 아래에 서버 검증 메시지를 보여 줄 수 있는 항목
const INFO_FIELDS = ["name", "email", "phone", "zipCode", "address", "addressDetail"];

function MyEdit() {
    const update = useAuth((s) => s.update);
    const navigate = useNavigate();
    const logout = useAuth((s) => s.logout);
    const isAdmin = useAuth((s) => s.user?.role === "ADMIN");

    const [form, setForm] = useState(null); // { id, name, email, originEmail, phone, originPhone }
    // 새로 등록·변경한 이메일/휴대폰의 인증 완료 여부
    const [verified, setVerified] = useState({ EMAIL: false, SMS: false });
    const [loadError, setLoadError] = useState(null); // 불러오기 실패 (axios 오류) → 에러 화면
    const [reloadKey, setReloadKey] = useState(0); // 에러 화면 '다시 시도' → 내 정보만 다시 불러온다
    const [busy, setBusy] = useState(false);
    // 입력 오류·진행 안내는 각 폼 아래에 표시 (완료·위험 동작만 알림창)
    const [message, setMessage] = useState("");

    const [pw, setPw] = useState({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
    const [pwMessage, setPwMessage] = useState("");

    const [withdrawPw, setWithdrawPw] = useState("");
    const [withdrawAgree, setWithdrawAgree] = useState(false); // 탈퇴 안내(1년 보관 등) 확인
    const [withdrawMessage, setWithdrawMessage] = useState("");
    // 칸별 오류 (화면 검사 + 서버 INVALID_INPUT) — 폼마다 따로
    const infoErrors = useFieldErrors();
    const pwErrors = useFieldErrors();
    const withdrawErrors = useFieldErrors();

    useEffect(() => {
        let live = true;
        getMyInfo()
            .then((r) => {
                if (live) {
                    setForm(toForm(r.data.data));
                }
            })
            .catch((e) => {
                if (live) {
                    setLoadError(e);
                }
            });
        return () => {
            live = false;
        };
    }, [reloadKey]);

    if (!form) {
        // 서버 오류·연결 실패면 에러 화면, 그 밖의 오류는 문구로
        const failed = loadError && errorPageStatus(loadError);
        if (failed) {
            return (
                <ErrorPage
                    status={failed}
                    requestId={errorRequestId(loadError)}
                    onRetry={() => {
                        setLoadError(null);
                        setReloadKey((k) => k + 1);
                    }}
                />
            );
        }
        return (
            <section className="panel member">
                <Message text={loadError ? errorText(loadError) : notice.info("불러오는 중…")} />
            </section>
        );
    }

    const emailValue = form.email.trim().toLowerCase();
    const phoneDigits = form.phone.replace(/\D/g, "");
    // 비우면 삭제, 값이 바뀌었으면 인증 필요
    const emailChanged = emailValue !== "" && emailValue !== form.originEmail;
    const phoneChanged = phoneDigits !== "" && phoneDigits !== form.originPhone;

    const change = (e) => {
        infoErrors.clear(e.target.name);
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });
    };
    // 주소에서 첫 번째로 오류가 난 칸 (우편번호 → 기본 주소 → 상세 주소)
    const addressErrorField = ["zipCode", "address", "addressDetail"].find((name) => infoErrors.errors[name]);

    /*
    PATCH /api/members/me { name, email, phone } — 빈 값은 삭제
    저장 전 확인 (상황별 알림)
    1) 이메일·휴대폰을 모두 비움        → 둘 중 하나는 등록
    2) 이메일을 입력만 하고 인증 안 함  → 이메일 인증 요청
    3) 휴대폰을 입력만 하고 인증 안 함  → 휴대폰 인증 요청
    */
    async function save(e) {
        e.preventDefault();
        setMessage("");
        const name = form.name.trim();
        const nameMessage = nameError(name);
        if (nameMessage) {
            infoErrors.show("name", nameMessage);
            return;
        }
        if (emailValue && !EMAIL_REGEX.test(emailValue)) {
            infoErrors.show("email", "올바른 이메일 형식이 아닙니다.");
            return;
        }
        if (phoneDigits && !PHONE_REGEX.test(phoneDigits)) {
            infoErrors.show("phone", "휴대폰 번호 형식이 올바르지 않습니다. (예: 010-1234-5678)");
            return;
        }
        const zipCode = form.zipCode.trim();
        const address = form.address.trim();
        const addressDetail = form.addressDetail.trim();
        if (zipCode && !ZIP_REGEX.test(zipCode)) {
            infoErrors.show("zipCode", "우편번호는 숫자 5자리입니다. 주소 검색으로 입력해 주세요.");
            return;
        }
        if (!address && (zipCode || addressDetail)) {
            infoErrors.show("address", "기본 주소를 입력해 주세요. 상세 주소만 저장할 수는 없습니다.");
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
            const { data } = await updateMyInfo({
                name: form.name,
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
            infoErrors.clear();
            alert("저장되었습니다.");
            if (!isAdmin) navigate("/mypage"); // 관리자는 이 화면이 마이페이지
        } catch (e) {
            setMessage(infoErrors.setFrom(e, INFO_FIELDS) ? "" : errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // PATCH /api/members/me/password { currentPassword, newPassword } → 다른 기기는 로그아웃
    async function changePassword(e) {
        e.preventDefault();
        setPwMessage("");
        if (!pw.currentPassword) {
            pwErrors.show("currentPassword", "현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!new RegExp(`^${PASSWORD_PATTERN}$`).test(pw.newPassword)) {
            pwErrors.show("newPassword", "새 비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~20자로 입력해주세요.");
            return;
        }
        if (pw.newPassword !== pw.newPasswordConfirm) {
            pwErrors.show("newPasswordConfirm", "새 비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        setBusy(true);
        try {
            await changePasswordRequest({
                currentPassword: pw.currentPassword,
                newPassword: pw.newPassword,
            });
            setPw({ currentPassword: "", newPassword: "", newPasswordConfirm: "" });
            setPwMessage("");
            alert("비밀번호를 변경했습니다. 다른 기기에서는 로그아웃됩니다.");
            if (!isAdmin) navigate("/mypage");
        } catch (e) {
            setPwMessage(pwErrors.setFrom(e, ["currentPassword", "newPassword"]) ? "" : errorText(e));
        } finally {
            setBusy(false);
        }
    }

    // POST /api/members/me/withdrawal { password }
    async function withdraw(e) {
        e.preventDefault();
        setWithdrawMessage("");
        if (!withdrawAgree) {
            setWithdrawMessage("탈퇴 안내 사항을 확인하고 동의해 주세요.");
            return;
        }
        if (!withdrawPw) {
            withdrawErrors.show("password", "탈퇴하려면 현재 비밀번호를 입력해주세요.");
            return;
        }
        if (!window.confirm("정말 탈퇴하시겠습니까?\n회원정보는 1년간 보관 후 파기되며, 보유 포인트는 사라지고 되돌릴 수 없습니다.")) {
            return;
        }
        setBusy(true);
        try {
            await withdrawRequest(withdrawPw);
            alert("탈퇴가 완료되었습니다. 그동안 이용해 주셔서 감사합니다.\n회원정보는 1년간 보관 후 파기됩니다. 즉시 파기를 원하시면 고객센터 이메일로 요청해 주세요.");
            // 로그아웃 상태로 홈을 새로 연다.
            // (navigate 로 이동하면 로그아웃이 먼저 반영돼 로그인 필요 페이지 규칙에 따라 /login 으로 튕길 수 있음)
            logout();
            window.location.replace("/");
        } catch (e) {
            setWithdrawMessage(withdrawErrors.setFrom(e, ["password"]) ? "" : errorText(e));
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
                            이름
                            <ClearableInput name="name" value={form.name} onChange={change} required minLength={2} maxLength={20}
                                   pattern={NAME_PATTERN} title="한글 또는 영문 2~20자 (숫자·공백·특수문자 불가)"
                                   aria-invalid={Boolean(infoErrors.errors.name)} />
                            <FieldError message={infoErrors.errors.name} />
                        </label>
                        <ContactField
                            key={`EMAIL-${form.originEmail}`}
                            type="EMAIL"
                            value={form.email}
                            onChange={(value) => {
                                setForm({ ...form, email: value });
                                setVerified({ ...verified, EMAIL: false });
                                infoErrors.clear("email");
                            }}
                            error={infoErrors.errors.email}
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
                                infoErrors.clear("phone");
                            }}
                            error={infoErrors.errors.phone}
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
                            onChange={(next) => {
                                setForm({ ...form, ...next });
                                ["zipCode", "address", "addressDetail"].forEach((name) => infoErrors.clear(name));
                            }}
                            onMessage={setMessage}
                            error={addressErrorField && infoErrors.errors[addressErrorField]}
                            errorField={addressErrorField}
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
                            <ClearableInput
                                type="password"
                                value={pw.currentPassword}
                                onChange={(e) => { setPw({ ...pw, currentPassword: e.target.value }); pwErrors.clear("currentPassword"); }}
                                required
                                autoComplete="current-password"
                                aria-invalid={Boolean(pwErrors.errors.currentPassword)}
                            />
                            <FieldError message={pwErrors.errors.currentPassword} />
                        </label>
                        <label>
                            새 비밀번호
                            <ClearableInput
                                type="password"
                                value={pw.newPassword}
                                onChange={(e) => { setPw({ ...pw, newPassword: e.target.value }); pwErrors.clear("newPassword"); }}
                                required
                                pattern={PASSWORD_PATTERN}
                                title="영문, 숫자, 특수문자를 모두 포함해 8~20자"
                                autoComplete="new-password"
                                aria-invalid={Boolean(pwErrors.errors.newPassword)}
                            />
                            <FieldError message={pwErrors.errors.newPassword} />
                        </label>
                        <label>
                            새 비밀번호 확인
                            <ClearableInput
                                type="password"
                                value={pw.newPasswordConfirm}
                                onChange={(e) => { setPw({ ...pw, newPasswordConfirm: e.target.value }); pwErrors.clear("newPasswordConfirm"); }}
                                required
                                autoComplete="new-password"
                                aria-invalid={Boolean(pwErrors.errors.newPasswordConfirm)}
                            />
                            <FieldError message={pwErrors.errors.newPasswordConfirm} />
                        </label>
                        <Message text={pwMessage} />
                        <button disabled={busy}>비밀번호 변경</button>
                    </form>

                    {/* 관리자 계정은 탈퇴할 수 없다 (서버에서도 막음) */}
                    {!isAdmin && (
                        <form className="withdraw" onSubmit={withdraw} noValidate>
                            <h2>회원 탈퇴</h2>
                            <WithdrawalNotice withdraw />
                            <label className="member-check withdraw-agree">
                                <input
                                    type="checkbox"
                                    checked={withdrawAgree}
                                    onChange={(e) => setWithdrawAgree(e.target.checked)}
                                />
                                <span>위 안내 사항을 확인했으며 탈퇴에 동의합니다.</span>
                            </label>
                            <label>
                                현재 비밀번호
                                <ClearableInput
                                    type="password"
                                    required
                                    value={withdrawPw}
                                    onChange={(e) => { setWithdrawPw(e.target.value); withdrawErrors.clear("password"); }}
                                    autoComplete="current-password"
                                    aria-invalid={Boolean(withdrawErrors.errors.password)}
                                />
                            </label>
                            {/* 칸 안이 아니라 폼 바로 아래 줄에 둔다 (비밀번호 칸 옆 [탈퇴하기] 버튼 높이가 어긋나지 않게) */}
                            <FieldError message={withdrawErrors.errors.password} />
                            <Message text={withdrawMessage} />
                            <button className="danger" disabled={busy || !withdrawAgree}>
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
function ContactField({ type, value, onChange, target, changed, verified, onVerified, onMessage, error }) {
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
                    <ClearableInput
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
                        aria-invalid={Boolean(error)}
                    />
                    {changed && !verified && (
                        <button type="button" className="secondary" onClick={send}>
                            {sent ? "재전송" : "인증번호 받기"}
                        </button>
                    )}
                </span>
                <FieldError message={error} />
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
const STATUS_TEXT = { ACTIVE: "정상", SUSPENDED: "정지", WITHDRAWN: "탈퇴" };
// 상태 → 뱃지 색 (Admin.css 공용 뱃지: 정상은 기본, 정지는 빨간 테두리, 탈퇴는 흐리게)
const STATUS_BADGE = { SUSPENDED: "status-waiting", WITHDRAWN: "badge-hidden" };

// 탈퇴 회원 개인정보 파기 예정일 = 탈퇴일 + 1년 (백엔드 app.member.withdrawn-retention-days 와 같게)
function purgeDueDate(withdrawnAt) {
    if (!withdrawnAt) {
        return null;
    }
    const d = new Date(withdrawnAt);
    if (Number.isNaN(d.getTime())) {
        return null;
    }
    d.setFullYear(d.getFullYear() + 1);
    const pad = (n) => String(n).padStart(2, "0");
    return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`;
}

function AdminEdit() {
    const { memberId } = useParams();
    // [목록으로]: 회원 목록에서 들어왔으면 그때 보던 목록(검색어·상태·페이지)으로, 아니면 처음 목록
    const { state } = useLocation();
    const listUrl = typeof state?.listUrl === "string" && state.listUrl.startsWith("/admin/members")
        ? state.listUrl
        : "/admin/members";
    const user = useAuth((s) => s.user);
    const update = useAuth((s) => s.update);

    const [form, setForm] = useState(null); // MemberDto
    const [tokens, setTokens] = useState([]); // RefreshTokenDto[] (로그인 기기)
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const [showTokens, setShowTokens] = useState(false); // 로그인 기기 목록 펼침 여부 (처음엔 접어 둠)
    const [loadError, setLoadError] = useState(null); // 회원 조회 실패 → 없는 회원·서버 오류면 에러 화면
    const [reloadKey, setReloadKey] = useState(0); // 에러 화면 '다시 시도' → 회원 정보만 다시 불러온다
    const fieldErrors = useFieldErrors(); // 저장할 때 서버 검증 오류(INVALID_INPUT) 칸별 메시지

    useEffect(() => {
        let live = true;
        Promise.all([getMember(memberId), getMemberTokens(memberId)])
            .then(([m, t]) => {
                if (live) {
                    setForm(m.data.data);
                    setTokens(t.data.data);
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
    }, [memberId, reloadKey]);

    const change = (e) => {
        fieldErrors.clear(e.target.name);
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });
    };

    // PUT /api/admin/members/{id} { role, status } (이름은 관리자가 바꿀 수 없음) → 권한·상태가 바뀌면 그 회원은 강제 로그아웃
    async function save(e) {
        e.preventDefault();
        setBusy(true);
        try {
            const { data } = await updateMember(memberId, {
                role: form.role,
                status: form.status,
            });
            setForm(data.data);
            if (data.data.memberId === user.memberId) {
                update(data.data);
            }
            const t = await getMemberTokens(memberId);
            setTokens(t.data.data);
            setMessage("");
            fieldErrors.clear();
            alert("저장되었습니다.");
        } catch (e) {
            setMessage(fieldErrors.setFrom(e, ["role", "status"]) ? "" : errorText(e));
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
            await revokeMemberTokens(memberId);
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
            `${form.name}(${form.id}) 회원을 탈퇴 처리할까요?\n` +
            "모든 기기에서 로그아웃되고 되돌릴 수 없습니다. 회원정보는 1년간 보관 후 자동 파기됩니다.")) {
            return;
        }
        setBusy(true);
        try {
            const { data } = await withdrawMemberRequest(memberId);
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

    // POST /api/admin/members/{id}/purge → 탈퇴 회원 개인정보 즉시 파기 (회원의 파기 요청 처리, 되돌릴 수 없음)
    async function purgeMember() {
        if (!window.confirm(
            `${form.name}(${form.id}) 회원의 개인정보를 지금 파기할까요?\n` +
            "이메일·휴대폰·주소·이름·선호 장르가 삭제되며 되돌릴 수 없습니다. (예매·결제 기록은 법정 보관)")) {
            return;
        }
        setBusy(true);
        try {
            const { data } = await purgeMemberRequest(memberId);
            setForm(data.data);
            setMessage("");
            alert("개인정보를 파기했습니다.");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    if (!form) {
        const failed = loadError && errorPageStatus(loadError);
        if (failed) {
            return (
                <ErrorPage
                    status={failed}
                    admin
                    title={failed === "404" ? "회원을 찾을 수 없어요" : undefined}
                    description={failed === "404" ? "없는 회원 번호이거나 삭제된 회원이에요. 회원 목록에서 다시 찾아 주세요." : undefined}
                    requestId={errorRequestId(loadError)}
                    actions={failed === "404" ? [{ label: "회원 목록으로", to: listUrl }] : undefined}
                    onRetry={() => {
                        setLoadError(null);
                        setMessage("");
                        setReloadKey((k) => k + 1);
                    }}
                />
            );
        }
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
                관리자 › 회원 › <Link to={listUrl}>회원 관리</Link> › 회원 상세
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
                    <Link className="admin-btn admin-btn-lg" to={listUrl}>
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
                            {form.name}
                            <small>{form.id}</small>
                        </h2>
                        <div className="member-admin-status">
                            {/* 관리자가 마지막으로 상태를 바꾼 기록 (시각 · 관리자 아이디) */}
                            {form.statusChangedAt && (
                                <span className="member-admin-status__log">
                                    {formatDateTime(form.statusChangedAt)} · {form.statusChangedBy ?? "관리자"} 변경
                                </span>
                            )}
                            <span className={`admin-badge ${STATUS_BADGE[form.status] ?? ""}`}>{STATUS_TEXT[form.status]}</span>
                        </div>
                    </div>
                    <div className="admin-card-body">
                        <dl className="admin-dl member-admin-summary">
                            <dt>휴대폰</dt>
                            <dd>{form.phone ? formatPhone(form.phone) : "미등록"}</dd>
                            <dt>포인트</dt>
                            <dd>{(form.pointBalance ?? 0).toLocaleString()} P</dd>
                            <dt>가입일</dt>
                            <dd>{formatDateTime(form.createdAt)}</dd>
                            <dt>약관 동의</dt>
                            <dd>
                                {form.termsAgreedAt
                                    ? `${formatDateTime(form.termsAgreedAt)} (이용약관·개인정보·만 14세 이상)`
                                    : "기록 없음 (동의 이력 저장 전 가입)"}
                            </dd>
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
                                    이름
                                    <input value={form.name} readOnly />
                                </label>
                            </div>
                            <div className="admin-form-row">
                                <label>
                                    권한
                                    {roleFixed ? (
                                        <input value="관리자 (변경 불가)" readOnly />
                                    ) : (
                                        <select name="role" value={form.role} onChange={change} disabled={withdrawn}
                                                aria-invalid={Boolean(fieldErrors.errors.role)}>
                                            <option value="USER">회원</option>
                                            <option value="ADMIN">관리자</option>
                                        </select>
                                    )}
                                    <FieldError message={fieldErrors.errors.role} />
                                </label>
                                <label>
                                    상태
                                    {withdrawn ? (
                                        <input value="탈퇴 (변경 불가)" readOnly />
                                    ) : roleFixed ? (
                                        <input value="정상 (변경 불가)" readOnly />
                                    ) : (
                                        <select name="status" value={form.status} onChange={change}
                                                aria-invalid={Boolean(fieldErrors.errors.status)}>
                                            <option value="ACTIVE">정상</option>
                                            <option value="SUSPENDED">정지</option>
                                        </select>
                                    )}
                                    <FieldError message={fieldErrors.errors.status} />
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
                                    모든 기기에서 로그아웃되고 되돌릴 수 없습니다. 회원정보는 탈퇴일로부터 1년간 보관한 뒤 자동 파기됩니다.
                                </p>
                                <button type="button" className="admin-btn admin-btn-lg member-admin-danger member-admin-withdraw" onClick={withdrawMember} disabled={busy}>
                                    탈퇴 처리
                                </button>
                            </div>
                        </div>
                    )}

                    {/* 탈퇴 회원: 정보 보관 기간 · 개인정보 즉시 파기 (회원이 고객센터·이메일로 요청한 경우) */}
                    {withdrawn && (
                        <div className="admin-card">
                            <div className="admin-card-header">
                                <h2 className="admin-card-title">탈퇴 회원 정보 보관</h2>
                            </div>
                            <div className="admin-card-body">
                                <dl className="admin-dl">
                                    <dt>탈퇴일</dt>
                                    <dd>{formatDateTime(form.withdrawnAt)}</dd>
                                    <dt>개인정보</dt>
                                    <dd>{form.personalInfoPurged ? "파기 완료" : `보관 중 (${purgeDueDate(form.withdrawnAt) ?? "탈퇴 1년 후"} 자동 파기)`}</dd>
                                </dl>
                                {!form.personalInfoPurged && (
                                    <>
                                        <p className="admin-form-help">
                                            회원이 고객센터나 이메일로 즉시 파기를 요청했다면 아래 버튼으로 바로 파기합니다. 예매·결제 기록은 법정 보관 기간 동안 남습니다.
                                        </p>
                                        <button type="button" className="admin-btn admin-btn-lg member-admin-danger member-admin-withdraw" onClick={purgeMember} disabled={busy}>
                                            개인정보 즉시 파기
                                        </button>
                                    </>
                                )}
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
