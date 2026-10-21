import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, errorText, sendCode, confirmCode, formatPhone, PASSWORD_PATTERN, PHONE_PATTERN } from "../../api/api";
import "./Auth.css";

/*
회원가입 (POST /api/auth/signup, 요청 = MemberDto { email, password, nickname, phone })
1) 이메일 → 중복 확인 + 인증번호 받기 → 인증번호 확인
2) 비밀번호 · 비밀번호 확인(화면에서만 비교) · 닉네임
3) 휴대폰 번호는 선택. 입력했다면 문자 인증까지 마쳐야 가입할 수 있다.
*/
export default function Signup() {
    const [form, setForm] = useState({
        email: "",
        emailCode: "",
        password: "",
        passwordConfirm: "",
        nickname: "",
        phone: "",
        phoneCode: "",
    });
    // 인증 진행 상태: 발송 여부(sent)와 완료 여부(verified)
    const [verify, setVerify] = useState({
        emailSent: false,
        emailVerified: false,
        phoneSent: false,
        phoneVerified: false,
    });
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const navigate = useNavigate();

    const phoneDigits = form.phone.replace(/\D/g, "");

    const change = (e) => {
        const { name } = e.target;
        const value = name === "phone" ? formatPhone(e.target.value) : e.target.value;
        setForm({
            ...form,
            [name]: value,
        });
        // 인증한 값을 바꾸면 처음부터 다시 인증
        if (name === "email") setVerify({ ...verify, emailSent: false, emailVerified: false });
        if (name === "phone") setVerify({ ...verify, phoneSent: false, phoneVerified: false });
    };

    async function sendEmailCode() {
        setMessage("");
        try {
            const { data } = await api.get("/auth/email/availability", { params: { email: form.email } });
            if (!data.data.available) {
                setMessage("이미 가입된 이메일입니다.");
                return;
            }
            await sendCode("signup", "EMAIL", form.email);
            setVerify({ ...verify, emailSent: true });
            setMessage("인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)");
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function confirmEmailCode() {
        setMessage("");
        try {
            await confirmCode("EMAIL", form.email, form.emailCode);
            setVerify({ ...verify, emailVerified: true });
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function sendPhoneCode() {
        setMessage("");
        try {
            await sendCode("signup", "SMS", phoneDigits);
            setVerify({ ...verify, phoneSent: true });
            setMessage("인증번호를 문자로 보냈습니다. (5분 이내 입력)");
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function confirmPhoneCode() {
        setMessage("");
        try {
            await confirmCode("SMS", phoneDigits, form.phoneCode);
            setVerify({ ...verify, phoneVerified: true });
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function submit(e) {
        e.preventDefault();
        if (!verify.emailVerified) {
            setMessage("이메일 인증을 완료해주세요.");
            return;
        }
        if (form.password !== form.passwordConfirm) {
            setMessage("비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        if (phoneDigits && !verify.phoneVerified) {
            setMessage("휴대폰 번호 인증을 완료해주세요.");
            return;
        }
        setBusy(true);
        setMessage("");
        try {
            await api.post("/auth/signup", {
                email: form.email,
                password: form.password,
                nickname: form.nickname,
                phone: phoneDigits,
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
                    이메일
                    <span className="row">
                        <input
                            name="email"
                            type="email"
                            value={form.email}
                            onChange={change}
                            readOnly={verify.emailVerified}
                            required
                            maxLength={100}
                            autoComplete="email"
                        />
                        {!verify.emailVerified && (
                            <button type="button" className="secondary" onClick={sendEmailCode} disabled={!form.email}>
                                {verify.emailSent ? "재전송" : "인증번호 받기"}
                            </button>
                        )}
                    </span>
                </label>
                {verify.emailSent && !verify.emailVerified && (
                    <label>
                        이메일 인증번호
                        <span className="row">
                            <input
                                name="emailCode"
                                value={form.emailCode}
                                onChange={change}
                                inputMode="numeric"
                                maxLength={6}
                                placeholder="숫자 6자리"
                            />
                            <button type="button" onClick={confirmEmailCode} disabled={form.emailCode.length !== 6}>
                                확인
                            </button>
                        </span>
                    </label>
                )}
                {verify.emailVerified && <p className="ok">이메일 인증이 완료되었습니다.</p>}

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

                <label>
                    휴대폰 번호<span className="optional">(선택)</span>
                    <span className="row">
                        <input
                            name="phone"
                            type="tel"
                            value={form.phone}
                            onChange={change}
                            readOnly={verify.phoneVerified}
                            pattern={PHONE_PATTERN}
                            title="예) 010-1234-5678"
                            placeholder="010-1234-5678"
                            autoComplete="tel"
                        />
                        {phoneDigits && !verify.phoneVerified && (
                            <button type="button" className="secondary" onClick={sendPhoneCode}>
                                {verify.phoneSent ? "재전송" : "인증번호 받기"}
                            </button>
                        )}
                    </span>
                </label>
                {verify.phoneSent && !verify.phoneVerified && (
                    <label>
                        휴대폰 인증번호
                        <span className="row">
                            <input
                                name="phoneCode"
                                value={form.phoneCode}
                                onChange={change}
                                inputMode="numeric"
                                maxLength={6}
                                placeholder="숫자 6자리"
                            />
                            <button type="button" onClick={confirmPhoneCode} disabled={form.phoneCode.length !== 6}>
                                확인
                            </button>
                        </span>
                    </label>
                )}
                {verify.phoneVerified && <p className="ok">휴대폰 인증이 완료되었습니다.</p>}

                <p className="muted">비밀번호: 영문·숫자·특수문자 포함 8~20자 / 닉네임: 2~20자</p>
                <Message text={message} />
                <button disabled={busy}>{busy ? "처리 중…" : "가입하기"}</button>
            </form>
            <p className="auth-links">
                이미 계정이 있으신가요? <Link to="/login">로그인</Link>
            </p>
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
