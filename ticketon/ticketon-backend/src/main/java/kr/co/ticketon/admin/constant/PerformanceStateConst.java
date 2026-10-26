package kr.co.ticketon.admin.constant;

import java.time.LocalDate;


public final class PerformanceStateConst {

    public static final String SCHEDULED = "01"; // 공연예정
    public static final String RUNNING = "02";   // 공연중
    public static final String ENDED = "03";     // 공연완료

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
}