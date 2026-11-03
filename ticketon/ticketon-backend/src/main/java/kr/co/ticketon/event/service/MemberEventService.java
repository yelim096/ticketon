
package kr.co.ticketon.event.service;

import java.util.List;

import kr.co.ticketon.coupon.entity.Coupon;
import kr.co.ticketon.coupon.repository.CouponRepository;
import kr.co.ticketon.coupon.repository.MemberCouponRepository;
import kr.co.ticketon.event.dto.response.EventCouponResponse;
import kr.co.ticketon.event.dto.response.MemberEventResponse;
import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.event.repository.EventRepository;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberEventService {

    private final EventRepository eventRepository;
    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;

    /**
     * 회원 이벤트 목록 조회
     */
    public List<MemberEventResponse> getEvents(Long memberId) {

        return eventRepository.findAllByOrderByStartAtAsc()
                .stream()
                .map(event -> toResponse(event, memberId))
                .toList();
    }

    /**
     * 회원 이벤트 상세 조회
     */
    public MemberEventResponse getEvent(Long eventId, Long memberId) {

        if (eventId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        return toResponse(event, memberId);
    }

    /**
     * 이벤트와 연결된 쿠폰 정보를 응답 DTO로 변환
     */
    private MemberEventResponse toResponse(Event event, Long memberId) {

        Coupon coupon = couponRepository
                .findByEvent_EventId(event.getEventId())
                .orElse(null);

        EventCouponResponse couponResponse = null;

        if (coupon != null) {

            long issuedCount = memberCouponRepository
                    .countByCoupon_CouponId(coupon.getCouponId());

            boolean alreadyIssued = memberId != null
                    && memberCouponRepository
                    .existsByMember_IdAndCoupon_CouponId(
                            memberId,
                            coupon.getCouponId()
                    );

            couponResponse = EventCouponResponse.from(
                    coupon,
                    issuedCount,
                    alreadyIssued
            );
        }

        return MemberEventResponse.from(event, couponResponse);
    }
}
