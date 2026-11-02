package kr.co.ticketon.booking.controller;

import kr.co.ticketon.booking.dto.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import kr.co.ticketon.global.security.MemberPrincipal;
import kr.co.ticketon.booking.entity.Booking;
import kr.co.ticketon.booking.service.BookingService;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    /**
     * 임시 선점 좌석으로 결제 대기 예매 생성
     */
    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @AuthenticationPrincipal MemberPrincipal principal,
            @Valid @RequestBody CreateBookingRequest request
    ) {
        if (principal == null || principal.getMemberId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Booking booking = bookingService.createPendingBooking(
                request.resolvedItems(),
                principal.getMemberId()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(BookingResponse.from(booking));
    }


    /**
     * 로그인 회원의 예매 목록 조회
     */
    @GetMapping
    public ResponseEntity<List<BookingResponse>> getMyBookings(
            @AuthenticationPrincipal MemberPrincipal principal
    ) {
        if (principal == null || principal.getMemberId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<BookingResponse> bookings =
                bookingService.getMyBookings(principal.getMemberId());

        return ResponseEntity.ok(bookings);
    }

    /**
     * 로그인 회원의 예매 상세 조회
     */
    @GetMapping("/{bookingId}")
    public ResponseEntity<BookingDetailResponse> getMyBookingDetail(
            @AuthenticationPrincipal MemberPrincipal principal,
            @PathVariable Long bookingId
    ) {
        if (principal == null || principal.getMemberId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        BookingDetailResponse response =
                bookingService.getMyBookingDetail(
                        bookingId,
                        principal.getMemberId()
                );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/pending/me")
    public ResponseEntity<BookingResponse> myPending(
            @RequestParam Long scheduleId,
            @AuthenticationPrincipal MemberPrincipal principal) {

        if (principal == null || principal.getMemberId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return bookingService
                .findMyActivePending(principal.getMemberId(), scheduleId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }
}