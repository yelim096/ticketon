package kr.co.ticketon.member.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.member.entity.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /** loginId·email 은 NormalizeUtil 로 정규화한 값을 넘긴다 */
    Optional<Member> findByLoginId(String loginId);

    boolean existsByLoginId(String loginId);

    Optional<Member> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * 가입·이메일 변경 전 이메일 사용 가능 여부 확인.
     * 탈퇴 회원 정보는 1년간 보관하므로, 그 이메일이면 "탈퇴 후 보관 중"으로 따로 안내한다 (즉시 파기 요청 시 바로 사용 가능).
     */
    default void checkEmailAvailable(String email) {
        findByEmail(email).ifPresent(found -> {
            throw new BusinessException(found.isWithdrawn()
                    ? ErrorCode.WITHDRAWN_EMAIL_RETAINED
                    : ErrorCode.DUPLICATE_EMAIL);
        });
    }

    /** 이 휴대폰 번호를 쓰는 회원 (예전 데이터에 같은 번호가 여러 명일 수 있어 목록으로 받는다) */
    List<Member> findAllByPhone(String phone);

    /**
     * 가입·휴대폰 번호 변경 전 번호 사용 가능 여부 확인 (이메일과 같은 규칙).
     * 쓰고 있는 회원이 있으면 DUPLICATE_PHONE, 탈퇴 후 1년 보관 중인 회원의 번호면 WITHDRAWN_PHONE_RETAINED.
     * (보관 기간이 지나 개인정보를 파기하면 번호가 지워지므로 다시 쓸 수 있다)
     */
    default void checkPhoneAvailable(String phone) {
        List<Member> owners = findAllByPhone(phone);
        if (owners.stream().anyMatch(found -> !found.isWithdrawn())) {
            throw new BusinessException(ErrorCode.DUPLICATE_PHONE);
        }
        if (!owners.isEmpty()) {
            throw new BusinessException(ErrorCode.WITHDRAWN_PHONE_RETAINED);
        }
    }

    /** 비밀번호 찾기 문자 인증: 이 번호를 쓰는 정상 회원이 있는지 */
    boolean existsByPhoneAndStatus(String phone, MemberStatus status);

    /**
     * 관리자 회원 목록: 아이디·이메일·닉네임 부분 검색 + 상태 필터 + 페이징.
     *
     * @param q      검색어 (빈 문자열이면 전체)
     * @param status 상태 필터 (null 이면 전체)
     */
    @Query("select m from Member m "
            + "where (:status is null or m.status = :status) "
            + "and (lower(m.loginId) like lower(concat('%', :q, '%')) "
            + "or lower(m.email) like lower(concat('%', :q, '%')) "
            + "or lower(m.nickname) like lower(concat('%', :q, '%')))")
    Page<Member> search(@Param("q") String q, @Param("status") MemberStatus status, Pageable pageable);

    // ★ 관리자 대시보드용! : 특정 시각 이후 가입한 회원 수 (오늘 가입) ★
    // 예) memberRepository.countByCreatedAtGreaterThanEqual(LocalDate.now().atStartOfDay())
    long countByCreatedAtGreaterThanEqual(LocalDateTime from);

    // ★ 관리자 대시보드용! : 누적 회원 수 (탈퇴 회원 제외) ★
    // 예) memberRepository.countByStatusNot(MemberStatus.WITHDRAWN)
    long countByStatusNot(MemberStatus status);
}
