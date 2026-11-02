import { useCallback, useState } from "react";
import { fieldErrorsOf } from "../components/common/errorPageStatus";

/*
서버 검증 오류(INVALID_INPUT)를 입력칸 아래에 보여 주기 위한 상태.
  const fieldErrors = useFieldErrors();
  catch (e) { if (!fieldErrors.setFrom(e)) alert(errorText(e)); }   // 칸별 오류가 있으면 true
  fieldErrors.setFrom(e, ['fromDate', 'toDate'])                       // 화면에 칸이 있는 이름만 셀 때 (나머지는 alert 로)
  fieldErrors.show('reason', '사유를 입력해 주세요.')                     // 화면에서 먼저 검사한 결과도 같은 자리에
  onChange 에서 fieldErrors.clear(name)                              // 고친 칸의 안내는 지운다
  <FieldError message={fieldErrors.errors.title} />
*/
export default function useFieldErrors() {
    const [errors, setErrors] = useState({});

    const setFrom = useCallback((error, shownNames) => {
        const fields = fieldErrorsOf(error);
        setErrors(fields);
        const names = Object.keys(fields);
        return shownNames ? names.some((name) => shownNames.includes(name)) : names.length > 0;
    }, []);

    const show = useCallback((name, message) => {
        setErrors({ [name]: message });
    }, []);

    const clear = useCallback((name) => {
        setErrors((prev) => {
            if (!name) {
                return Object.keys(prev).length ? {} : prev;
            }
            if (!(name in prev)) {
                return prev;
            }
            const next = { ...prev };
            delete next[name];
            return next;
        });
    }, []);

    return { errors, setFrom, show, clear };
}
