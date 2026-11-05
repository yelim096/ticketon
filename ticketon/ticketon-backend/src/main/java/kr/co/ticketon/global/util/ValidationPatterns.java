package kr.co.ticketon.global.util;

/**
 * DTO 검증(@Pattern)에서 함께 쓰는 정규식.
 */
public final class ValidationPatterns {

    /** 아이디: 영문으로 시작, 영문·숫자·밑줄(_) 4~20자 (저장할 때 소문자로 바꿈) */
    public static final String LOGIN_ID = "^[A-Za-z][A-Za-z0-9_]{3,19}$";

    /** 비밀번호: 8~20자, 영문·숫자·특수문자 각 1자 이상, 공백 불가 */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d\\s])\\S{8,20}$";

    /**
     * 이름 (DB 는 member.nickname 칸에 저장): 한글(완성형)·영문만, 숫자·공백·특수문자·자음/모음 단독 불가.
     * 길이(2~20자)는 @Size 가 따로 확인하고, 앞뒤 공백은 저장할 때 지우므로 허용한다.
     */
    public static final String NAME = "^\\s*[\\uAC00-\\uD7A3A-Za-z]+\\s*$";

    /** 휴대폰 번호: 010-1234-5678 / 01012345678 형식. 빈 문자열은 '입력 안 함'으로 허용 */
    public static final String PHONE_OR_EMPTY = "^$|^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$";

    /** 휴대폰 번호(숫자만 남긴 뒤): 01012345678 */
    public static final String PHONE_DIGITS = "^01[0-9]{8,9}$";

    /** 인증번호: 숫자 6자리 */
    public static final String VERIFICATION_CODE = "^[0-9]{6}$";

    /** 선호 카테고리 코드: 대문자·밑줄 (performance.category 값과 같게) */
    public static final String CATEGORY = "^[A-Z_]{1,30}$";

    private ValidationPatterns() {
    }
}
