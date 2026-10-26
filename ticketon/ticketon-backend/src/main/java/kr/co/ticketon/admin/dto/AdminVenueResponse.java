package kr.co.ticketon.admin.dto;

import kr.co.ticketon.venue.entity.Venue;

// 공연 등록 화면의 공연장 select 한 줄
public record AdminVenueResponse(
        String venueId,   // mt10id
        String name,      // fcltynm
        String area
) {
    public static AdminVenueResponse from(Venue venue) {
        return new AdminVenueResponse(venue.getVenueId(), venue.getFcltynm(), venue.getArea());
    }
}