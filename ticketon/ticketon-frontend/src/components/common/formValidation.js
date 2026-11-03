import "./FieldError.css";

/*
브라우저 기본 입력 검사 말풍선("이 입력란을 작성하세요.") 대신 사이트 공통 안내(FieldError 와 같은 모양)를 칸 아래에 보여 준다.

input 의 required · pattern · minLength · type="email" · min/max 같은 검사는 그대로 쓰고,
브라우저가 검사에 실패해 'invalid' 이벤트를 보낼 때 말풍선만 막고 우리 문구로 바꾼다.
- 화면마다 코드를 고치지 않아도 사이트·관리자 모든 폼에 적용된다 (AppRouter 에서 한 번 설치)
- 첫 번째 잘못된 칸으로 이동(스크롤·포커스)한다
- 칸을 고쳐 올바른 값이 되면 안내가 사라진다
- pattern 칸은 title 에 적어 둔 형식 설명을 문구로 쓴다
*/

const NATIVE_ATTR = "data-native-error"; // 이 모듈이 넣은 안내·표시에만 붙여, 화면 코드가 넣은 것과 섞이지 않게 한다

function messageOf(field) {
    const v = field.validity;
    const isCheck = field.type === "checkbox" || field.type === "radio";
    if (v.valueMissing) {
        if (isCheck) return "필수 항목에 체크해 주세요.";
        if (field.tagName === "SELECT") return "항목을 선택해 주세요.";
        return "필수 입력 항목입니다.";
    }
    if (v.typeMismatch) {
        if (field.type === "email") return "이메일 형식으로 입력해 주세요. (예: name@example.com)";
        if (field.type === "url") return "주소 형식으로 입력해 주세요.";
        return "형식에 맞게 입력해 주세요.";
    }
    if (v.patternMismatch) return field.title ? `${field.title} 형식으로 입력해 주세요.` : "형식에 맞게 입력해 주세요.";
    if (v.tooShort) return `${field.minLength}자 이상 입력해 주세요.`;
    if (v.tooLong) return `${field.maxLength}자 이하로 입력해 주세요.`;
    if (v.rangeUnderflow) return `${Number(field.min).toLocaleString()} 이상으로 입력해 주세요.`;
    if (v.rangeOverflow) return `${Number(field.max).toLocaleString()} 이하로 입력해 주세요.`;
    if (v.stepMismatch) return "올바른 단위로 입력해 주세요.";
    if (v.badInput) return "숫자로 입력해 주세요.";
    return field.validationMessage || "입력값을 확인해 주세요.";
}

// 안내를 넣을 자리: 칸 바로 뒤. 단, 칸이 묶음 안에 있으면 그 묶음 뒤에 둔다
// - 가로로 놓인 묶음 (입력칸 + 버튼, 예: 아이디 + 중복 확인)
// - 위치를 잡아 둔 묶음 (입력칸 + 그 위에 겹친 버튼, 예: 비밀번호 + 눈 아이콘)
//   → 묶음 안에 넣으면 묶음 높이가 늘어 겹친 버튼이 아래로 밀린다
function anchorOf(field) {
    if (field.type === "checkbox" || field.type === "radio") {
        return field.closest("label") ?? field;
    }
    let node = field;
    while (node.parentElement && !["LABEL", "FORM", "FIELDSET"].includes(node.parentElement.tagName)) {
        const style = window.getComputedStyle(node.parentElement);
        const horizontal = (style.display.includes("flex") && !style.flexDirection.startsWith("column"))
            || style.display.includes("grid");
        const positioned = style.position !== "static";
        if (!horizontal && !positioned) break;
        node = node.parentElement;
    }
    return node;
}

function errorNodeAfter(anchor) {
    const next = anchor.nextElementSibling;
    return next && next.hasAttribute(NATIVE_ATTR) ? next : null;
}

// 화면이 이미 같은 자리에 자기 오류 문구를 띄웠는지 (회원가입 형식 안내 · 서버 칸별 오류 등) → 있으면 겹쳐 띄우지 않는다
function pageErrorAfter(anchor) {
    const isPageError = (node) => Boolean(node && !node.hasAttribute(NATIVE_ATTR)
        && node.matches(".field-hint.is-error, .form-field-error") && node.textContent.trim());
    let next = anchor.nextElementSibling;
    if (next && next.hasAttribute(NATIVE_ATTR)) next = next.nextElementSibling;
    if (isPageError(next)) return true;
    // 칸이 label 안 마지막이면, 화면 안내는 보통 label 바로 다음에 있다 (회원가입 FieldHint)
    const label = anchor.parentElement?.tagName === "LABEL" ? anchor.parentElement : null;
    return Boolean(label && !next && isPageError(label.nextElementSibling));
}

function show(field) {
    const anchor = anchorOf(field);
    let node = errorNodeAfter(anchor);
    if (pageErrorAfter(anchor)) {
        node?.remove();
        return;
    }
    if (!node) {
        node = document.createElement("span");
        node.className = "form-field-error";
        node.setAttribute("role", "alert");
        node.setAttribute(NATIVE_ATTR, "");
        anchor.insertAdjacentElement("afterend", node);
    }
    node.textContent = messageOf(field);
    if (field.getAttribute("aria-invalid") !== "true") {
        field.setAttribute("aria-invalid", "true");
        field.setAttribute(NATIVE_ATTR, "");
    }
}

function clear(field) {
    errorNodeAfter(anchorOf(field))?.remove();
    if (field.hasAttribute(NATIVE_ATTR)) {
        field.removeAttribute(NATIVE_ATTR);
        field.removeAttribute("aria-invalid");
    }
}

let installed = false;
let focusedThisRound = false; // 한 번 제출할 때 잘못된 칸이 여러 개면 첫 칸으로만 이동

export function installFormValidation() {
    if (installed || typeof document === "undefined") return;
    installed = true;

    document.addEventListener("invalid", (event) => {
        const field = event.target;
        if (!(field instanceof HTMLElement) || !("validity" in field)) return;
        event.preventDefault(); // 브라우저 말풍선 끄기
        show(field);
        if (!focusedThisRound) {
            focusedThisRound = true;
            field.scrollIntoView({ block: "center", behavior: "smooth" });
            field.focus({ preventScroll: true });
            setTimeout(() => { focusedThisRound = false; }, 0);
        }
    }, true);

    // 고쳐서 올바른 값이 되면 안내를 지운다
    const recheck = (event) => {
        const field = event.target;
        if (!(field instanceof HTMLElement) || !("validity" in field)) return;
        if (field.validity.valid) {
            clear(field);
        } else if (errorNodeAfter(anchorOf(field))) {
            show(field); // 이미 안내가 떠 있으면 바뀐 이유로 문구만 갱신
        }
    };
    document.addEventListener("input", recheck, true);
    document.addEventListener("change", recheck, true);
}
