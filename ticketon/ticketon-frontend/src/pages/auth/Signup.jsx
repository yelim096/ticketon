import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, errorText, sendCode, confirmCode, formatPhone, ID_PATTERN, PASSWORD_PATTERN, PHONE_PATTERN } from "../../api/api";
import "./Auth.css";

/*
회원가입 (POST /api/auth/signup, 요청 = MemberDto { id, password, nickname, email 또는 phone })
1) 아이디 → 중복 확인
2) 비밀번호 · 비밀번호 확인(화면에서만 비교) · 닉네임
3) 본인 확인: 이메일 인증 / 휴대폰 인증 중 하나를 골라 인증
*/
export default function Signup() {
    const [form, setForm] = useState({
        id: "",
        password: "",
        passwordConfirm: "",
        nickname: "",
    });
    const [checkedId, setCheckedId] = useState(""); // 중복 확인을 통과한 아이디
    const [type, setType] = useState("EMAIL"); // 인증 방법: EMAIL | SMS
    const [target, setTarget] = useState(""); // 이메일 또는 휴대폰 번호(하이픈 포함)
    const [verified, setVerified] = useState(false);
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const navigate = useNavigate();

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.name === "id" ? e.target.value.toLowerCase() : e.target.value,
        });

    async function checkId() {
        setMessage("");
        try {
            const { data } = await api.get("/auth/id/availability", { params: { id: form.id } });
            if (data.data.available) {
                setCheckedId(form.id);
                setMessage("사용할 수 있는 아이디입니다.");
            } else {
                setMessage("이미 사용 중인 아이디입니다.");
            }
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    // 인증 방법을 바꾸면 입력값과 인증 상태를 처음부터
    function changeType(next) {
        setType(next);
        setTarget("");
        setVerified(false);
    }

    async function submit(e) {
        e.preventDefault();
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
        setBusy(true);
        setMessage("");
        try {
            await api.post("/auth/signup", {
                id: form.id,
                password: form.password,
                nickname: form.nickname,
                ...(type === "EMAIL" ? { email: target } : { phone: target.replace(/\D/g, "") }),
            });
            navigate("/login?joined=1");
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="panel narrow auth">
            <h1>회원가입</h1>
            <form onSubmit={submit}>
                <label>
                    아이디
                    <span className="row">
                        <input
                            name="id"
                            value={form.id}
                            onChange={change}
                            required
                            pattern={ID_PATTERN}
                            title="영문으로 시작하는 영문·숫자·밑줄(_) 4~20자"
                            maxLength={20}
                            autoComplete="username"
                        />
                        <button type="button" className="secondary" onClick={checkId}
                                disabled={!new RegExp(`^${ID_PATTERN}$`).test(form.id) || checkedId === form.id}>
                            {checkedId && checkedId === form.id ? "확인 완료" : "중복 확인"}
                        </button>
                    </span>
                </label>
                <label>
                    비밀번호
                    <input
                        name="password"
                        type="password"
                        value={form.password}
                        onChange={change}
                        required
                        pattern={PASSWORD_PATTERN}
                        title="영문, 숫자, 특수문자를 모두 포함해 8~20자"
                        autoComplete="new-password"
                    />
                </label>
                <label>
                    비밀번호 확인
                    <input
                        name="passwordConfirm"
                        type="password"
                        value={form.passwordConfirm}
                        onChange={change}
                        required
                        autoComplete="new-password"
                    />
                </label>
                <label>
                    닉네임
                    <input
                        name="nickname"
                        value={form.nickname}
                        onChange={change}
                        required
                        minLength={2}
                        maxLength={20}
                        autoComplete="nickname"
                    />
                </label>

                <TypeSelect type={type} onChange={changeType} disabled={verified} />
                <ContactVerify
                    key={type}
                    purpose="signup"
                    type={type}
                    target={target}
                    onTargetChange={(value) => {
                        setTarget(value);
                        setVerified(false);
                    }}
                    verified={verified}
                    onVerified={() => setVerified(true)}
                    onMessage={setMessage}
                />

                <p className="muted">아이디: 영문 시작 4~20자 / 비밀번호: 영문·숫자·특수문자 포함 8~20자 / 닉네임: 2~20자</p>
                <Message text={message} />
                <button disabled={busy}>{busy ? "처리 중…" : "가입하기"}</button>
            </form>
            <p className="auth-links">
                이미 계정이 있으신가요? <Link to="/login">로그인</Link>
            </p>
        </section>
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
target 은 입력값 그대로(휴대폰은 하이픈 포함), 서버에는 숫자만 보낸다.
*/
export function ContactVerify({ purpose, type, target, onTargetChange, verified, onVerified, onMessage }) {
    const [sent, setSent] = useState(false);
    const [code, setCode] = useState("");
    const isEmail = type === "EMAIL";
    const value = isEmail ? target.trim() : target.replace(/\D/g, "");

    async function send() {
        onMessage("");
        try {
            await sendCode(purpose, type, value);
            setSent(true);
            onMessage(isEmail
                ? "인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)"
                : "인증번호를 문자로 보냈습니다. (5분 이내 입력)");
        } catch (e) {
            onMessage(errorText(e));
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

    return (
        <>
            <label>
                {isEmail ? "이메일" : "휴대폰 번호"}
                <span className="row">
                    <input
                        type={isEmail ? "email" : "tel"}
                        value={target}
                        onChange={(e) => {
                            setSent(false);
                            setCode("");
                            onTargetChange(isEmail ? e.target.value : formatPhone(e.target.value));
                        }}
                        readOnly={verified}
                        required
                        maxLength={isEmail ? 100 : 13}
                        pattern={isEmail ? undefined : PHONE_PATTERN}
                        title={isEmail ? undefined : "예) 010-1234-5678"}
                        placeholder={isEmail ? "name@example.com" : "010-1234-5678"}
                        autoComplete={isEmail ? "email" : "tel"}
                    />
                    {!verified && (
                        <button type="button" className="secondary" onClick={send} disabled={!value}>
                            {sent ? "재전송" : "인증번호 받기"}
                        </button>
                    )}
                </span>
            </label>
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

/* 안내 메시지 (수업 예제 components/Message.jsx) — text 가 비어 있으면 아무것도 그리지 않는다 */
function Message({ text }) {
    return text ? (
        <p className="message" role="status">
            {text}
        </p>
    ) : null;
}
