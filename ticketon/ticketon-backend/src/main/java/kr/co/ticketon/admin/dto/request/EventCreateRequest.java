
package kr.co.ticketon.admin.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record EventCreateRequest(

        @NotBlank(message = "이벤트 제목은 필수입니다.")
        @Size(max = 200, message = "이벤트 제목은 200자 이내여야 합니다.")
        String title,

        String description,

        @Size(max = 500, message = "이미지 URL은 500자 이내여야 합니다.")
        String imageUrl,

        @NotNull(message = "이벤트 시작 일시는 필수입니다.")
        LocalDateTime startAt,

        @NotNull(message = "이벤트 종료 일시는 필수입니다.")
        LocalDateTime endAt,

        @Size(max = 20, message = "이벤트 상태는 20자 이내여야 합니다.")
        String status,

        @NotNull(message = "쿠폰 정보는 필수입니다.")
        @Valid
        EventCouponRequest coupon

) {}
