package kr.co.ticketon.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/*
 * 관리자 공연 등록 요청.
 * 길이 제한은 performance 테이블 컬럼 길이에 맞춘다.
 * 공연 ID와 상태(prfstate)는 서버에서 정한다 (화면에서 받지 않음).
 */
public record AdminPerformanceCreateRequest(

        @NotBlank(message = "공연명은 필수입니다.")
        @Size(max = 200, message = "공연명은 200자 이하로 입력해 주세요.")
        String title,

        @NotBlank(message = "장르는 필수입니다.")
        @Size(max = 50, message = "장르는 50자 이하로 입력해 주세요.")
        String genre,

        // 회차를 만들려면 공연장이 있어야 해서 필수 (AdminScheduleService의 SCHEDULE_VENUE_REQUIRED)
        @NotBlank(message = "공연장은 필수입니다.")
        @Size(max = 20)
        String venueId,

        // 세부 공연장(홀) = venue_place.mt13id. 공연시설에 홀이 있으면 서비스에서 필수로 검사한다
        // (회차 좌석을 어느 홀 배치도로 만들지 정하는 값 → performance.prfplccd 에 저장)
        @Size(max = 30, message = "세부 공연장 값이 올바르지 않습니다.")
        String placeId,

        @NotNull(message = "공연 시작일은 필수입니다.")
        LocalDate startDate,

        @NotNull(message = "공연 종료일은 필수입니다.")
        LocalDate endDate,

        @Size(max = 50, message = "관람 시간은 50자 이하로 입력해 주세요.")
        String runtime,          // 예: 2시간 30분

        @Size(max = 100, message = "관람 연령은 100자 이하로 입력해 주세요.")
        @Pattern(regexp = "^(전체 관람가|만 [0-9]{1,2}세 이상)$",
                message = "관람 연령은 숫자로 입력해 주세요. (예: 만 8세 이상)")
        String age,              // 예: 만 8세 이상

        @Size(max = 2000, message = "출연진은 2000자 이하로 입력해 주세요.")
        String cast,

        @Size(max = 200, message = "제작사는 200자 이하로 입력해 주세요.")
        String producer,

        @Size(max = 500, message = "가격 안내는 500자 이하로 입력해 주세요.")
        @Pattern(regexp = "^[A-Za-z0-9가-힣]{1,10}석 (0|[1-9][0-9]{0,2}(,[0-9]{3})*)원"
                + "(, [A-Za-z0-9가-힣]{1,10}석 (0|[1-9][0-9]{0,2}(,[0-9]{3})*)원)*$",
                message = "가격 안내는 등급과 숫자 가격으로 입력해 주세요. (예: VIP석 150,000원)")
        String priceGuidance,    // 예: VIP석 150,000원, R석 120,000원

        @Size(max = 1000, message = "공연 시간 안내는 1000자 이하로 입력해 주세요.")
        String timeGuidance,     // 예: 화~금 19:30, 토·일 14:00

        // 포스터 이미지 주소 (선택). 파일 업로드는 아직 없어서 URL로 받는다
        @Size(max = 1000, message = "포스터 주소는 1000자 이하로 입력해 주세요.")
        @Pattern(regexp = "^$|^https?://.+", message = "포스터 주소는 http:// 또는 https:// 로 시작해야 합니다.")
        String posterUrl
) {
    public AdminPerformanceCreateRequest {
        title = trim(title);
        genre = trim(genre);
        venueId = trim(venueId);
        placeId = blankToNull(placeId);
        runtime = blankToNull(runtime);
        age = blankToNull(age);
        cast = blankToNull(cast);
        producer = blankToNull(producer);
        priceGuidance = blankToNull(priceGuidance);
        timeGuidance = blankToNull(timeGuidance);
        posterUrl = trim(posterUrl) == null ? "" : trim(posterUrl);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    // 선택 항목은 빈 칸이면 DB에 '' 대신 NULL로 저장
    private static String blankToNull(String value) {
        String trimmed = trim(value);
        return trimmed == null || trimmed.isEmpty() ? null : trimmed;
    }
}