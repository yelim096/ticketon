package kr.co.ticketon.member.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /** email 은 NormalizeUtil.email() 로 정규화한 값을 넘긴다 */
    Optional<Member> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * 관리자 회원 목록: 이메일·닉네임 부분 검색 + 상태 필터 + 페이징.
     *
     * @param q      검색어 (빈 문자열이면 전체)
     * @param status 상태 필터 (null 이면 전체)
     */
    @Query("select m from Member m "
            + "where (:status is null or m.status = :status) "
            + "and (lower(m.email) like lower(concat('%', :q, '%')) "
            + "or lower(m.nickname) like lower(concat('%', :q, '%')))")
    Page<Member> search(@Param("q") String q, @Param("status") MemberStatus status, Pageable pageable);
}
