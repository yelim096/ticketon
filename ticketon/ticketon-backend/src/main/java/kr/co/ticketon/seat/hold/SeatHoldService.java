package kr.co.ticketon.seat.hold;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;

import kr.co.ticketon.seat.dto.MySeatHoldResponseDto;
import kr.co.ticketon.seat.port.PendingBookingChecker;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;
import kr.co.ticketon.seat.port.PendingBookingChecker;
import kr.co.ticketon.seat.pricing.SeatPricing;
import kr.co.ticketon.seat.pricing.TicketType;

@Service
public class SeatHoldService {

    private static final int MAX_HOLD_SEATS = 4;
    private static final long HOLD_MINUTES = 30;

    private final ScheduleSeatRepository scheduleSeatRepository;
    private final PendingBookingChecker pendingBookingChecker;

    public SeatHoldService(
            ScheduleSeatRepository scheduleSeatRepository,
            PendingBookingChecker pendingBookingChecker
    ) {
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.pendingBookingChecker = pendingBookingChecker;
    }

    /**
     * 선택한 좌석을 한 번에 임시 선점한다.
     *
     * 하나라도 선점할 수 없는 좌석이 있으면 전체 작업을 롤백한다.
     *
     * @return 선점 만료 시각
     */
    @Transactional
    public LocalDateTime holdSeats(
            List<Long> scheduleSeatIds,
            Long memberId
    ) {
        validateRequest(scheduleSeatIds, memberId);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusMinutes(HOLD_MINUTES);

        // 중복 ID를 먼저 차단한다.
        Set<Long> uniqueIds = new HashSet<>(scheduleSeatIds);

        if (uniqueIds.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "중복된 좌석 ID가 포함되어 있습니다."
            );
        }

        // 모든 좌석을 잠금 조회한다.
        List<ScheduleSeat> seats =
                scheduleSeatRepository.findAllByIdsWithLock(
                        scheduleSeatIds
                );

        // 요청한 좌석 중 존재하지 않는 좌석이 있는지 확인한다.
        if (seats.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "존재하지 않는 좌석이 포함되어 있습니다."
            );
        }

        // 모든 좌석의 선점 가능 여부를 먼저 검증한다.
        for (ScheduleSeat seat : seats) {
            validateHoldable(seat, memberId, now);
        }

