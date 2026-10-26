package kr.co.ticketon.support.repository;

import kr.co.ticketon.support.entity.Inquiry;
import kr.co.ticketon.support.entity.InquiryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    //사용자 : 내 목의 목록
    List<Inquiry> findByMember_IdOrderByIdDesc(Long memberId);

    //관리자 : 전체 목록(페이징, 작성자 정보 함께 조회)
    @EntityGraph(attributePaths = "member")
    Page<Inquiry> findAllByOrderByIdDesc(Pageable pageable);

    /*
     * 관리자 : 상태 + 검색어 목록 (최신순, 작성자 정보 함께 조회)
     * - status 가 null 이면 전체 상태
     * - keyword 가 빈 문자열("")이면 검색 안 함
     *   검색 대상: 제목·내용·아이디·닉네임·이메일 중 하나라도 포함
     */
    @Query(
            value = """
                    select i
                    from Inquiry i
                    join fetch i.member m
                    where (:status is null or i.status = :status)
                      and (:keyword = ''
                           or i.title like concat('%', :keyword, '%')
                           or i.content like concat('%', :keyword, '%')
                           or m.loginId like concat('%', :keyword, '%')
                           or m.nickname like concat('%', :keyword, '%')
                           or m.email like concat('%', :keyword, '%'))
                    order by i.id desc
                    """,
            countQuery = """
                    select count(i)
                    from Inquiry i
                    join i.member m
                    where (:status is null or i.status = :status)
                      and (:keyword = ''
                           or i.title like concat('%', :keyword, '%')
                           or i.content like concat('%', :keyword, '%')
                           or m.loginId like concat('%', :keyword, '%')
                           or m.nickname like concat('%', :keyword, '%')
                           or m.email like concat('%', :keyword, '%'))
                    """
    )
    Page<Inquiry> search(
            @Param("status") InquiryStatus status,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    // 상태별 문의 수 (답변 대기 개수)
    long countByStatus(InquiryStatus status);
}