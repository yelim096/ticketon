package kr.co.ticketon.admin.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * 공연 가격 안내 글자(performance.pcseguidance) → { 등급 : 가격 }.
 *
 * KOPIS 가격 안내는 형식이 정해져 있지 않아서 "등급이름 + 숫자 + 원" 모양만 찾아 읽는다.
 *   "VIP석 150,000원, R석 120,000원, S석 90,000원" → { VIP: 150000, R: 120000, S: 90000 }
 *   "전석 50,000원"                                 → { *: 50000 }   (* = 모든 등급)
 *   "1층 R석 100,000원 / 2층 S석 70,000원"          → { R: 100000, S: 70000 }
 *   "무료", "가격 미정"                              → {}  (못 읽으면 관리자가 화면에서 입력)
 *   같은 등급이 두 번 나오면 처음 값을 쓴다 (화면에서 관리자가 고칠 수 있음)
 */
public final class SeatPriceParser {

    /* 모든 등급에 적용되는 가격의 키 ("전석") */
    public static final String ALL = "*";

    // 등급이름(영문·한글) + (석) + 숫자(천 단위 쉼표 허용) + 원
    private static final Pattern PRICE = Pattern.compile(
            "([A-Za-z가-힣]+)\\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)\\s*원");

    private SeatPriceParser() {
    }

    public static Map<String, Long> parse(String guidance) {
        Map<String, Long> prices = new LinkedHashMap<>();
        if (guidance == null || guidance.isBlank()) {
            return prices;
        }
        Matcher m = PRICE.matcher(guidance);
        while (m.find()) {
            String raw = m.group(1);
            String key = "전석".equals(raw) ? ALL : normalize(raw);
            if (key.isEmpty()) {
                continue;
            }
            long price = Long.parseLong(m.group(2).replace(",", ""));
            prices.putIfAbsent(key, price);
        }
        return prices;
    }

    /*
     * 등급 이름 비교용: 앞뒤 공백 제거, 영문 대문자, 끝의 "석" 제거.
     * "VIP석" · "vip" · "VIP" → "VIP"  /  venue_seat.seat_grade 값도 같은 방식으로 바꿔서 비교한다
     */
    public static String normalize(String grade) {
        if (grade == null) {
            return "";
        }
        String value = grade.trim().toUpperCase(Locale.ROOT);
        if (value.length() > 1 && value.endsWith("석")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}