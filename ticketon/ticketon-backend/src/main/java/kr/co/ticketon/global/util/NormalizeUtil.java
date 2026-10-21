package kr.co.ticketon.global.util;

import java.util.Locale;

/**
 * 저장·비교 전에 입력값을 같은 형태로 맞춘다.
 * 이메일은 앞뒤 공백 제거 + 소문자, 전화번호는 숫자만 남긴다. (010-1234-5678 → 01012345678)
 */
public final class NormalizeUtil {

    private NormalizeUtil() {
    }

    public static String email(String email) {
        if (email == null) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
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
