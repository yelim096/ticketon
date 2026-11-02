
package kr.co.ticketon.wishlist.repository;

import kr.co.ticketon.wishlist.entity.Wishlist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WishlistRepository extends JpaRepository<Wishlist, Long> {

    // 회원의 특정 공연 찜 여부 확인
    boolean existsByMember_IdAndPerformance_PerformanceId(
            Long memberId,
            String performanceId
    );

    // 회원의 찜 목록 조회 (최근 등록순)
    @Query("""
            SELECT w
            FROM Wishlist w
            JOIN FETCH w.performance p
            WHERE w.member.id = :memberId
            ORDER BY w.createdAt DESC, w.wishlistId DESC
            """)
    List<Wishlist> findAllByMemberIdOrderByCreatedAtDesc(
            @Param("memberId") Long memberId
    );

    // 특정 회원의 특정 공연 찜 삭제
    @Modifying(flushAutomatically = true)
    @Query("""
            DELETE FROM Wishlist w
            WHERE w.member.id = :memberId
              AND w.performance.performanceId = :performanceId
            """)
    int deleteByMemberIdAndPerformanceId(
            @Param("memberId") Long memberId,
            @Param("performanceId") String performanceId
    );

    // 회원 탈퇴 시 해당 회원의 모든 찜 삭제
    @Modifying(flushAutomatically = true)
    @Query("""
            DELETE FROM Wishlist w
            WHERE w.member.id = :memberId
            """)
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
