import { Link } from "react-router-dom";
import { SUPPORT_EMAIL, SUPPORT_INQUIRY_PATH, WITHDRAWN_RETENTION_TEXT } from "../../utils/memberPolicy";

/*
탈퇴 후 회원정보 보관 안내 — 회원가입(약관 동의 아래)과 회원 탈퇴 화면에서 같은 문구를 쓴다.
<WithdrawalNotice />           가입 화면: 개인정보 수집·이용 동의에 덧붙이는 안내
<WithdrawalNotice withdraw />  탈퇴 화면: 포인트 소멸 등 탈퇴할 때 알아야 할 내용까지
*/
export default function WithdrawalNotice({ withdraw = false }) {
    return (
        <div className="withdrawal-notice" role="note">
            <p className="withdrawal-notice__title">{withdraw ? "탈퇴 전에 꼭 확인해 주세요" : "회원 탈퇴 시 개인정보 보관 안내"}</p>
            <ul>
                <li>
                    회원 탈퇴 후에도 회원정보(아이디·이메일·휴대폰 번호·닉네임·주소)는 분쟁 처리와 부정 이용 방지를 위해
                    <strong> 탈퇴일로부터 {WITHDRAWN_RETENTION_TEXT}간 데이터베이스에 보관</strong>한 뒤 파기합니다.
                </li>
                <li>보관 기간에는 같은 이메일로 다시 가입할 수 없습니다.</li>
                <li>
                    즉시 파기를 원하시면 <Link to={SUPPORT_INQUIRY_PATH}>고객센터 1:1 문의</Link>
                    {withdraw ? "(탈퇴 전에 남겨 주세요)" : ""} 또는 이메일(
                    <a href={`mailto:${SUPPORT_EMAIL}`}>{SUPPORT_EMAIL}</a>)로 요청해 주세요. 확인 후 지체 없이 파기합니다.
                </li>
                <li>예매·결제 기록은 전자상거래법에 따라 5년간 별도로 보관됩니다.</li>
                {withdraw && <li>보유 포인트는 탈퇴와 함께 사라지며, 탈퇴는 되돌릴 수 없습니다.</li>}
            </ul>
        </div>
    );
}