//        // 전부 선점 가능할 때만 상태를 변경한다.
//        for (ScheduleSeat seat : seats) {
//            seat.hold(memberId, expiresAt);
//        }

        // 전부 선점 가능 여부를 검증한 뒤,
        // 새로운 좌석만 선점하고 기존 본인 선점은 유지한다.
        for (ScheduleSeat seat : seats) {
            boolean alreadyHeldByMe =
                    seat.getStatus() == ScheduleSeatStatus.HELD
                            && seat.getHeldMemberId() != null
                            && seat.getHeldMemberId().equals(memberId)
                            && seat.getHoldExpiresAt() != null
                            && seat.getHoldExpiresAt().isAfter(now);

            if (!alreadyHeldByMe) {
                seat.hold(memberId, expiresAt);
            }
        }

        return expiresAt;
    }

    /**
     * 본인이 선점한 좌석들을 한 번에 해제한다.
     *
     * 하나라도 해제할 수 없는 좌석이 있으면 전체 작업을 롤백한다.
     */
    @Transactional
    public void releaseHolds(
            List<Long> scheduleSeatIds,
            Long memberId
    ) {
        validateRequest(scheduleSeatIds, memberId);

        Set<Long> uniqueIds = new HashSet<>(scheduleSeatIds);

        if (uniqueIds.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "중복된 좌석 ID가 포함되어 있습니다."
            );
        }

        List<ScheduleSeat> seats =
                scheduleSeatRepository.findAllByIdsWithLock(
                        scheduleSeatIds
                );

        if (seats.size() != scheduleSeatIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "존재하지 않는 좌석이 포함되어 있습니다."
            );
        }

        // 하나라도 본인의 선점 좌석이 아니면 아무것도 해제하지 않는다.
        for (ScheduleSeat seat : seats) {
            if (seat.getStatus() != ScheduleSeatStatus.HELD
                    || seat.getHeldMemberId() == null
                    || !seat.getHeldMemberId().equals(memberId)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "본인이 선점한 좌석만 해제할 수 있습니다."
                );
            }
        }

        if (pendingBookingChecker.hasPendingBooking(scheduleSeatIds)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "결제 대기 중인 예매의 좌석은 해제할 수 없습니다. 마이페이지에서 예매를 취소하거나 결제 시간 만료까지 기다려주세요."
            );
        }

        for (ScheduleSeat seat : seats) {
            seat.releaseHold();
        }
    }

    private void validateHoldable(
            ScheduleSeat seat,
            Long memberId,
            LocalDateTime now
    ) {
        ScheduleSeatStatus status = seat.getStatus();

        if (status == ScheduleSeatStatus.AVAILABLE) {
            return;
        }

        // 이미 선점된 좌석이라도 만료 시간이 지났다면 재선점 가능
        if (status == ScheduleSeatStatus.HELD) {
            LocalDateTime holdExpiresAt = seat.getHoldExpiresAt();

            if (holdExpiresAt != null
                    && !holdExpiresAt.isAfter(now)) {
                return;
            }

            // 같은 회원이 선점 중인 좌석은 허용
            // 단, 기존 만료 시각은 holdSeats()에서 별도로 유지해야 함
            if (seat.getHeldMemberId() != null
                    && seat.getHeldMemberId().equals(memberId)) {
                return;
            }
        }

        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "선점할 수 없는 좌석이 포함되어 있습니다. 좌석 상태를 다시 확인해 주세요."
        );
    }

    private void validateRequest(
            List<Long> scheduleSeatIds,
            Long memberId
    ) {
        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        if (scheduleSeatIds == null
                || scheduleSeatIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "선점할 좌석을 선택해 주세요."
            );
        }

        if (scheduleSeatIds.size() > MAX_HOLD_SEATS) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "한 번에 최대 4개 좌석까지만 처리할 수 있습니다."
            );
        }

        if (scheduleSeatIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바르지 않은 좌석 ID가 포함되어 있습니다."
            );
        }
    }

    // 선점 조회
    @Transactional(readOnly = true)
    public List<MySeatHoldResponseDto> getMyActiveHolds(Long memberId) {
        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        LocalDateTime now = LocalDateTime.now();

        List<ScheduleSeat> seats =
                scheduleSeatRepository
                        .findAllByHeldMemberIdAndStatusAndHoldExpiresAtAfter(
                                memberId,
                                ScheduleSeatStatus.HELD,
                                now
                        );

        return seats.stream()
                .map(seat -> {
                    List<MySeatHoldResponseDto.TicketOption> options = SeatPricing.allowedTypes(seat).stream()
                            .map(t -> new MySeatHoldResponseDto.TicketOption(
                                    t, t.getLabel(), SeatPricing.price(seat, t)))
                            .toList();
                    return new MySeatHoldResponseDto(
                            seat.getScheduleSeatId(),
                            seat.getSchedule().getScheduleId(),
                            seat.getVenueSeat().getVenueSeatId(),
                            seat.getVenueSeat().getFloor(),
                            seat.getVenueSeat().getSection(),
                            seat.getVenueSeat().getRowLabel(),
                            seat.getVenueSeat().getSeatNumber(),
                            seat.getSeatGrade(),
                            seat.getVenueSeat().isWheelchair(),
                            SeatPricing.displayPrice(seat),
                            options,
                            seat.getHoldExpiresAt(),
                            java.time.Duration.between(now, seat.getHoldExpiresAt()).toSeconds());
                })
                .toList();
    }
}
