import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { errorText, notice, contactFormatError, ID_PATTERN, NAME_PATTERN, PASSWORD_PATTERN, nameError } from "../../api/api";
import { checkIdAvailable, confirmCode, sendCode, signup } from "../../services/authService";
import AddressField from "../member/AddressField";
import WithdrawalNotice from "../member/WithdrawalNotice";
import ClearableInput, { ClearButton } from "../../components/common/ClearableInput";
import { clearInputValue } from "../../components/common/clearInput";
import useFieldErrors from "../../hooks/useFieldErrors";
import "./Auth.css";

/*
회원가입 (POST /api/auth/signup, 요청 = MemberDto { id, password, name, email 또는 phone })
1) 아이디 → 중복 확인
2) 비밀번호 · 비밀번호 확인(화면에서만 비교) · 이름 (서버에는 name 칸으로 보낸다)
3) 본인 확인: 이메일 인증 / 휴대폰 인증 중 하나를 골라 인증
4) 주소(선택): 주소 검색으로 우편번호·기본 주소 → 상세 주소 (zipCode, address, addressDetail)
5) 약관 동의: 이용약관 · 개인정보 수집·이용 · 만 14세 이상(필수), 마케팅 정보 수신(선택)
   → agreeTerms, agreePrivacy, agreeAge, marketingAgreed 로 함께 보낸다 (서버도 필수 3개를 다시 확인)
*/
const AGREEMENTS = [
    { key: "terms", label: "이용약관 동의", required: true, link: "/terms" },
    { key: "privacy", label: "개인정보 수집·이용 동의", required: true, link: "/privacy" },
    { key: "age", label: "만 14세 이상입니다", required: true },
    { key: "marketing", label: "마케팅 정보 수신 동의 (이메일·문자)", required: false },
];

const ID_REGEX = new RegExp(`^${ID_PATTERN}$`);
const PASSWORD_REGEX = new RegExp(`^${PASSWORD_PATTERN}$`);

// 칸별 형식 오류 (빈 칸은 오류로 보지 않는다 — 비어 있는지는 가입하기를 누를 때 브라우저 required 가 알려 준다)
function fieldErrors(form) {
    return {
        id: form.id && !ID_REGEX.test(form.id) ? "영문으로 시작하는 영문·숫자·밑줄(_) 4~20자로 입력해 주세요." : "",
        name: form.name ? nameError(form.name) : "",
        password: form.password && !PASSWORD_REGEX.test(form.password)
            ? "영문, 숫자, 특수문자를 모두 포함해 8~20자로 입력해 주세요. (공백 불가)" : "",
        passwordConfirm: form.passwordConfirm && form.passwordConfirm !== form.password ? "비밀번호가 일치하지 않습니다." : "",
    };
}

/* 칸 바로 아래 한 줄 안내 (형식 오류는 빨강, 통과는 초록) — 로그인·비밀번호 찾기에서도 함께 사용 */
export function FieldHint({ error, ok }) {
    if (!error && !ok) {
        return null;
    }
    return (
        <p className={`field-hint ${error ? "is-error" : "is-ok"}`} aria-live="polite">
            {error || ok}
        </p>
    );
}

