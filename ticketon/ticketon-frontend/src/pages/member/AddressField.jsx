import { useState } from "react";
import { notice } from "../../api/api";
import FieldError from "../../components/common/FieldError";

/*
회원 주소 입력 (회원가입 · 회원정보 수정 공용). 스타일은 Auth.css 의 .address-field
주소 입력: [주소 검색](카카오 우편번호 서비스) → 우편번호·기본 주소 채움 → 상세 주소 직접 입력
- 우편번호 서비스 스크립트는 필요할 때 한 번만 불러온다 (키 발급 없이 무료)
- 스크립트를 못 불러오면(사내망 차단 등) 기본 주소를 직접 입력할 수 있게 열어 둔다
- [주소 지우기]: 세 칸을 모두 비운다 → 저장하면 주소 삭제
*/
const POSTCODE_SCRIPT = "https://t1.daumcdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js";
let postcodeLoading = null;

function loadPostcode() {
    if (window.daum?.Postcode) {
        return Promise.resolve(window.daum.Postcode);
    }
    postcodeLoading ??= new Promise((resolve, reject) => {
        const script = document.createElement("script");
        script.src = POSTCODE_SCRIPT;
        script.async = true;
        script.onload = () => (window.daum?.Postcode ? resolve(window.daum.Postcode) : reject(new Error("postcode")));
        script.onerror = () => reject(new Error("postcode"));
        document.head.appendChild(script);
    }).catch((e) => {
        postcodeLoading = null; // 다음에 다시 시도할 수 있게
        throw e;
    });
    return postcodeLoading;
}

/* error: 이 칸들에 대한 오류 한 줄 (우편번호·주소·상세 주소 중 하나) — 주어지면 칸 묶음 아래에 표시 */
export default function AddressField({ zipCode, address, addressDetail, onChange, onMessage, error, errorField }) {
    const [manual, setManual] = useState(false); // 검색을 못 쓸 때 직접 입력

    async function search() {
        onMessage("");
        try {
            const Postcode = await loadPostcode();
            new Postcode({
                oncomplete: (data) => {
                    // 도로명 주소 우선, 없으면 지번 주소. 건물명이 있으면 괄호로 덧붙인다
                    const base = data.roadAddress || data.jibunAddress || data.address;
                    const extra = data.buildingName ? ` (${data.buildingName})` : "";
                    onChange({ zipCode: data.zonecode, address: `${base}${extra}`, addressDetail: "" });
                    // 상세 주소 칸으로 바로 이동
                    setTimeout(() => document.getElementById("member-address-detail")?.focus(), 0);
                },
            }).open();
        } catch {
            setManual(true);
            onMessage(notice.info("주소 검색을 불러오지 못했어요. 우편번호와 주소를 직접 입력해 주세요."));
        }
    }

    return (
        <div className="address-field">
            <label htmlFor="member-zip">
                주소 <span className="optional">(선택)</span>
            </label>
            <div className="row">
                <input
                    id="member-zip"
                    value={zipCode}
                    onChange={(e) => onChange({ zipCode: e.target.value.replace(/\D/g, "").slice(0, 5) })}
                    readOnly={!manual}
                    inputMode="numeric"
                    placeholder="우편번호"
                    aria-label="우편번호"
                    aria-invalid={Boolean(error) && errorField === "zipCode"}
                />
                <button type="button" className="secondary" onClick={search}>
                    주소 검색
                </button>
            </div>
            <input
                value={address}
                onChange={(e) => onChange({ address: e.target.value })}
                readOnly={!manual}
                maxLength={200}
                placeholder="주소 검색으로 입력해 주세요"
                aria-label="기본 주소"
                aria-invalid={Boolean(error) && errorField === "address"}
            />
            <input
                id="member-address-detail"
                value={addressDetail}
                onChange={(e) => onChange({ addressDetail: e.target.value })}
                maxLength={100}
                placeholder="상세 주소 (동·호수 등)"
                aria-label="상세 주소"
                disabled={!address.trim()}
                aria-invalid={Boolean(error) && errorField === "addressDetail"}
            />
            <FieldError message={error} />
            {(zipCode || address || addressDetail) && (
                <button
                    type="button"
                    className="address-clear"
                    onClick={() => onChange({ zipCode: "", address: "", addressDetail: "" })}
                >
                    주소 지우기
                </button>
            )}
        </div>
    );
}
