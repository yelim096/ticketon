package kr.co.ticketon.venue.dto;

import kr.co.ticketon.venue.entity.Venue;
import lombok.Getter;

@Getter
public class VenueResponseDto {

    private String venueId;
    private String fcltynm;
    private String area;

    public VenueResponseDto(Venue venue) {

        if (venue == null) {
            throw new IllegalArgumentException(
                    "공연장 정보가 존재하지 않습니다."
            );
        }

        this.venueId = venue.getVenueId();
        this.fcltynm = venue.getFcltynm();
        this.area = venue.getArea();
    }

    public static VenueResponseDto from(Venue venue) {
        if (venue == null) {
            return null;
        }

        return new VenueResponseDto(venue);
    }
}