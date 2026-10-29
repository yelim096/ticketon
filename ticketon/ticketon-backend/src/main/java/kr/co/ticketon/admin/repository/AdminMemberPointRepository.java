package kr.co.ticketon.admin.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import kr.co.ticketon.member.entity.Member;

/*
 * 관리자 포인트 지급·회수용 회원 Repository.
 *
 * Member 엔티티(곽예림 님)에는 포인트를 "빼는" 메서드가 없어서,
 * 엔티티를 고치지 않고 UPDATE 쿼리로 잔액만 바꾼다. (결제 쪽 포인트 사용도 UPDATE 쿼리 방식)
 */
public interface AdminMemberPointRepository extends JpaRepository<Member, Long> {

    /*
     * 회원 한 명을 쓰기 잠금으로 조회.
     * 관리자 지급·회수와 결제의 포인트 사용이 동시에 일어나도 잔액이 꼬이지 않게 한 줄씩 처리한다
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select m
            from Member m
            where m.id = :memberId
            """)
    Optional<Member> findByIdForUpdate(@Param("memberId") Long memberId);

    /*
     * 잔액 더하기 (지급은 +, 회수는 - 값).
     * clearAutomatically: 쿼리 후 영속성 컨텍스트를 비워서, 이후 조회 때 바뀐 잔액을 DB에서 다시 읽게 한다
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Member m
            set m.pointBalance = m.pointBalance + :delta,
                m.updatedAt = :now
            where m.id = :memberId
            """)
    int addPointBalance(@Param("memberId") Long memberId,
                        @Param("delta") long delta,
                        @Param("now") LocalDateTime now);
}