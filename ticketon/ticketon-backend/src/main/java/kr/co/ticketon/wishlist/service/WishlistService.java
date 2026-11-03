package kr.co.ticketon.wishlist.service;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.wishlist.dto.WishlistDto;
import kr.co.ticketon.wishlist.entity.Wishlist;
import kr.co.ticketon.wishlist.repository.WishlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final MemberRepository memberRepository;
    private final PerformanceRepository performanceRepository;
    private final PerformanceImageRepository performanceImageRepository;

    /**
     * 찜 등록.
     * - 이미 찜한 공연이면 아무것도 하지 않고 성공 처리한다.
     * - 회원 상태(정지·탈퇴 등)는 TokenService.authenticate 가 요청마다 확인해
     *   ACTIVE 회원만 이 메서드까지 도달하므로 여기서 다시 검사하지 않는다.
     * - 동시에 같은 요청이 들어와 UNIQUE 제약에 걸리면
     *   GlobalExceptionHandler 가 409 DATA_CONFLICT 로 응답한다.
     */
    @Transactional
    public void addWishlist(Long memberId, String performanceId) {

        if (wishlistRepository.existsByMember_IdAndPerformance_PerformanceId(
                memberId, performanceId)) {
            return;
        }

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        Performance performance = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));

        wishlistRepository.save(new Wishlist(member, performance));
    }

    // 찜 해제 (찜하지 않은 공연이어도 성공 처리)
    @Transactional
    public void removeWishlist(Long memberId, String performanceId) {

        wishlistRepository.deleteByMemberIdAndPerformanceId(
                memberId, performanceId
        );
    }

    // 찜 목록 조회 (최근 등록순)
    public List<WishlistDto> getWishlist(Long memberId) {

        List<Wishlist> wishlists =
                wishlistRepository.findAllByMemberIdOrderByCreatedAtDesc(memberId);

        if (wishlists.isEmpty()) {
            return List.of();
        }

        List<String> performanceIds = wishlists.stream()
                .map(w -> w.getPerformance().getPerformanceId())
                .distinct()
                .toList();

        // 포스터는 공연별 첫 번째(표시 순서가 가장 앞선) 이미지를 사용한다.
        // 쿼리가 performanceId, displayOrder, imageId 순으로 정렬해 주므로 putIfAbsent 로 첫 값만 담는다.
        List<PerformanceImage> posterImages =
                performanceImageRepository.findPosterImagesByPerformanceIds(performanceIds);

        Map<String, String> posterMap = new HashMap<>();

        for (PerformanceImage image : posterImages) {
            posterMap.putIfAbsent(
                    image.getPerformanceId(),
                    image.getImageUrl()
            );
        }

        return wishlists.stream()
                .map(w -> WishlistDto.from(
                        w,
                        posterMap.get(w.getPerformance().getPerformanceId())
                ))
                .toList();
    }

    // 특정 공연 찜 여부 확인
    public boolean isWished(Long memberId, String performanceId) {

        return wishlistRepository.existsByMember_IdAndPerformance_PerformanceId(
                memberId, performanceId
        );
    }

    /**
     * 회원 탈퇴 시 해당 회원의 모든 찜 삭제.
     * MemberService.withdraw / withdrawByAdmin 의 트랜잭션에 함께 참여한다.
     */
    @Transactional
    public void deleteAll(Long memberId) {
        wishlistRepository.deleteAllByMemberId(memberId);
    }
}
