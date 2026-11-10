package kr.co.ticketon.admin.controller;

import java.time.LocalDate;

import kr.co.ticketon.admin.dto.AdminRefundResolveRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import kr.co.ticketon.admin.dto.AdminBookingCancelRequest;
import kr.co.ticketon.admin.service.AdminBookingCancelService;
import kr.co.ticketon.admin.dto.AdminBookingDetailResponse;
import kr.co.ticketon.admin.dto.AdminBookingListResponse;
import kr.co.ticketon.admin.service.AdminBookingService;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.response.ApiResponse;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.admin.service.AdminExportService;
import kr.co.ticketon.admin.util.CsvResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/bookings")
@RequiredArgsConstructor
public class AdminBookingController {

    private final AdminBookingService adminBookingService;
    private final AdminBookingCancelService adminBookingCancelService;
    private final AdminExportService adminExportService;

    /*
     * 예매 목록. 예) GET /api/admin/bookings?status=CONFIRMED&paymentStatus=PAID&from=2026-10-01&to=2026-10-23&q=user01
     * 모든 조건은 선택 (없으면 전체). 회원 한 명만: ?memberId=3
     */
    @GetMapping
    public ApiResponse<PagedModel<AdminBookingListResponse>> getBookings(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long memberId,   // 회원 상세 → 예매 내역 바로가기
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(new PagedModel<>(
                adminBookingService.getBookings(status, paymentStatus, from, to, q, memberId, page, size)));
    }

    /*
     * 예매 목록 엑셀(CSV) 다운로드. 목록과 같은 검색 조건, 페이지 없이 전체 (최대 10,000건)
     * 예) GET /api/admin/bookings/export?from=2026-10-01&to=2026-10-29&status=CONFIRMED&memberId=3
     * 파일이라 ApiResponse 대신 ResponseEntity<byte[]> 로 보낸다 (팀 규칙의 예외: 파일 다운로드만)
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportBookings(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long memberId) {
        byte[] csv = adminExportService.bookingsCsv(status, paymentStatus, from, to, q, memberId);
        return CsvResponse.of(csv, "ticketon_bookings", from, to);
    }

    /* 예매 상세 */
    @GetMapping("/{bookingId}")
    public ApiResponse<AdminBookingDetailResponse> getBooking(@PathVariable Long bookingId) {
        return ApiResponse.ok(adminBookingService.getBooking(bookingId));
    }

    /*
     * 관리자 예매 취소·환불. 예) POST /api/admin/bookings/15/cancel  { "reason": "주최측 사정", "cancelFee": 0 }
     * 취소가 끝나면 바뀐 상세(예매 CANCELLED·결제 REFUNDED·티켓 CANCELLED)를 다시 돌려준다 → 화면은 응답으로 바로 갱신
     */
    @PostMapping("/{bookingId}/cancel")
    public ApiResponse<AdminBookingDetailResponse> cancelBooking(@PathVariable Long bookingId,
                                                                 @Valid @RequestBody AdminBookingCancelRequest request) {
        adminBookingCancelService.cancel(bookingId, request);
        return ApiResponse.ok(adminBookingService.getBooking(bookingId));
    }

    /*
     * 환불 대기 정리 (예매 취소 + 결제 PAID).
     * 예) POST /api/admin/bookings/15/refund-resolve  { "reason": "PG 환불 누락", "pgRefund": true }
     * pgRefund=false 는 포트원 콘솔에서 이미 환불한 경우 (PG 호출 없이 상태만 REFUNDED)
     */
    @PostMapping("/{bookingId}/refund-resolve")
    public ApiResponse<AdminBookingDetailResponse> resolveRefundPending(@PathVariable Long bookingId,
                                                                        @Valid @RequestBody AdminRefundResolveRequest request) {
        adminBookingCancelService.resolveRefundPending(bookingId, request);
        return ApiResponse.ok(adminBookingService.getBooking(bookingId));
    }
}