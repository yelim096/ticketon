
package kr.co.ticketon.wishlist.dto;

import kr.co.ticketon.wishlist.entity.Wishlist;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WishlistDto {

    private Long wishlistId;

    private String performanceId;

    private String title;

    private String genreName;

    private String prfState;

    private LocalDate startDate;

    private LocalDate endDate;

    private String posterUrl;

    private LocalDateTime createdAt;

    public static WishlistDto from(Wishlist wishlist, String posterUrl) {

        var performance = wishlist.getPerformance();

        return WishlistDto.builder()
                .wishlistId(wishlist.getWishlistId())
                .performanceId(performance.getPerformanceId())
                .title(performance.getPrfnm())
                .genreName(performance.getGenrenm())
                .prfState(performance.getPrfState())
                .startDate(performance.getPrfpdfrom())
                .endDate(performance.getPrfpdto())
                .posterUrl(posterUrl)
                .createdAt(wishlist.getCreatedAt())
                .build();
    }
}
