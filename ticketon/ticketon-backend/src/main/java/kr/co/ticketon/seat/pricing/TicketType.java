package kr.co.ticketon.seat.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum TicketType {
    GENERAL("일반", 0),
    STUDENT("학생 할인", 30),
    DISABLED_VETERAN("장애인 및 국가유공자", 50);

    private final String label;
    private final int discountPercent;

    TicketType(String label, int discountPercent) {
        this.label = label;
        this.discountPercent = discountPercent;
    }

    public String getLabel() { return label; }
    public int getDiscountPercent() { return discountPercent; }

    /** 할인 적용 후 좌석 1개 가격. 1,000원 단위로 반올림(HALF_UP). */
    public BigDecimal apply(BigDecimal price) {
        if (discountPercent == 0) return price;
        BigDecimal discounted = price
                .multiply(BigDecimal.valueOf(100 - discountPercent))
                .divide(BigDecimal.valueOf(100));
        return discounted
                .divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(1000));
    }
}