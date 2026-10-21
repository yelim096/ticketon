import { useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { useAuth } from "../../api/store";
import { api, errorText, sendCode, confirmCode, PASSWORD_PATTERN } from "../../api/api";
import "./Auth.css";

/*
로그인 (일반 회원 / 관리자)
<Login />       → POST /api/auth/login        성공 시 /mypage
<Login admin /> → POST /api/auth/admin/login  성공 시 /admin/members

- 같은 이메일로 5번 실패하면 서버가 data.captchaRequired=true 를 준다.
  그때부터 보안문자(GET /api/auth/captcha)를 보여주고 X-Captcha-Id, X-Captcha-Answer 헤더로 함께 보낸다.
- 일반 로그인 화면에는 "비밀번호 찾기"(이메일 인증 후 새 비밀번호 설정)가 있다.
*/
export default function Login({ admin = false }) {
    const [form, setForm] = useState({
        email: "",
        password: "",
    });
    const [captcha, setCaptcha] = useState(null); // { captchaId, image, expiresInSeconds }
    const [captchaAnswer, setCaptchaAnswer] = useState("");
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const [resetMode, setResetMode] = useState(false);
    const navigate = useNavigate();
    const login = useAuth((s) => s.login);
    const [searchParams] = useSearchParams();

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });

    async function loadCaptcha() {
        setCaptchaAnswer("");
        try {
            const { data } = await api.get("/auth/captcha");
            setCaptcha(data.data);
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function submit(e) {
        e.preventDefault();
        setBusy(true);
        setMessage("");
        try {
            const res = await api.post(
                admin ? "/auth/admin/login" : "/auth/login",
                { email: form.email, password: form.password },
                captcha ? { headers: { "X-Captcha-Id": captcha.captchaId, "X-Captcha-Answer": captchaAnswer } } : {}
            );
            login(res.data.data); // MemberDto
            navigate(admin ? "/admin/members" : "/mypage");
        } catch (e) {
            setMessage(errorText(e));
            // 보안문자는 한 번 검증하면 폐기되므로 실패할 때마다 새로 받는다
            if (e.response?.data?.data?.captchaRequired || captcha) {
                await loadCaptcha();
            }
        } finally {
            setBusy(false);
        }
    }

    if (resetMode) {
        return (
            <PasswordReset
                onCancel={() => setResetMode(false)}
                onDone={(email) => {
                    setResetMode(false);
                    setForm({ email, password: "" });
                    setMessage("비밀번호가 변경되었습니다. 새 비밀번호로 로그인해주세요.");
                }}
            />
        );
    }

    return (
        <section className="panel narrow auth">
            <h1>{admin ? "관리자 로그인" : "로그인"}</h1>
            {searchParams.get("joined") === "1" && <p className="ok">가입되었습니다. 로그인해주세요.</p>}
            <form onSubmit={submit}>
                <label>
                    이메일
                    <input
                        name="email"
                        type="email"
                        value={form.email}
                        onChange={change}
                        required
                        autoComplete="username"
                    />
                </label>
                <label>
                    비밀번호
                    <input
                        name="password"
                        type="password"
                        value={form.password}
                        onChange={change}
                        required
                        autoComplete="current-password"
                    />
                </label>
                {captcha && (
                    <div className="captcha">
                        <p className="muted">로그인에 여러 번 실패해 보안문자 입력이 필요합니다.</p>
                        <div className="captcha-row">
                            <img src={captcha.image} alt="보안문자 이미지" width="160" height="56" />
                            <button type="button" className="secondary" onClick={loadCaptcha}>
                                새로고침
                            </button>
                        </div>
                        <label>
                            보안문자
                            <input
                                value={captchaAnswer}
                                onChange={(e) => setCaptchaAnswer(e.target.value.toUpperCase())}
                                required
                                maxLength={5}
                                autoComplete="off"
                                placeholder="이미지의 문자 5자리"
                            />
                        </label>
                    </div>
                )}
                <Message text={message} />
                <button disabled={busy}>{busy ? "처리 중…" : "로그인"}</button>
            </form>
            {!admin && (
                <p className="auth-links">
                    <button type="button" className="nav-button" onClick={() => setResetMode(true)}>
                        비밀번호 찾기
                    </button>
                    <Link to="/signup">회원가입</Link>
                </p>
            )}
        </section>
    );
}

/* 비밀번호 찾기: 이메일 인증(password-reset) → 새 비밀번호 설정 (POST /api/auth/password/reset) */
function PasswordReset({ onCancel, onDone }) {
    const [form, setForm] = useState({
        email: "",
        code: "",
        password: "",
        passwordConfirm: "",
    });
    const [sent, setSent] = useState(null); // 발송 결과 { expiresAt, ... }
    const [verified, setVerified] = useState(false);
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });

    async function send() {
        setMessage("");
        try {
            setSent(await sendCode("password-reset", "EMAIL", form.email));
            setMessage("인증번호를 보냈습니다. 메일을 확인해주세요. (5분 이내 입력)");
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function confirm() {
        setMessage("");
        try {
            await confirmCode("EMAIL", form.email, form.code);
            setVerified(true);
        } catch (e) {
            setMessage(errorText(e));
        }
    }

    async function submit(e) {
        e.preventDefault();
        if (form.password !== form.passwordConfirm) {
            setMessage("비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        setBusy(true);
        setMessage("");
        try {
            await api.post("/auth/password/reset", { email: form.email, password: form.password });
            onDone(form.email);
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="panel narrow auth">
            <h1>비밀번호 찾기</h1>
            <p className="muted">가입한 이메일로 인증한 뒤 새 비밀번호를 설정합니다.</p>
            <form onSubmit={submit}>
                <label>
                    이메일
                    <span className="row">
                        <input
                            name="email"
                            type="email"
                            value={form.email}
                            onChange={change}
                            readOnly={verified}
                            required
                            autoComplete="username"
                        />
                        {!verified && (
                            <button type="button" className="secondary" onClick={send} disabled={!form.email}>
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
                                name="code"
                                value={form.code}
                                onChange={change}
                                inputMode="numeric"
                                maxLength={6}
                                placeholder="숫자 6자리"
                            />
                            <button type="button" onClick={confirm} disabled={form.code.length !== 6}>
                                확인
                            </button>
                        </span>
                    </label>
                )}
                {verified && (
                    <>
                        <p className="ok">이메일 인증이 완료되었습니다.</p>
                        <label>
                            새 비밀번호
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
                            새 비밀번호 확인
                            <input
                                name="passwordConfirm"
                                type="password"
                                value={form.passwordConfirm}
                                onChange={change}
                                required
                                autoComplete="new-password"
                            />
                        </label>
                        <p className="muted">영문, 숫자, 특수문자를 모두 포함해 8~20자</p>
                    </>
                )}
                <Message text={message} />
                <button disabled={busy || !verified}>{busy ? "처리 중…" : "비밀번호 변경"}</button>
            </form>
            <p className="auth-links">
                <button type="button" className="nav-button" onClick={onCancel}>
                    로그인으로 돌아가기
                </button>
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
