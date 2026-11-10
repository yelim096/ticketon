import { useEffect, useState } from "react";
import { Link, useNavigate, useLocation } from "react-router-dom";
import { useAuth } from "../../api/store";
import { errorText, PASSWORD_PATTERN, SAVED_ID_KEYS } from "../../api/api";
import { adminLogin as adminLoginRequest, getLoginCaptcha, login as loginRequest, resetPassword } from "../../services/authService";
import { AuthBrand, TypeSelect, ContactVerify, PasswordInput, FieldHint } from "./Signup";
import useFieldErrors from "../../hooks/useFieldErrors";
import ClearableInput from "../../components/common/ClearableInput";
import "./Auth.css";

/*
로그인 (일반 회원 / 관리자 화면 분리, 디자인은 같음)
<Login />       /login       → POST /api/auth/login        성공 시 인덱스(/) (로그인 필요 화면에서 왔으면 그 화면)
<Login admin /> /admin/login → POST /api/auth/admin/login  성공 시 관리자 대시보드(/admin)
- 회원 화면에 관리자 계정 → "관리자 로그인에서 로그인해 주세요" (아래 관리자 로그인 링크)
- 관리자 화면에 회원 계정 → 아이디·비밀번호 불일치와 같은 안내

- 같은 아이디로 5번 실패하면 서버가 data.captchaRequired=true 를 준다.
  그때부터 보안문자(GET /api/auth/captcha)를 보여주고 X-Captcha-Id, X-Captcha-Answer 헤더로 함께 보낸다.
- 일반 로그인 화면에는 "비밀번호 찾기"(아이디 + 이메일 또는 휴대폰 인증 후 새 비밀번호 설정)가 있다.
- "아이디 저장"을 체크하고 로그인에 성공하면 아이디만 이 브라우저(localStorage)에 저장해
  다음에 로그인 화면을 열 때 채워 준다. (비밀번호는 저장하지 않는다)
  회원·관리자 화면은 따로 저장하고, 로그아웃하면 둘 다 지운다 (api.js logout).
*/

// 저장된 아이디 읽기 (사생활 보호 모드 등으로 localStorage 를 못 쓰면 빈 값)
function readSavedId(key) {
    try {
        return localStorage.getItem(key) ?? "";
    } catch {
        return "";
    }
}

// 아이디 저장 / 삭제 (id 가 빈 값이면 삭제)
function writeSavedId(key, id) {
    try {
        if (id) {
            localStorage.setItem(key, id);
        } else {
            localStorage.removeItem(key);
        }
    } catch {
        // 저장할 수 없는 환경이면 조용히 넘어간다 (로그인에는 영향 없음)
    }
}

