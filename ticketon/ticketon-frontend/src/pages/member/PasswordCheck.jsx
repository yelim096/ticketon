import { useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../../api/store";
import { errorText } from "../../api/api";
import { verifyMyPassword } from "../../services/memberService";
import ClearableInput from "../../components/common/ClearableInput";
import FieldError from "../../components/common/FieldError";

/*
회원정보 수정에 들어가기 전 비밀번호 다시 확인.
- 맞으면 onVerified() → 회원정보 수정 화면을 보여 준다
- 확인 결과는 저장하지 않는다 → 회원정보 수정에 들어올 때마다(새로고침 포함) 다시 묻는다
- 서버: POST /api/members/me/password/verify (틀리면 PASSWORD_MISMATCH, IP 별 요청 제한)
*/
export default function PasswordCheck({ onVerified }) {
    const user = useAuth((s) => s.user);
    const [password, setPassword] = useState("");
    const [error, setError] = useState("");
    const [busy, setBusy] = useState(false);

    async function submit(e) {
        e.preventDefault();
        if (!password) {
            setError("비밀번호를 입력해 주세요.");
            return;
        }
        setBusy(true);
        setError("");
        try {
            await verifyMyPassword(password);
            onVerified();
        } catch (err) {
            setError(err.response?.data?.code === "PASSWORD_MISMATCH"
                ? "비밀번호가 올바르지 않습니다. 다시 입력해 주세요."
                : errorText(err));
            setBusy(false);
        }
    }

    return (
        <section className="panel member member-verify">
            <h1>비밀번호 확인</h1>
            <p className="muted member-verify__desc">
                회원정보를 안전하게 지키기 위해 비밀번호를 한 번 더 입력해 주세요.
            </p>
            <form onSubmit={submit} noValidate>
                <label>
                    아이디
                    <input value={user?.id ?? ""} readOnly />
                </label>
                <label>
                    비밀번호
                    <ClearableInput
                        type="password"
                        value={password}
                        onChange={(e) => {
                            setPassword(e.target.value);
                            setError("");
                        }}
                        autoComplete="current-password"
                        autoFocus
                        aria-invalid={Boolean(error)}
                    />
                    <FieldError message={error} />
                </label>
                <div className="member-verify__actions">
                    <Link to="/mypage" className="member-verify__cancel">취소</Link>
                    <button disabled={busy}>{busy ? "확인 중…" : "확인"}</button>
                </div>
            </form>
        </section>
    );
}
