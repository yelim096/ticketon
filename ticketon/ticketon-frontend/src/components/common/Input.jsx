import ClearableInput from "./ClearableInput";

/*
공통 입력칸. <input> 과 같게 쓰고, clearable 을 주면 오른쪽에 [×] 지우기 버튼이 붙는다.
  <Input name="title" value={form.title} onChange={change} />
  <Input clearable name="id" value={form.id} onChange={change} />
*/
export default function Input({ clearable = false, ...props }) {
    return clearable ? <ClearableInput {...props} /> : <input {...props} />;
}