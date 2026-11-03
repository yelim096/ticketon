import { useRef } from "react";
import { clearInputValue } from "./clearInput";
import "./ClearableInput.css";

/*
입력칸 오른쪽에 [×] 지우기 버튼이 붙은 input. 값이 있을 때만 보이고, 누르면 비운 뒤 칸에 커서를 둔다.
사용법은 <input> 과 같다: <ClearableInput name="id" value={form.id} onChange={change} ... />

지울 때 진짜 input 이벤트를 일으키므로 화면의 onChange 가 그대로 불린다 (e.target.name / e.target.value 사용 가능).
→ 화면 코드를 따로 고칠 필요가 없고, 입력 검사 안내(components/common/formValidation)도 함께 갱신된다.
*/
export function ClearButton({ onClear, className = "" }) {
    return (
        <button
            type="button"
            className={`clearable__btn ${className}`.trim()}
            aria-label="입력 지우기"
            title="입력 지우기"
            tabIndex={-1}
            onMouseDown={(e) => e.preventDefault()} // 누르는 순간 칸에서 포커스가 빠지지 않게
            onClick={onClear}
        >
            <svg viewBox="0 0 20 20" width="18" height="18" aria-hidden="true">
                <circle cx="10" cy="10" r="9" fill="currentColor" />
                <path d="M7 7l6 6M13 7l-6 6" stroke="#ffffff" strokeWidth="1.8" strokeLinecap="round" />
            </svg>
        </button>
    );
}

export default function ClearableInput({ className = "", ...props }) {
    const ref = useRef(null);
    const hasValue = String(props.value ?? "") !== "";
    const show = hasValue && !props.readOnly && !props.disabled;
    return (
        <span className={`clearable ${className}`.trim()}>
            <input ref={ref} {...props} />
            {show && <ClearButton onClear={() => clearInputValue(ref.current)} />}
        </span>
    );
}
