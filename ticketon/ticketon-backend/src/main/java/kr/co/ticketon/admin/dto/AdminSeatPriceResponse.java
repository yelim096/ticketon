package kr.co.ticketon.admin.dto;

import java.util.List;

/*
 * 회차 등록 화면의 "좌석 등급별 가격" 칸을 채우기 위한 정보.
 *   placeId·placeName : 좌석을 만들 세부 공연장 (예: FC000001-01 오페라극장). 좌석 정보가 없는 공연장이면 null
 *   priceGuidance     : 공연 가격 안내 원문 (관리자가 보고 고칠 수 있게 그대로 보여 줌)
 *   grades            : 등급별 좌석 수 + 가격 안내에서 읽은 가격 (못 읽으면 autoPrice = null → 관리자가 입력)
 */
public record AdminSeatPriceResponse(
        String placeId,
        String placeName,
        String priceGuidance,
        long totalSeats,
        List<Grade> grades
) {

    public record Grade(
            String grade,
            long seatCount,
            Long autoPrice
    ) {
    }

    /* 좌석 정보가 없는 공연장 → 좌석 없이 회차만 등록 */
    public static AdminSeatPriceResponse noSeats(String priceGuidance) {
        return new AdminSeatPriceResponse(null, null, priceGuidance, 0, List.of());
    }
}