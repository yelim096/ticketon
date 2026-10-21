package kr.co.ticketon.member.preference;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberPreferenceRepository extends JpaRepository<MemberPreference, Long> {

    @Query("select p from MemberPreference p where p.member.id = :memberId order by p.id")
    List<MemberPreference> findAllByMemberId(@Param("memberId") Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("delete from MemberPreference p where p.member.id = :memberId")
    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
