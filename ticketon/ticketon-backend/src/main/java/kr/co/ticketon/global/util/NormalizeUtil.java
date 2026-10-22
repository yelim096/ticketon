package kr.co.ticketon.global.util;

import java.util.Locale;

/**
 * 저장·비교 전에 입력값을 같은 형태로 맞춘다.
 * 아이디·이메일은 앞뒤 공백 제거 + 소문자, 전화번호는 숫자만 남긴다. (010-1234-5678 → 01012345678)
 */
public final class NormalizeUtil {

    private NormalizeUtil() {
    }

    /** 로그인 아이디: 앞뒤 공백 제거 + 소문자 */
    public static String loginId(String loginId) {
        if (loginId == null) {
            return null;
        }
        return loginId.trim().toLowerCase(Locale.ROOT);
    }

    /** 이메일: 앞뒤 공백 제거 + 소문자. 비어 있으면 null */
    public static String email(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 숫자만 남긴 전화번호. 비어 있으면 null */
    public static String phone(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? null : digits;
    }

    /** 앞뒤 공백 제거. 비어 있으면 null */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
