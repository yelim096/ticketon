package kr.co.ticketon.booking.cancel;

import kr.co.ticketon.booking.dto.BookingResponse;
import kr.co.ticketon.booking.dto.CancelBookingRequest;
import kr.co.ticketon.global.security.MemberPrincipal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingCancelController {

    private final BookingCancelService bookingCancelService;

    public BookingCancelController(
            BookingCancelService bookingCancelService
    ) {
        this.bookingCancelService = bookingCancelService;
    }

    /**
     * 본인의 결제 대기 예매 취소
     */
    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<BookingResponse> cancelBooking(
            @PathVariable Long bookingId,
            @RequestBody(required = false) CancelBookingRequest request,
            @AuthenticationPrincipal MemberPrincipal principal
    ) {
        if (principal == null || principal.getMemberId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        String reason = request == null ? null : request.reason();

        BookingResponse response =
                bookingCancelService.cancelMyBooking(
                        bookingId,
                        principal.getMemberId(),
                        reason
                );

        return ResponseEntity.ok(response);
    }
}