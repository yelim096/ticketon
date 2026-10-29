package kr.co.ticketon.seat.pricing;

import java.math.BigDecimal;
import java.util.List;

import kr.co.ticketon.seat.entity.ScheduleSeat;

/** 좌석별 권종 규칙: 휠체어석은 '장애인 및 국가유공자' 하나로 고정. */
public final class SeatPricing {

    private SeatPricing() {}

    public static TicketType resolve(ScheduleSeat seat, TicketType requested) {
        if (seat.getVenueSeat().isWheelchair()) return TicketType.DISABLED_VETERAN;
        return requested == null ? TicketType.GENERAL : requested;
    }

    public static List<TicketType> allowedTypes(ScheduleSeat seat) {
        return seat.getVenueSeat().isWheelchair()
                ? List.of(TicketType.DISABLED_VETERAN)
                : List.of(TicketType.values());
    }

    public static BigDecimal price(ScheduleSeat seat, TicketType type) {
        return type.apply(seat.getPrice());
    }

    /** 좌석 지도에 표시할 가격 (휠체어석은 50% 적용가). */
    public static BigDecimal displayPrice(ScheduleSeat seat) {
        return price(seat, resolve(seat, TicketType.GENERAL));
    }
}