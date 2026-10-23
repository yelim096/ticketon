package kr.co.ticketon.admin.controller;

import java.time.LocalDate;

import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.co.ticketon.admin.dto.AdminBookingDetailResponse;
import kr.co.ticketon.admin.dto.AdminBookingListResponse;
import kr.co.ticketon.admin.service.AdminBookingService;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.payment.entity.PaymentStatus;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/bookings")
@RequiredArgsConstructor
public class AdminBookingController {

    private final AdminBookingService adminBookingService;

    /*
     * 예매 목록. 예) GET /api/admin/bookings?status=CONFIRMED&paymentStatus=PAID&from=2026-10-01&to=2026-10-23&q=user01
     * 모든 조건은 선택 (없으면 전체)
     */
    @GetMapping
    public ApiResponse<PagedModel<AdminBookingListResponse>> getBookings(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(new PagedModel<>(
                adminBookingService.getBookings(status, paymentStatus, from, to, q, page, size)));
    }

    /* 예매 상세 */
    @GetMapping("/{bookingId}")
    public ApiResponse<AdminBookingDetailResponse> getBooking(@PathVariable Long bookingId) {
        return ApiResponse.ok(adminBookingService.getBooking(bookingId));
    }
}