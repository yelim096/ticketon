/*
입력칸 비우기 (ClearableInput · 비밀번호 칸의 [×] 버튼)
React 가 값 변경을 알아채도록 기본 setter 로 값을 바꾼 뒤 진짜 input 이벤트를 보낸다
→ 화면의 onChange(e.target.name / e.target.value)가 그대로 불리고, 입력 검사 안내(components/common/formValidation)도 함께 갱신된다
*/
export function clearInputValue(input) {
    if (!input) return;
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    setter.call(input, "");
    input.dispatchEvent(new Event("input", { bubbles: true }));
    input.focus();
}
