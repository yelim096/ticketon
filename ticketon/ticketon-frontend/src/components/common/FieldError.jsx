import './FieldError.css';

/*
입력칸 바로 아래 오류 한 줄 (서버 INVALID_INPUT 의 칸별 메시지 · 화면 검사 결과 공용)
<FieldError message={fieldErrors.errors.title} />   message 가 비어 있으면 아무것도 그리지 않는다
*/
export default function FieldError({ message }) {
  if (!message) return null;
  return (
    <span className="form-field-error" role="alert">
      {message}
    </span>
  );
}
