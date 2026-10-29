package kr.co.ticketon.admin.constant;

import java.time.LocalDate;
import java.util.Map;

/*
 * 공연 상태(performance.prfstate) 값.
 *
 * KOPIS 수집(최현이 님 KopisApiService)은 prfstate 에 한글 이름(공연예정/공연중/공연완료)을 저장하고,
 * 사용자 화면(PerformanceService)도 "공연중" 으로 조회한다 → 팀 기준은 한글 이름.
 * 관리자가 등록하는 공연도 같은 한글 이름으로 저장해야 사용자 화면에 나온다.
 *
 * 예전에 코드(01/02/03)로 저장된 데이터가 남아 있을 수 있어서, 검색할 때는 이름·코드 둘 다 찾는다.
 */
public final class PerformanceStateConst {

    public static final String SCHEDULED = "공연예정";
    public static final String RUNNING = "공연중";
    public static final String ENDED = "공연완료";

    // KOPIS 코드 ↔ 이름 (검색 때 둘 다 찾기 위해)
    private static final Map<String, String> CODE_TO_NAME = Map.of(
            "01", SCHEDULED,
            "02", RUNNING,
            "03", ENDED);
    private static final Map<String, String> NAME_TO_CODE = Map.of(
            SCHEDULED, "01",
            RUNNING, "02",
            ENDED, "03");

    private PerformanceStateConst() {
    }

    // 공연 기간과 오늘 날짜로 상태를 정한다
    public static String of(LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (today.isBefore(startDate)) {
            return SCHEDULED;
        }
        if (today.isAfter(endDate)) {
            return ENDED;
        }
        return RUNNING;
    }

    /* 화면에서 '02' 든 '공연중' 이든 받아서 이름으로 맞춘다 (모르는 값은 그대로) */
    public static String toName(String state) {
        return CODE_TO_NAME.getOrDefault(state, state);
    }

    /* 이름에 해당하는 코드 (없으면 이름 그대로 → 검색 조건이 같은 값 두 번이 될 뿐) */
    public static String toCode(String name) {
        return NAME_TO_CODE.getOrDefault(name, name);
    }
}