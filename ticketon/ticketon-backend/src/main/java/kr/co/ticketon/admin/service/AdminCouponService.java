package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import kr.co.ticketon.admin.dto.request.CouponRequest;
import kr.co.ticketon.admin.dto.response.CouponResponse;
import kr.co.ticketon.coupon.entity.Coupon;
import kr.co.ticketon.coupon.repository.CouponRepository;
import kr.co.ticketon.coupon.repository.MemberCouponRepository;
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
public class AdminCouponService {

    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final EventRepository eventRepository;

    /**
     * 쿠폰 등록
     */
    @Transactional
    public CouponResponse createCoupon(CouponRequest request) {

        validateRequest(request);

        Event event = findEvent(request.eventId());

        if (event != null
                && couponRepository.findByEvent_EventId(event.getEventId())
                .isPresent()) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }

        Coupon coupon = new Coupon(
                event,
                request.name(),
                request.description(),
                request.discountType(),
                request.discountValue(),
                request.minOrderAmount(),
                request.maxDiscountAmount(),
                request.validFrom(),
                request.validUntil(),
                request.totalQuantity()
        );

        return CouponResponse.from(couponRepository.save(coupon));
    }

    /**
     * 쿠폰 전체 조회
     */
    public List<CouponResponse> getCoupons() {

        return couponRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(CouponResponse::from)
                .toList();
    }

    /**
     * 쿠폰 상세 조회
     */
    public CouponResponse getCoupon(Long couponId) {

        return CouponResponse.from(findCoupon(couponId));
    }

    /**
     * 이벤트별 쿠폰 조회
     */
    public CouponResponse getCouponByEvent(Long eventId) {

        if (eventId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        Coupon coupon = couponRepository.findByEvent_EventId(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        return CouponResponse.from(coupon);
    }

    /**
     * 쿠폰 수정
     */
    @Transactional
    public CouponResponse updateCoupon(
            Long couponId,
            CouponRequest request
    ) {

        validateRequest(request);

        Coupon coupon = couponRepository.findByCouponIdForUpdate(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        long issuedCount =
                memberCouponRepository.countByCoupon_CouponId(couponId);

        validateIssuedCouponChanges(coupon, request, issuedCount);
        validateQuantity(request.totalQuantity(), issuedCount);

        Event event = findEvent(request.eventId());

        // 다른 쿠폰이 이미 해당 이벤트에 연결되어 있는지 확인
        if (event != null) {
            Coupon existingCoupon = couponRepository
                    .findByEvent_EventId(event.getEventId())
                    .orElse(null);

            if (existingCoupon != null
                    && !existingCoupon.getCouponId().equals(couponId)) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
        }

        coupon.update(
                event,
                request.name(),
                request.description(),
                request.discountType(),
                request.discountValue(),
                request.minOrderAmount(),
                request.maxDiscountAmount(),
                request.validFrom(),
                request.validUntil(),
                request.totalQuantity()
        );

        return CouponResponse.from(coupon);
    }

    /**
     * 쿠폰 비활성화
     */
    @Transactional
    public CouponResponse deactivateCoupon(Long couponId) {

        Coupon coupon = couponRepository.findByCouponIdForUpdate(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        coupon.deactivate();

        return CouponResponse.from(coupon);
    }

    /**
     * 쿠폰 조회
     */
    private Coupon findCoupon(Long couponId) {

        if (couponId == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return couponRepository.findById(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));
    }

    /**
     * 이벤트 조회
     */
    private Event findEvent(Long eventId) {

        if (eventId == null) {
            return null;
        }

        return eventRepository.findById(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));
    }

    /**
     * 요청 데이터 검증
     */
    private void validateRequest(CouponRequest request) {

        if (request.validFrom() == null
                || request.validUntil() == null
                || !request.validFrom().isBefore(request.validUntil())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (request.discountType() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        String discountType = request.discountType().toUpperCase();

        if (!discountType.equals("FIXED")
                && !discountType.equals("RATE")) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (request.discountValue() == null
                || request.discountValue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (discountType.equals("RATE")
                && request.discountValue().compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (request.minOrderAmount() == null
                || request.minOrderAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        if (request.maxDiscountAmount() != null
                && request.maxDiscountAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    /**
     * 발급된 쿠폰의 핵심 조건 변경 제한
     */
    private void validateIssuedCouponChanges(
            Coupon coupon,
            CouponRequest request,
            long issuedCount
    ) {

        if (issuedCount == 0) {
            return;
        }

        boolean termsChanged =
                !coupon.getDiscountType().equalsIgnoreCase(request.discountType())
                        || coupon.getDiscountValue().compareTo(request.discountValue()) != 0
                        || coupon.getMinOrderAmount().compareTo(request.minOrderAmount()) != 0
                        || !sameAmount(
                        coupon.getMaxDiscountAmount(),
                        request.maxDiscountAmount())
                        || !coupon.getValidFrom().equals(request.validFrom())
                        || !coupon.getValidUntil().equals(request.validUntil())
                        || !sameEvent(coupon.getEvent(), request.eventId());

        if (termsChanged) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }

    /**
     * 발급 수량이 기존 발급 수량보다 적은지 확인
     */
    private void validateQuantity(Integer totalQuantity, long issuedCount) {

        if (totalQuantity != null && totalQuantity < issuedCount) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }

    private boolean sameAmount(BigDecimal first, BigDecimal second) {

        if (first == null || second == null) {
            return first == second;
        }

        return first.compareTo(second) == 0;
    }

    private boolean sameEvent(Event event, Long eventId) {

        if (event == null || eventId == null) {
            return event == null && eventId == null;
        }

        return event.getEventId().equals(eventId);
    }
}