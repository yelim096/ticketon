
package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import kr.co.ticketon.admin.dto.request.CouponRequest;
import kr.co.ticketon.admin.dto.response.CouponResponse;
import kr.co.ticketon.coupon.dto.response.MemberCouponResponse;
import kr.co.ticketon.coupon.entity.Coupon;
import kr.co.ticketon.coupon.repository.CouponRepository;
import kr.co.ticketon.coupon.repository.MemberCouponRepository;
import kr.co.ticketon.coupon.service.CouponService;
import kr.co.ticketon.event.entity.Event;
import kr.co.ticketon.event.repository.EventRepository;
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
public class AdminCouponService {

    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final EventRepository eventRepository;
    private final MemberRepository memberRepository;
    private final CouponService couponService;

    /*
     * 쿠폰 등록
     */
    @Transactional
    public CouponResponse createCoupon(CouponRequest request) {

        String discountType = validateRequest(request);

        BigDecimal minOrderAmount = request.minOrderAmount() == null
                ? BigDecimal.ZERO
                : request.minOrderAmount();

        Event event = findEvent(request.eventId());

        if (event != null
                && couponRepository.findByEvent_EventId(event.getEventId())
                .isPresent()) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }

        Coupon coupon = new Coupon(
                event,
                request.name().trim(),
                request.description(),
                discountType,
                request.discountValue(),
                minOrderAmount,
                request.maxDiscountAmount(),
                request.validFrom(),
                request.validUntil(),
                request.totalQuantity()
        );