export default function Login({ admin = false }) {
    const savedIdKey = admin ? SAVED_ID_KEYS.admin : SAVED_ID_KEYS.member;
    useEffect(() => {
        window.scrollTo(0, 0);
    }, []);
    const [form, setForm] = useState(() => ({
        id: readSavedId(savedIdKey),
        password: "",
    }));
    // 저장된 아이디가 있으면 체크된 상태로 시작
    const [saveId, setSaveId] = useState(() => readSavedId(savedIdKey) !== "");
    const [captcha, setCaptcha] = useState(null); // { captchaId, image, expiresInSeconds }
    const [captchaAnswer, setCaptchaAnswer] = useState("");
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);
    const [resetMode, setResetMode] = useState(false);
    const server = useFieldErrors(); // 서버 검증 오류(INVALID_INPUT) 칸별 메시지
    const navigate = useNavigate();
    const login = useAuth((s) => s.login);
    const location = useLocation();

    const change = (e) => {
        server.clear(e.target.name);
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });
    };

    async function loadCaptcha() {
        setCaptchaAnswer("");
        try {
            const { data } = await getLoginCaptcha();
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
            const request = admin ? adminLoginRequest : loginRequest;
            const res = await request(
                { id: form.id, password: form.password },
                captcha ? { captchaId: captcha.captchaId, answer: captchaAnswer } : null
            );
            // 로그인에 성공했을 때만 아이디 저장 여부를 반영한다
            finishLogin(res.data.data);
        } catch (e) {
            // 칸별 오류가 있으면 칸 아래에만, 없으면(아이디·비밀번호 불일치 등) 아래 안내 한 줄로
            setMessage(server.setFrom(e, ["id", "password"]) ? "" : errorText(e));
            // 보안문자는 한 번 검증하면 폐기되므로 실패할 때마다 새로 받는다
            if (e.response?.data?.data?.captchaRequired || captcha) {
                await loadCaptcha();
            }
        } finally {
            setBusy(false);
        }
    }

    // 로그인 성공
    function finishLogin(member) {
        // 로그인에 성공했을 때만 아이디 저장 여부를 반영한다
        writeSavedId(savedIdKey, saveId ? form.id.trim() : "");
        login(member); // MemberDto

        // 관리자 로그인 → 관리자 대시보드
        if (admin) {
            navigate("/admin", { replace: true });
            return;
        }

        // 회원 → 인덱스. 로그인 전 이동하려던 페이지가 있으면 해당 페이지로 복귀
        const from = location.state?.from;
        const returnPath = from
            ? `${from.pathname || ""}${from.search || ""}${from.hash || ""}`
            : "/";

        navigate(
            returnPath.startsWith("/") && returnPath !== "/login" ? returnPath : "/",
            { replace: true }
        );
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
            {admin ? (
                <AuthBrand title={"관리자\n로그인"} desc={"관리자 계정으로 로그인하고\n공연·예매·회원을 관리하세요."} />
            ) : (
                <AuthBrand title={"다시 만나서\n반가워요"} desc={"아이디로 로그인하고\n보고 싶은 공연을 예매하세요."} />
            )}
            <div className="auth-body">
                <h1>{admin ? "관리자 로그인" : "로그인"}</h1>
                <form onSubmit={submit}>
                    <label>
                        아이디
                        <ClearableInput
                            name="id"
                            value={form.id}
                            onChange={change}
                            required
                            maxLength={20}
                            autoComplete="username"
                            autoFocus={!form.id}
                            aria-invalid={Boolean(server.errors.id)}
                        />
                    </label>
                    <FieldHint error={server.errors.id} />
                    <label>
                        비밀번호
                        <PasswordInput
                            name="password"
                            value={form.password}
                            onChange={change}
                            required
                            autoComplete="current-password"
                            autoFocus={form.id !== ""}
                            aria-invalid={Boolean(server.errors.password)}
                        />
                    </label>
                    <FieldHint error={server.errors.password} />
                    <label className="save-id">
                        <input
                            type="checkbox"
                            checked={saveId}
                            onChange={(e) => {
                                setSaveId(e.target.checked);
                                // 체크를 풀면 저장해 둔 아이디를 바로 지운다
                                if (!e.target.checked) writeSavedId(savedIdKey, "");
                            }}
                        />
                        아이디 저장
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
                                <ClearableInput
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
                    {admin ? (
                        <Link to="/login">회원 로그인</Link>
                    ) : (
                        <Link to="/signup">회원가입</Link>
                    )}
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
    const fieldErrors = useFieldErrors(); // 칸별 안내 (화면 검사 + 서버 INVALID_INPUT)

    const change = (e) => {
        fieldErrors.clear(e.target.name);
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        });
    };

    function changeType(next) {
        setType(next);
        setTarget("");
        setVerified(false);
    }

    async function submit(e) {
        e.preventDefault();
        if (form.password !== form.passwordConfirm) {
            fieldErrors.show("passwordConfirm", "비밀번호 확인이 일치하지 않습니다.");
            return;
        }
        setBusy(true);
        setMessage("");
        try {
            await resetPassword({
                id: form.id,
                password: form.password,
                ...(type === "EMAIL" ? { email: target } : { phone: target.replace(/\D/g, "") }),
            });
            onDone(form.id);
        } catch (e) {
            setMessage(fieldErrors.setFrom(e, ["id", "password"]) ? "" : errorText(e));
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
                        <ClearableInput
                            name="id"
                            value={form.id}
                            onChange={change}
                            readOnly={verified}
                            required
                            maxLength={20}
                            autoComplete="username"
                            aria-invalid={Boolean(fieldErrors.errors.id)}
                        />
                    </label>
                    <FieldHint error={fieldErrors.errors.id} />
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
                                <PasswordInput
                                    name="password"
                                    value={form.password}
                                    onChange={change}
                                    required
                                    pattern={PASSWORD_PATTERN}
                                    title="영문, 숫자, 특수문자를 모두 포함해 8~20자"
                                    autoComplete="new-password"
                                    aria-invalid={Boolean(fieldErrors.errors.password)}
                                />
                            </label>
                            <FieldHint error={fieldErrors.errors.password} />
                            <label>
                                새 비밀번호 확인
                                <PasswordInput
                                    name="passwordConfirm"
                                    value={form.passwordConfirm}
                                    onChange={change}
                                    required
                                    autoComplete="new-password"
                                    aria-invalid={Boolean(fieldErrors.errors.passwordConfirm)}
                                />
                            </label>
                            <FieldHint error={fieldErrors.errors.passwordConfirm} />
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
