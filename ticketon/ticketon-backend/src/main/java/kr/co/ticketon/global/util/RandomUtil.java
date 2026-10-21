package kr.co.ticketon.global.util;

import java.security.SecureRandom;

/**
 * 인증번호·보안문자용 난수 생성.
 */
public final class RandomUtil {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DIGITS = "0123456789";

    private RandomUtil() {
    }

    /** 숫자 n자리 (앞자리 0 포함 가능). 예) "048213" */
    public static String numericCode(int length) {
        return randomString(DIGITS, length);
    }

    public static String randomString(String alphabet, int length) {
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        }
        return builder.toString();
    }

    public static int nextInt(int bound) {
        return RANDOM.nextInt(bound);
    }
}
