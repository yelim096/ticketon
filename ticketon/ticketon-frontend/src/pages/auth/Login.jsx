import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../api/store";
import { api, errorText, PASSWORD_PATTERN } from "../../api/api";
import { AuthBrand, TypeSelect, ContactVerify } from "./Signup";
import "./Auth.css";

/*
로그인 (일반 회원 / 관리자)
<Login /> → POST /api/auth/login  회원·관리자 공용 (관리자 로그인 화면은 따로 없음)
           성공 시 회원은 /mypage, 관리자는 /admin

- 같은 아이디로 5번 실패하면 서버가 data.captchaRequired=true 를 준다.
  그때부터 보안문자(GET /api/auth/captcha)를 보여주고 X-Captcha-Id, X-Captcha-Answer 헤더로 함께 보낸다.
- 일반 로그인 화면에는 "비밀번호 찾기"(아이디 + 이메일 또는 휴대폰 인증 후 새 비밀번호 설정)가 있다.
*/
export default function Login() {
    const [form, setForm] = useState({
        id: "",
        password: "",
    });
    const [captcha, setCaptcha] = useState(null); // { captchaId, image, expiresInSeconds }
    const [captchaAnswer, setCaptchaAnswer] = useState("");
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const [resetMode, setResetMode] = useState(false);
    const navigate = useNavigate();
    const login = useAuth((s) => s.login);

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
                "/auth/login",
                { id: form.id, password: form.password },
                captcha ? { headers: { "X-Captcha-Id": captcha.captchaId, "X-Captcha-Answer": captchaAnswer } } : {}
            );
            login(res.data.data); // MemberDto
            // 일반 로그인 화면에서도 관리자는 관리자 대시보드로
            navigate(res.data.data.role === "ADMIN" ? "/admin" : "/mypage");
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
                onDone={(id) => {
                    setResetMode(false);
                    setForm({ id, password: "" });
                    setMessage("");
                    alert("비밀번호가 변경되었습니다. 새 비밀번호로 로그인해주세요.");
                }}
            />
        );
    }

    return (
        <section className="panel auth">
            <AuthBrand title={"다시 만나서\n반가워요"} desc={"아이디로 로그인하고\n보고 싶은 공연을 예매하세요."} />
            <div className="auth-body">
                <h1>로그인</h1>
                <form onSubmit={submit}>
                    <label>
                        아이디
                        <input
                            name="id"
                            value={form.id}
                            onChange={change}
                            required
                            maxLength={20}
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
                <p className="auth-links">
                    <button type="button" className="nav-button" onClick={() => setResetMode(true)}>
                        비밀번호 찾기
                    </button>
                    <Link to="/signup">회원가입</Link>
                </p>
            </div>
        </section>
    );
}

/*
비밀번호 찾기: 아이디 + 가입할 때 등록한 이메일 또는 휴대폰 인증(password-reset) → 새 비밀번호 설정
POST /api/auth/password/reset { id, password, email 또는 phone }
*/
function PasswordReset({ onCancel, onDone }) {
    const [form, setForm] = useState({
        id: "",
        password: "",
        passwordConfirm: "",
    });
    const [type, setType] = useState("EMAIL");
    const [target, setTarget] = useState("");
    const [verified, setVerified] = useState(false);
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    const change = (e) =>
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });

    function changeType(next) {
        setType(next);
        setTarget("");
        setVerified(false);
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
            await api.post("/auth/password/reset", {
                id: form.id,
                password: form.password,
                ...(type === "EMAIL" ? { email: target } : { phone: target.replace(/\D/g, "") }),
            });
            onDone(form.id);
        } catch (e) {
            setMessage(errorText(e));
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="panel auth">
            <AuthBrand title={"비밀번호를\n잊으셨나요?"} desc={"가입할 때 인증한 이메일 또는 휴대폰으로\n본인 확인 후 새 비밀번호를 설정하세요."} />
            <div className="auth-body">
                <h1>비밀번호 찾기</h1>
                <p className="muted">아이디와 가입할 때 인증한 이메일 또는 휴대폰 번호로 인증한 뒤 새 비밀번호를 설정합니다.</p>
                <form onSubmit={submit}>
                    <label>
                        아이디
                        <input
                            name="id"
                            value={form.id}
                            onChange={change}
                            readOnly={verified}
                            required
                            maxLength={20}
                            autoComplete="username"
                        />
                    </label>
                    <TypeSelect type={type} onChange={changeType} disabled={verified} />
                    <ContactVerify
                        key={type}
                        purpose="password-reset"
                        // 아이디를 함께 보내 그 아이디에 등록된 이메일·휴대폰인지 확인 (휴대폰으로 가입했는데 이메일을 고른 경우 등 안내)
                        params={{ id: form.id.trim() }}
                        beforeSend={() => (form.id.trim() ? "" : "아이디를 먼저 입력해주세요.")}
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
                    {verified && (
                        <>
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