export default function Signup() {
    const [form, setForm] = useState({
        id: "",
        password: "",
        passwordConfirm: "",
        name: "",
    });
    const [checkedId, setCheckedId] = useState(""); // 중복 확인을 통과한 아이디
    const [type, setType] = useState("EMAIL"); // 인증 방법: EMAIL | SMS
    const [target, setTarget] = useState(""); // 이메일 또는 휴대폰 번호(하이픈 포함)
    const [verified, setVerified] = useState(false);
    const [message, setMessage] = useState("");
    // 인증번호 발송·확인 안내는 인증 칸 바로 아래에 보여 준다 (폼 맨 아래에 띄우면 화면이 내려가 인증번호 칸이 안 보인다)
    const [verifyMessage, setVerifyMessage] = useState("");
    const [idMessage, setIdMessage] = useState(""); // 아이디 중복 확인 결과 (아이디 칸 바로 아래)
    const [addrMessage, setAddrMessage] = useState(""); // 주소 검색 안내 (주소 칸 바로 아래)
    // 입력하는 즉시 형식 안내: 칸을 한 번 벗어났거나 최소 길이만큼 입력한 뒤부터 보여 준다 (첫 글자부터 빨간 글씨가 뜨지 않게)
    const [touched, setTouched] = useState({});
    const touch = (e) => setTouched((t) => ({ ...t, [e.target.name]: true }));
    const errors = fieldErrors(form);
    const show = (name, minLength) => Boolean(form[name]) && (touched[name] || form[name].length >= minLength);
    const [busy, setBusy] = useState(false);
    // 서버 검증 오류(INVALID_INPUT)의 칸별 메시지 — 화면 형식 안내와 같은 자리(칸 바로 아래)에 보여 준다
    const server = useFieldErrors();
    const [addr, setAddr] = useState({ zipCode: "", address: "", addressDetail: "" }); // 선택
    const [agree, setAgree] = useState({ terms: false, privacy: false, age: false, marketing: false });
    const navigate = useNavigate();
    const allAgreed = AGREEMENTS.every((a) => agree[a.key]);
    const requiredAgreed = AGREEMENTS.every((a) => !a.required || agree[a.key]);

    const change = (e) => {
        server.clear(e.target.name);
        if (e.target.name === "id") {
            setIdMessage(""); // 아이디를 고치면 이전 확인 결과는 지운다
        }
        setForm({
            ...form,
            [e.target.name]: e.target.name === "id" ? e.target.value.toLowerCase() : e.target.value,
        });
    };

    async function checkId() {
        setIdMessage("");
        try {
            const { data } = await checkIdAvailable(form.id);
            if (data.data.available) {
                setCheckedId(form.id);
                setIdMessage(notice.success("사용할 수 있는 아이디입니다."));
            } else {
                setIdMessage("이미 사용 중인 아이디입니다.");
            }
        } catch (e) {
            setIdMessage(errorText(e));
        }
    }

    // 인증 방법을 바꾸면 입력값과 인증 상태를 처음부터
    function changeType(next) {
        setType(next);
        setTarget("");
        setVerified(false);
        setVerifyMessage("");
    }

    async function submit(e) {
        e.preventDefault();
        setTouched({ id: true, name: true, password: true, passwordConfirm: true });
        const firstError = errors.id || errors.name || errors.password || errors.passwordConfirm;
        if (firstError) {
            setMessage(firstError);
            return;
        }
        if (checkedId !== form.id) {
            setMessage("아이디 중복 확인을 해주세요.");
            return;
        }
        if (form.password !== form.passwordConfirm) {
            setMessage("비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        if (!verified) {
            setMessage(type === "EMAIL" ? "이메일 인증을 완료해주세요." : "휴대폰 인증을 완료해주세요.");
            return;
        }
        if (!addr.address.trim() && (addr.zipCode.trim() || addr.addressDetail.trim())) {
            setMessage("기본 주소를 입력해 주세요. 상세 주소만 저장할 수는 없습니다.");
            return;
        }
        if (addr.zipCode.trim() && !/^\d{5}$/.test(addr.zipCode.trim())) {
            setMessage("우편번호는 숫자 5자리입니다. 주소 검색으로 입력해 주세요.");
            return;
        }
        if (!requiredAgreed) {
            setMessage("필수 약관에 모두 동의해주세요.");
            return;
        }
        setBusy(true);
        setMessage("");
        try {
            await signup({
                id: form.id,
                password: form.password,
                name: form.name,
                ...(type === "EMAIL" ? { email: target } : { phone: target.replace(/\D/g, "") }),
                // 주소는 선택: 비어 있으면 보내지 않는다
                ...(addr.address.trim()
                    ? { zipCode: addr.zipCode.trim(), address: addr.address.trim(), addressDetail: addr.addressDetail.trim() }
                    : {}),
                agreeTerms: agree.terms,
                agreePrivacy: agree.privacy,
                agreeAge: agree.age,
                marketingAgreed: agree.marketing,
            });
            alert("회원가입이 완료되었습니다. 로그인해주세요.");
            navigate("/login");
        } catch (e) {
            server.setFrom(e);
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="panel auth">
            <AuthBrand title={"지금 가입하고\n공연을 만나보세요"} desc={"아이디 하나로 공연·전시 예매를 시작하세요.\n이메일 또는 휴대폰 중 편한 방법으로 인증할 수 있어요."} />
            <div className="auth-body">
                <h1>회원가입</h1>
                <form onSubmit={submit}>
                    {/* 왼쪽: 계정 정보 / 오른쪽: 본인 인증 · 주소 — 열마다 따로 쌓아서 한쪽 칸이 길어져도 다른 쪽이 밀리지 않는다 */}
                    <div className="signup-cols">
                        <div className="signup-col">
                            <p className="signup-step">01 계정 정보</p>
                            <label>
                                아이디
                                <span className="row">
                                    <ClearableInput
                                        name="id"
                                        value={form.id}
                                        onChange={change}
                                        required
                                        pattern={ID_PATTERN}
                                        title="영문으로 시작하는 영문·숫자·밑줄(_) 4~20자"
                                        maxLength={20}
                                        autoComplete="username"
                                        onBlur={touch}
                                        aria-invalid={(show("id", 4) && Boolean(errors.id)) || Boolean(server.errors.id)}
                                    />
                                    <button type="button" className="secondary" onClick={checkId}
                                            disabled={!new RegExp(`^${ID_PATTERN}$`).test(form.id) || checkedId === form.id}>
                                        {checkedId && checkedId === form.id ? "확인 완료" : "중복 확인"}
                                    </button>
                                </span>
                            </label>
                            {show("id", 4) && errors.id ? (
                                <FieldHint error={errors.id} />
                            ) : server.errors.id ? (
                                <FieldHint error={server.errors.id} />
                            ) : !idMessage && ID_REGEX.test(form.id) && checkedId !== form.id ? (
                                <FieldHint ok="중복 확인을 눌러 주세요." />
                            ) : null}
                            {idMessage && !errors.id && (
                                <div className="field-message">
                                    <Message text={idMessage} />
                                </div>
                            )}
                            <label>
                                이름
                                <ClearableInput
                                    name="name"
                                    value={form.name}
                                    onChange={change}
                                    required
                                    minLength={2}
                                    maxLength={20}
                                    pattern={NAME_PATTERN}
                                    title="한글 또는 영문 2~20자 (숫자·공백·특수문자 불가)"
                                    autoComplete="name"
                                    onBlur={touch}
                                    aria-invalid={(show("name", 2) && Boolean(errors.name)) || Boolean(server.errors.name)}
                                />
                            </label>
                            <FieldHint error={(show("name", 2) && errors.name) || server.errors.name} />
                            <label>
                                비밀번호
                                <PasswordInput
                                    name="password"
                                    value={form.password}
                                    onChange={change}
                                    required
                                    pattern={PASSWORD_PATTERN}
                                    title="영문, 숫자, 특수문자를 모두 포함해 8~20자"
                                    autoComplete="new-password"
                                    onBlur={touch}
                                    aria-invalid={(show("password", 8) && Boolean(errors.password)) || Boolean(server.errors.password)}
                                />
                            </label>
                            {server.errors.password ? (
                                <FieldHint error={server.errors.password} />
                            ) : show("password", 8) && (
                                <FieldHint error={errors.password} ok={PASSWORD_REGEX.test(form.password) ? "사용할 수 있는 비밀번호입니다." : ""} />
                            )}
                            <label className="half">
                                비밀번호 확인
                                <PasswordInput
                                    name="passwordConfirm"
                                    value={form.passwordConfirm}
                                    onChange={change}
                                    required
                                    autoComplete="new-password"
                                    onBlur={touch}
                                    aria-invalid={show("passwordConfirm", form.password.length || 1) && Boolean(errors.passwordConfirm)}
                                />
                            </label>
                            {show("passwordConfirm", form.password.length || 1) && (
                                <FieldHint error={errors.passwordConfirm} ok={form.passwordConfirm === form.password ? "비밀번호가 일치합니다." : ""} />
                            )}
                            <p className="muted signup-hint">아이디: 영문 시작 4~20자 / 비밀번호: 영문·숫자·특수문자 포함 8~20자 / 이름: 한글 또는 영문 2~20자</p>
                        </div>
                        <div className="signup-col">
                            <p className="signup-step">02 본인 인증</p>
                            <TypeSelect type={type} onChange={changeType} disabled={verified} />
                            <ContactVerify
                                key={type}
                                purpose="signup"
                                type={type}
                                target={target}
                                onTargetChange={(value) => {
                                    setTarget(value);
                                    setVerified(false);
                                    server.clear(type === "EMAIL" ? "email" : "phone");
                                }}
                                serverError={type === "EMAIL" ? server.errors.email : server.errors.phone}
                                verified={verified}
                                onVerified={() => {
                                    setVerified(true);
                                    setVerifyMessage("");
                                }}
                                onMessage={setVerifyMessage}
                            />
                            {verifyMessage && (
                                <div className="field-message">
                                    <Message text={verifyMessage} />
                                </div>
                            )}

                            <AddressField
                                zipCode={addr.zipCode}
                                address={addr.address}
                                addressDetail={addr.addressDetail}
                                onChange={(next) => {
                                    setAddr({ ...addr, ...next });
                                    Object.keys(next).forEach((name) => server.clear(name));
                                }}
                                onMessage={setAddrMessage}
                            />
                            <FieldHint error={server.errors.zipCode || server.errors.address || server.errors.addressDetail} />
                            {addrMessage && (
                                <div className="field-message">
                                    <Message text={addrMessage} />
                                </div>
                            )}
                        </div>
                    </div>

                    <fieldset className="terms">
                        <legend>약관 동의</legend>
                        <label className="terms-all">
                            <input
                                type="checkbox"
                                checked={allAgreed}
                                onChange={(e) => {
                                    const on = e.target.checked;
                                    setAgree({ terms: on, privacy: on, age: on, marketing: on });
                                }}
                            />
                            전체 동의
                        </label>
                        {AGREEMENTS.map((a) => (
                            <span className="terms-item" key={a.key}>
                                <label>
                                    <input
                                        type="checkbox"
                                        checked={agree[a.key]}
                                        onChange={(e) => setAgree({ ...agree, [a.key]: e.target.checked })}
                                    />
                                    <em className={a.required ? "req" : "opt"}>{a.required ? "필수" : "선택"}</em>
                                    {a.label}
                                </label>
                                {a.link && (
                                    <Link to={a.link} target="_blank" rel="noopener noreferrer">
                                        보기
                                    </Link>
                                )}
                            </span>
                        ))}
                        {/* 개인정보 수집·이용 동의에 덧붙이는 안내: 탈퇴 후 1년 보관, 즉시 파기 요청 방법 */}
                        <WithdrawalNotice />
                    </fieldset>

                    <Message text={message} />
                    <button disabled={busy}>{busy ? "처리 중…" : "가입하기"}</button>
                </form>
                <p className="auth-links">
                    이미 계정이 있으신가요? <Link to="/login">로그인</Link>
                </p>
            </div>
        </section>
    );
}

/*
회원·인증 화면 왼쪽 브랜드 영역 (PC 에서는 왼쪽 검정 패널, 좁은 화면에서는 위쪽 띠)
메인 배너와 같은 컨셉: 검정 바탕 + 레드 로고
*/
export function AuthBrand({ title, desc }) {
    return (
        <aside className="auth-brand" aria-hidden="true">
            <p className="auth-brand__logo">
                ticket<span>On</span>
            </p>
            <p className="auth-brand__title">{title}</p>
            <p className="auth-brand__desc">{desc}</p>
        </aside>
    );
}

/* 인증 방법 선택 (이메일 / 휴대폰) — 회원가입·비밀번호 찾기에서 함께 사용 */
export function TypeSelect({ type, onChange, disabled }) {
    return (
        <fieldset className="type-select">
            <legend>인증 방법</legend>
            <label>
                <input type="radio" name="verificationType" checked={type === "EMAIL"}
                       onChange={() => onChange("EMAIL")} disabled={disabled} />
                이메일 인증
            </label>
            <label>
                <input type="radio" name="verificationType" checked={type === "SMS"}
                       onChange={() => onChange("SMS")} disabled={disabled} />
                휴대폰 인증
            </label>
        </fieldset>
    );
}

/*
이메일 또는 휴대폰 인증번호 받기 → 확인 — 회원가입·비밀번호 찾기에서 함께 사용
purpose: "signup" | "password-reset",  type: "EMAIL" | "SMS"
target 은 화면 값 그대로 (이메일 "name@naver.com", 휴대폰 "010-1234-5678"), 서버에는 휴대폰 숫자만 보낸다.
- 이메일: 아이디 부분 + @ + 도메인(주요 사이트 5개 중 선택 또는 직접 입력)
- 휴대폰: 010 은 고정, 뒤 8자리만 입력
params    : 발송 요청에 붙일 쿼리 파라미터 (비밀번호 찾기: { id })
beforeSend: 발송 전 확인. 안내 문구를 돌려주면 발송하지 않고 그 문구를 보여준다
*/
const EMAIL_DOMAINS = ["naver.com", "gmail.com", "daum.net", "kakao.com", "nate.com"];
const DIRECT = "direct";

export function ContactVerify({ purpose, type, target, onTargetChange, verified, onVerified, onMessage, params, beforeSend, serverError }) {
    const [sent, setSent] = useState(false);
    const [sending, setSending] = useState(false); // 메일·문자 발송은 몇 초 걸릴 수 있다
    const [code, setCode] = useState("");
    const [touched, setTouched] = useState(false); // 칸을 한 번 벗어난 뒤부터 형식 안내를 보여 준다
    const isEmail = type === "EMAIL";
    const value = isEmail ? target.trim() : target.replace(/\D/g, "");
    // 형식 안내: 다 입력했거나(이메일은 도메인까지, 휴대폰은 8자리) 칸을 벗어났을 때만
    const complete = isEmail ? /@[^@\s]+\.[^@\s]+$/.test(value) : value.length === 11;
    // serverError: 가입하기를 눌렀을 때 서버가 돌려준 이 칸의 검증 메시지 (값을 고치면 부모가 지운다)
    const formatError = (value && (touched || complete) && !verified ? contactFormatError(type, value) : "") || serverError || "";

    function changeTarget(next) {
        setSent(false);
        setCode("");
        onTargetChange(next);
    }

    async function send() {
        onMessage("");
        const blocked = beforeSend?.() || contactFormatError(type, value);
        if (blocked) {
            setTouched(true);
            onMessage(blocked);
            return;
        }
        setSending(true);
        onMessage(notice.info(isEmail ? "인증번호를 보내는 중입니다…" : "인증번호 문자를 보내는 중입니다…"));
        try {
            await sendCode(purpose, type, value, params);
            setSent(true);
            onMessage(notice.info(isEmail
                ? "인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)"
                : "인증번호를 문자로 보냈습니다. (5분 이내 입력)"));
        } catch (e) {
            onMessage(errorText(e));
        } finally {
            setSending(false);
        }
    }

    async function confirm() {
        onMessage("");
        try {
            await confirmCode(type, value, code);
            onVerified();
        } catch (e) {
            onMessage(errorText(e));
        }
    }

    const sendButton = !verified && (
        <button type="button" className="secondary" onClick={send} disabled={!complete || sending}>
            {sending ? "보내는 중…" : sent ? "재전송" : "인증번호 받기"}
        </button>
    );

    return (
        <>
            <div className="contact-field" onBlur={(e) => !e.currentTarget.contains(e.relatedTarget) && setTouched(true)}>
                <span className="contact-label" id={`contact-${type}`}>{isEmail ? "이메일" : "휴대폰 번호"}</span>
                {isEmail ? (
                    <EmailInput value={target} onChange={changeTarget} disabled={verified} labelledBy={`contact-${type}`}
                                invalid={Boolean(formatError)}>
                        {sendButton}
                    </EmailInput>
                ) : (
                    <PhoneInput value={target} onChange={changeTarget} disabled={verified} labelledBy={`contact-${type}`}
                                invalid={Boolean(formatError)}>
                        {sendButton}
                    </PhoneInput>
                )}
                {formatError && <p className="field-hint is-error" aria-live="polite">{formatError}</p>}
            </div>
            {sent && !verified && (
                <label>
                    인증번호
                    <span className="row">
                        <input
                            value={code}
                            onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
                            inputMode="numeric"
                            maxLength={6}
                            placeholder="숫자 6자리"
                            autoComplete="one-time-code"
                        />
                        <button type="button" onClick={confirm} disabled={code.length !== 6}>
                            확인
                        </button>
                    </span>
                </label>
            )}
            {verified && <p className="ok">{isEmail ? "이메일" : "휴대폰"} 인증이 완료되었습니다.</p>}
        </>
    );
}

/* 이메일: [아이디] @ [도메인 선택 ▾ | 직접 입력] — 값은 "아이디@도메인" 한 줄로 올려 보낸다 */
function EmailInput({ value, onChange, disabled, labelledBy, invalid, children }) {
    const at = value.indexOf("@");
    const local = at < 0 ? value : value.slice(0, at);
    const domain = at < 0 ? "" : value.slice(at + 1);
    // 목록에 없는 도메인이면 직접 입력 상태 (처음 값이 있을 때도 맞춰서 시작)
    const [direct, setDirect] = useState(() => domain !== "" && !EMAIL_DOMAINS.includes(domain));

    const emit = (nextLocal, nextDomain) =>
        onChange(nextLocal || nextDomain ? `${nextLocal}@${nextDomain}` : "");

    function changeLocal(text) {
        // 이메일 전체를 붙여 넣으면 아이디·도메인으로 나눠 준다
        const i = text.indexOf("@");
        if (i >= 0) {
            const pastedDomain = text.slice(i + 1).trim().toLowerCase();
            setDirect(pastedDomain !== "" && !EMAIL_DOMAINS.includes(pastedDomain));
            emit(text.slice(0, i).trim(), pastedDomain);
            return;
        }
        emit(text.trim(), domain);
    }

    function changeSelect(next) {
        if (next === DIRECT) {
            setDirect(true);
            emit(local, "");
        } else {
            setDirect(false);
            emit(local, next);
        }
    }

    return (
        <span className="row contact-row contact-row--email">
            <input
                value={local}
                onChange={(e) => changeLocal(e.target.value)}
                readOnly={disabled}
                maxLength={64}
                placeholder="이메일 아이디"
                autoComplete="email"
                aria-labelledby={labelledBy}
                aria-invalid={invalid || undefined}
            />
            <span className="contact-at" aria-hidden="true">@</span>
            {direct ? (
                <span className="contact-direct">
                    <input
                        value={domain}
                        onChange={(e) => emit(local, e.target.value.trim().toLowerCase())}
                        readOnly={disabled}
                        maxLength={100}
                        placeholder="example.com"
                        aria-label="이메일 도메인 직접 입력"
                        aria-invalid={invalid || undefined}
                    />
                    {!disabled && (
                        <button type="button" className="contact-direct-reset" onClick={() => changeSelect("")}
                                aria-label="도메인 목록에서 고르기" title="목록에서 고르기">
                            ▾
                        </button>
                    )}
                </span>
            ) : (
                <select
                    value={EMAIL_DOMAINS.includes(domain) ? domain : ""}
                    onChange={(e) => changeSelect(e.target.value)}
                    disabled={disabled}
                    aria-label="이메일 도메인 선택"
                >
                    <option value="">선택</option>
                    {EMAIL_DOMAINS.map((d) => (
                        <option key={d} value={d}>{d}</option>
                    ))}
                    <option value={DIRECT}>직접 입력</option>
                </select>
            )}
            {children}
        </span>
    );
}

/* 휴대폰: [010] - [1234-5678] — 010 은 고정, 값은 "010-1234-5678" 로 올려 보낸다 */
function PhoneInput({ value, onChange, disabled, labelledBy, invalid, children }) {
    const rest = value.replace(/\D/g, "").replace(/^010/, "").slice(0, 8);
    const shown = rest.length > 4 ? `${rest.slice(0, 4)}-${rest.slice(4)}` : rest;

    function change(text) {
        const digits = text.replace(/\D/g, "").slice(0, 8);
        onChange(digits ? `010-${digits.length > 4 ? `${digits.slice(0, 4)}-${digits.slice(4)}` : digits}` : "");
    }

    return (
        <span className="row contact-row contact-row--phone">
            <span className="contact-prefix" aria-hidden="true">010</span>
            <input
                type="tel"
                value={shown}
                onChange={(e) => change(e.target.value)}
                readOnly={disabled}
                inputMode="numeric"
                maxLength={9}
                placeholder="1234-5678"
                autoComplete="tel-local"
                aria-labelledby={labelledBy}
                aria-invalid={invalid || undefined}
            />
            {children}
        </span>
    );
}

/* 비밀번호 입력칸 + 보기/숨기기 버튼 (로그인·회원가입·비밀번호 재설정 공용)
   - 받은 속성은 그대로 input 에 넘기고 type 만 password ↔ text 로 바꾼다
   - 버튼은 type="button" 이라 눌러도 폼이 제출되지 않는다 */
export function PasswordInput(props) {
    const [shown, setShown] = useState(false);
    const inputRef = useRef(null);
    // 값이 있으면 눈 아이콘 왼쪽에 [×] 지우기 버튼
    const clearable = String(props.value ?? "") !== "" && !props.readOnly && !props.disabled;
    return (
        <span className="password-field">
            <input
                {...props}
                ref={inputRef}
                className={[props.className, clearable ? "has-clear" : ""].filter(Boolean).join(" ") || undefined}
                type={shown ? "text" : "password"}
            />
            {clearable && <ClearButton onClear={() => clearInputValue(inputRef.current)} />}
            <button
                type="button"
                className="password-toggle"
                aria-label={shown ? "비밀번호 숨기기" : "비밀번호 보기"}
                aria-pressed={shown}
                title={shown ? "비밀번호 숨기기" : "비밀번호 보기"}
                onClick={() => setShown(!shown)}
            >
                {shown ? (
                    // 눈 감은 아이콘 (지금 보이는 중 → 누르면 숨김)
                    <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M3 3l18 18" />
                        <path d="M10.6 5.1A10.4 10.4 0 0 1 12 5c5 0 9 4.5 10 7-0.4 1-1.3 2.4-2.6 3.7M6.6 6.6C4.4 8 2.8 10.2 2 12c1 2.5 5 7 10 7 1.9 0 3.6-0.6 5.1-1.5" />
                        <path d="M9.9 9.9a3 3 0 0 0 4.2 4.2" />
                    </svg>
                ) : (
                    // 눈 아이콘 (지금 가려진 중 → 누르면 보임)
                    <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M2 12c1-2.5 5-7 10-7s9 4.5 10 7c-1 2.5-5 7-10 7S3 14.5 2 12z" />
                        <circle cx="12" cy="12" r="3" />
                    </svg>
                )}
            </button>
        </span>
    );
}

/* 안내 메시지 (수업 예제 components/Message.jsx) — text 가 비어 있으면 아무것도 그리지 않는다 */
function Message({ text }) {
    // 문자열 = 오류, notice.info()/notice.success() 로 만든 객체 = 안내/완료
    const { text: body, tone = "error" } = typeof text === "string" ? { text } : (text ?? {});
    const ref = useRef(null);

    // 메시지가 화면 밖(모바일에서 폼 아래쪽)에 뜨면 보이는 위치로 스크롤 — 이미 보이면 그대로 둔다
    useEffect(() => {
        const el = ref.current;
        if (!body || !el) {
            return;
        }
        const rect = el.getBoundingClientRect();
        const headerBottom = document.querySelector(".site-header")?.getBoundingClientRect().bottom ?? 0;
        if (rect.top < headerBottom || rect.bottom > window.innerHeight) {
            const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
            window.scrollBy({
                top: rect.top - (window.innerHeight + headerBottom - rect.height) / 2,
                behavior: reduce ? "auto" : "smooth",
            });
        }
    }, [body]);

    return body ? (
        <p ref={ref} className={`message message--${tone}`} role={tone === "error" ? "alert" : "status"}>
            {body}
        </p>
    ) : null;
}
