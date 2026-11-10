package kr.co.ticketon.admin.controller;

import kr.co.ticketon.admin.dto.AdminSeatGradeCount;
import kr.co.ticketon.admin.dto.AdminVenuePlaceResponse;
import kr.co.ticketon.admin.dto.AdminVenueResponse;
import kr.co.ticketon.admin.service.AdminPerformanceService;
import kr.co.ticketon.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/venues")
@RequiredArgsConstructor
public class AdminVenueController {

    private final AdminPerformanceService adminPerformanceService;

    // 공연장 목록 (공연 등록 화면의 select용)
    @GetMapping
    public ApiResponse<List<AdminVenueResponse>> getVenues() {
        return ApiResponse.ok(adminPerformanceService.getVenues());
    }

    // 공연시설 안의 세부 공연장(홀) 목록 + 홀별 좌석 수 (공연 등록 화면의 두 번째 select)
    @GetMapping("/{venueId}/places")
    public ApiResponse<List<AdminVenuePlaceResponse>> getPlaces(@PathVariable String venueId) {
        return ApiResponse.ok(adminPerformanceService.getPlaces(venueId));
    }

    // 세부 공연장(홀)의 좌석 등급 + 등급별 좌석 수 (공연 등록 화면의 가격 안내 등급 select)
    // 예) GET /api/admin/venues/places/FC000001-01/grades → [{ grade: "VIP", seatCount: 120 }, ...]
    @GetMapping("/places/{placeId}/grades")
    public ApiResponse<List<AdminSeatGradeCount>> getPlaceGrades(@PathVariable String placeId) {
        return ApiResponse.ok(adminPerformanceService.getPlaceGrades(placeId));
    }
}