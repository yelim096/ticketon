
package kr.co.ticketon.coupon.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import kr.co.ticketon.coupon.dto.response.MemberCouponResponse;
import kr.co.ticketon.coupon.entity.Coupon;
import kr.co.ticketon.coupon.entity.MemberCoupon;
import kr.co.ticketon.coupon.repository.CouponRepository;
import kr.co.ticketon.coupon.repository.MemberCouponRepository;
import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CouponService {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final MemberRepository memberRepository;

    /**
     * 일반 쿠폰 발급
     * 이벤트에 연결된 쿠폰은 이벤트 기간도 확인한다.
     */
    @Transactional
    public MemberCouponResponse issueCoupon(Long couponId, Long memberId) {
        return issueCouponInternal(couponId, memberId, true);
    }

    /**
     * 회원가입 쿠폰 발급
     * 이벤트 기간 검증은 제외하고 쿠폰 자체의 유효기간과 상태를 확인한다.
     */
    @Transactional
    public MemberCouponResponse issueSignupCoupon(Long couponId, Long memberId) {
        return issueCouponInternal(couponId, memberId, false);
    }

    /**
     * 공통 쿠폰 발급 처리
     *
     * @param validateEventPeriod 이벤트 기간 검증 여부
     */
    private MemberCouponResponse issueCouponInternal(
            Long couponId,
            Long memberId,
            boolean validateEventPeriod
    ) {

        if (couponId == null || memberId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 회원 확인
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        // 쿠폰 행 잠금
        Coupon coupon = couponRepository.findByCouponIdForUpdate(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.INVALID_INPUT));

        LocalDateTime now = LocalDateTime.now(SEOUL_ZONE);

        // 쿠폰 상태 및 자체 유효기간 확인
        validateCoupon(coupon, now);

        // 일반 발급일 때만 이벤트 기간 확인
        if (validateEventPeriod) {
            validateEvent(coupon.getEvent(), now);
        }

        // 중복 발급 확인
        if (memberCouponRepository.existsByMember_IdAndCoupon_CouponId(
                memberId, couponId)) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }

        // 발급 수량 확인
        validateQuantity(coupon);

        // 회원 쿠폰 저장
        MemberCoupon memberCoupon =
                memberCouponRepository.save(new MemberCoupon(member, coupon));

        return MemberCouponResponse.from(memberCoupon);
    }

    /**
     * 로그인 회원의 쿠폰 목록 조회
     */
    public List<MemberCouponResponse> getMyCoupons(Long memberId) {

        if (memberId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return memberCouponRepository
                .findAllByMember_IdOrderByIssuedAtDesc(memberId)
                .stream()
                .map(MemberCouponResponse::from)
                .toList();
    }

    /**
     * 쿠폰 상태 및 자체 유효기간 확인
     */
    private void validateCoupon(Coupon coupon, LocalDateTime now) {

        if (!"ACTIVE".equals(coupon.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (now.isBefore(coupon.getValidFrom())
                || now.isAfter(coupon.getValidUntil())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    /**
     * 이벤트 기간 확인
     */
    private void validateEvent(Event event, LocalDateTime now) {

        // 독립 쿠폰은 이벤트 기간 검증 제외
        if (event == null) {
            return;
        }

        if (now.isBefore(event.getStartAt())
                || now.isAfter(event.getEndAt())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    /**
     * 선착순 발급 수량 확인
     * totalQuantity가 NULL이면 무제한 발급
     */
    private void validateQuantity(Coupon coupon) {

        if (coupon.getTotalQuantity() == null) {
            return;
        }

        long issuedCount =
                memberCouponRepository.countByCoupon_CouponId(
                        coupon.getCouponId());

        if (issuedCount >= coupon.getTotalQuantity()) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }
}