        return toResponse(couponRepository.save(coupon));
    }

    /*
     * 쿠폰 전체 조회
     */
    public List<CouponResponse> getCoupons() {

        return couponRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /*
     * 쿠폰 상세 조회
     */
    public CouponResponse getCoupon(Long couponId) {

        return toResponse(findCoupon(couponId));
    }

    /*
     * 이벤트별 쿠폰 조회
     */
    public CouponResponse getCouponByEvent(Long eventId) {

        Coupon coupon = couponRepository.findByEvent_EventId(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        return toResponse(coupon);
    }

    /*
     * 쿠폰 수정
     */
    @Transactional
    public CouponResponse updateCoupon(
            Long couponId,
            CouponRequest request
    ) {

        if (couponId == null || couponId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        String discountType = validateRequest(request);

        BigDecimal minOrderAmount = request.minOrderAmount() == null
                ? BigDecimal.ZERO
                : request.minOrderAmount();

        Coupon coupon = couponRepository.findByCouponIdForUpdate(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        Long issuedCount =
                memberCouponRepository.countByCoupon_CouponId(couponId);

        validateIssuedCouponChanges(
                coupon,
                request,
                discountType,
                minOrderAmount,
                issuedCount
        );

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
                request.name().trim(),
                request.description(),
                discountType,
                request.discountValue(),
                minOrderAmount,
                request.maxDiscountAmount(),
                request.validFrom(),
                request.validUntil(),
                request.totalQuantity()
        );

        return toResponse(coupon);
    }

    /*
     * 쿠폰 비활성화
     */
    @Transactional
    public CouponResponse deactivateCoupon(Long couponId) {

        if (couponId == null || couponId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        Coupon coupon = couponRepository.findByCouponIdForUpdate(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));

        coupon.deactivate();

        return toResponse(coupon);
    }

    /*
     * 관리자 회원 직접 쿠폰 발급
     *
     * 로그인 ID와 닉네임이 동일 회원의 정보인지 확인한 후 발급한다.
     */
    @Transactional
    public MemberCouponResponse issueCouponToMember(
            Long couponId,
            String loginId,
            String nickname
    ) {

        if (couponId == null || couponId <= 0
                || loginId == null || loginId.isBlank()
                || nickname == null || nickname.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 로그인 ID로 회원 조회
        Member member = memberRepository.findByLoginId(loginId.trim())
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        // 로그인 ID와 닉네임이 동일 회원의 정보인지 확인
        if (!nickname.trim().equals(member.getName())) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }

        // 탈퇴 또는 정지 회원은 발급 대상에서 제외
        if (!member.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 기존 쿠폰 발급 로직을 재사용
        return couponService.issueCoupon(
                couponId,
                member.getId()
        );
    }

    /*
     * 쿠폰 조회
     */
    private Coupon findCoupon(Long couponId) {

        if (couponId == null || couponId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return couponRepository.findById(couponId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));
    }

    /*
     * 이벤트 조회
     */
    private Event findEvent(Long eventId) {

        if (eventId == null) {
            return null;
        }

        if (eventId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return eventRepository.findById(eventId)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.NOT_FOUND));
    }

    /*
     * 쿠폰 요청 데이터 검증
     *
     * FIXED와 RATE의 할인 조건을 명확하게 구분한다.
     */
    private String validateRequest(CouponRequest request) {

        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 이벤트 ID 검증
        if (request.eventId() != null && request.eventId() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 쿠폰 이름 검증
        if (request.name() == null
                || request.name().isBlank()
                || request.name().length() > 100) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 쿠폰 설명 검증
        if (request.description() != null
                && request.description().length() > 500) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 할인 유형 검증
        if (request.discountType() == null
                || request.discountType().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        String discountType =
                request.discountType().trim().toUpperCase(Locale.ROOT);

        if (!discountType.equals("FIXED")
                && !discountType.equals("RATE")) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 할인 값 검증
        if (request.discountValue() == null
                || request.discountValue().compareTo(BigDecimal.ZERO) <= 0
                || request.discountValue().scale() > 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 정률 할인은 100% 초과 불가
        if (discountType.equals("RATE")
                && request.discountValue().compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 정률 할인은 최대 할인 금액이 반드시 필요하다.
        if (discountType.equals("RATE")
                && (request.maxDiscountAmount() == null
                || request.maxDiscountAmount().compareTo(BigDecimal.ZERO) <= 0
                || request.maxDiscountAmount().scale() > 0)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 정액 할인은 최대 할인 금액을 사용하지 않는다.
        if (discountType.equals("FIXED")
                && request.maxDiscountAmount() != null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 최소 주문 금액 검증
        if (request.minOrderAmount() != null
                && (request.minOrderAmount().compareTo(BigDecimal.ZERO) < 0
                || request.minOrderAmount().scale() > 0)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 쿠폰 유효기간 검증
        if (request.validFrom() == null
                || request.validUntil() == null
                || !request.validFrom().isBefore(request.validUntil())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        // 발급 수량 검증
        // NULL은 무제한, 1 이상의 정수는 제한 발급
        if (request.totalQuantity() != null
                && request.totalQuantity() < 1) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return discountType;
    }

    /*
     * 발급된 쿠폰의 핵심 조건 변경 제한
     *
     * 이름과 설명은 수정 가능하지만
     * 할인 조건, 유효기간, 연결 이벤트는 변경할 수 없다.
     */
    private void validateIssuedCouponChanges(
            Coupon coupon,
            CouponRequest request,
            String discountType,
            BigDecimal minOrderAmount,
            Long issuedCount
    ) {

        if (issuedCount == 0) {
            return;
        }

        boolean termsChanged =
                !coupon.getDiscountType().equalsIgnoreCase(discountType)
                        || coupon.getDiscountValue().compareTo(request.discountValue()) != 0
                        || coupon.getMinOrderAmount().compareTo(minOrderAmount) != 0
                        || !sameAmount(coupon.getMaxDiscountAmount(), request.maxDiscountAmount())
                        || !coupon.getValidFrom().equals(request.validFrom())
                        || !coupon.getValidUntil().equals(request.validUntil())
                        || !sameEvent(coupon.getEvent(), request.eventId());

        if (termsChanged) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }

    /*
     * 발급 수량은 기존 발급 수량보다 작게 설정할 수 없다.
     * NULL은 무제한이므로 허용한다.
     */
    private void validateQuantity(
            Integer totalQuantity,
            Long issuedCount
    ) {

        if (totalQuantity != null
                && (totalQuantity < 1 || totalQuantity < issuedCount)) {
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }

    private boolean sameAmount(
            BigDecimal first,
            BigDecimal second
    ) {

        if (first == null || second == null) {
            return first == second;
        }

        return first.compareTo(second) == 0;
    }

    private boolean sameEvent(
            Event event,
            Long eventId
    ) {

        if (event == null || eventId == null) {
            return event == null && eventId == null;
        }

        return event.getEventId().equals(eventId);
    }

    /*
     * 쿠폰 응답 변환
     *
     * 모든 관리자 쿠폰 응답에 실제 발급 수량을 포함한다.
     */
    private CouponResponse toResponse(Coupon coupon) {

        Long issuedCount = memberCouponRepository.countByCoupon_CouponId(
                coupon.getCouponId()
        );

        return CouponResponse.from(coupon, issuedCount);
    }
}
