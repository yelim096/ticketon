/*

package kr.co.ticketon.seat.hold;

import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class SeatHoldService {

    private static final long HOLD_MINUTES = 5;

    private final ScheduleSeatRepository scheduleSeatRepository;

    public SeatHoldService(
            ScheduleSeatRepository scheduleSeatRepository
    ) {
        this.scheduleSeatRepository = scheduleSeatRepository;
    }

    // 좌석 임시 선점 : @param scheduleSeatId 회차별 좌석 ID / @param member 선점 요청 회원
    @Transactional
    public void holdSeat(Long scheduleSeatId, Member member) {
        ScheduleSeat seat = scheduleSeatRepository
                .findByIdWithLock(scheduleSeatId)
                .orElseThrow(() ->
                        new IllegalArgumentException("존재하지 않는 좌석입니다.")
                );

        LocalDateTime now = LocalDateTime.now();

        // 이미 예매된 좌석과 판매 중지 좌석은 선점할 수 없다.
        if (seat.getStatus() == ScheduleSeatStatus.BOOKED
                || seat.getStatus() == ScheduleSeatStatus.BLOCKED) {
            throw new IllegalStateException(
                    "선점할 수 없는 좌석입니다."
            );
        }

        // 다른 회원이 선점했고 아직 만료되지 않았다면 거부한다.
        if (seat.getStatus() == ScheduleSeatStatus.HELD) {
            boolean holdExpired = seat.getHoldExpiresAt() != null
                    && !seat.getHoldExpiresAt().isAfter(now);

            if (!holdExpired) {
                boolean alreadyHeldByMember =
                        seat.getHeldMember() != null
                                && seat.getHeldMember().getMemberId()
                                .equals(member.getMemberId());

                if (!alreadyHeldByMember) {
                    throw new IllegalStateException(
                            "다른 사용자가 선점한 좌석입니다."
                    );
                }
            }
        }

        // AVAILABLE 좌석이거나 기존 선점이 만료된 경우
        seat.hold(member, now.plusMinutes(HOLD_MINUTES));
    }
}
*/


package kr.co.ticketon.seat.hold;

import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class SeatHoldService {

    private static final long HOLD_MINUTES = 5;

    private final ScheduleSeatRepository scheduleSeatRepository;

    public SeatHoldService(
            ScheduleSeatRepository scheduleSeatRepository
    ) {
        this.scheduleSeatRepository = scheduleSeatRepository;
    }

    @Transactional
    public void holdSeat(Long scheduleSeatId, Long memberId) {
        validateMemberId(memberId);

        ScheduleSeat seat = scheduleSeatRepository
                .findByIdWithLock(scheduleSeatId)
                .orElseThrow(() ->
                        new IllegalArgumentException("존재하지 않는 좌석입니다.")
                );

        LocalDateTime now = LocalDateTime.now();

        if (seat.getStatus() == ScheduleSeatStatus.BOOKED
                || seat.getStatus() == ScheduleSeatStatus.BLOCKED) {
            throw new IllegalStateException("선점할 수 없는 좌석입니다.");
        }

        if (seat.getStatus() == ScheduleSeatStatus.HELD) {
            boolean activeHold =
                    seat.getHoldExpiresAt() != null
                            && seat.getHoldExpiresAt().isAfter(now);

            boolean sameMember =
                    Objects.equals(seat.getHeldMemberId(), memberId);

            if (activeHold && !sameMember) {
                throw new IllegalStateException(
                        "다른 사용자가 선점한 좌석입니다."
                );
            }
        }

        seat.hold(memberId, now.plusMinutes(HOLD_MINUTES));
    }

    @Transactional
    public void releaseHold(Long scheduleSeatId, Long memberId) {
        validateMemberId(memberId);

        ScheduleSeat seat = scheduleSeatRepository
                .findByIdWithLock(scheduleSeatId)
                .orElseThrow(() ->
                        new IllegalArgumentException("존재하지 않는 좌석입니다.")
                );

        if (seat.getStatus() != ScheduleSeatStatus.HELD) {
            throw new IllegalStateException(
                    "현재 선점 중인 좌석이 아닙니다."
            );
        }

        if (!Objects.equals(seat.getHeldMemberId(), memberId)) {
            throw new IllegalStateException(
                    "해당 좌석을 선점한 회원만 해제할 수 있습니다."
            );
        }

        seat.releaseHold();
    }

    private void validateMemberId(Long memberId) {
        if (memberId == null || memberId <= 0) {
            throw new IllegalArgumentException(
                    "유효한 테스트용 회원 ID를 입력해 주세요."
            );
        }
    }
}

