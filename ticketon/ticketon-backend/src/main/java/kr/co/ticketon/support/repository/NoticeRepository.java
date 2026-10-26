package kr.co.ticketon.support.repository;

import kr.co.ticketon.support.entity.Notice;
import kr.co.ticketon.support.entity.NoticeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

    // 사용자 : 노출(ACTIVE) 공지만, 상단 고정 먼저 → 최신순 (작성자 함께 조회)
    @EntityGraph(attributePaths = "member")
    Page<Notice> findByStatusOrderByPinnedDescCreatedAtDescIdDesc(NoticeStatus status, Pageable pageable);

    // 공지 하나 + 작성자
    @Query("""
            select n
            from Notice n
            join fetch n.member
            where n.id = :id
            """)
    Optional<Notice> findWithMemberById(@Param("id") Long id);

    /*
     * 관리자 : 상태 + 검색어 목록 (상단 고정 먼저 → 최신순, 작성자 함께 조회)
     * - status 가 null 이면 전체 상태
     * - keyword 가 빈 문자열("")이면 검색 안 함. 검색 대상: 제목·내용
     */
    @Query(
            value = """
                    select n
                    from Notice n
                    join fetch n.member m
                    where (:status is null or n.status = :status)
                      and (:keyword = ''
                           or n.title like concat('%', :keyword, '%')
                           or n.content like concat('%', :keyword, '%'))
                    order by n.pinned desc, n.createdAt desc, n.id desc
                    """,
            countQuery = """
                    select count(n)
                    from Notice n
                    where (:status is null or n.status = :status)
                      and (:keyword = ''
                           or n.title like concat('%', :keyword, '%')
                           or n.content like concat('%', :keyword, '%'))
                    """
    )
    Page<Notice> search(
            @Param("status") NoticeStatus status,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    /*
     * 조회수 +1 (노출 중인 공지만). 바뀐 행 수 0 → 없는 공지이거나 숨김
     * - DB 에서 바로 +1 → 여러 사람이 동시에 봐도 숫자가 빠지지 않음
     * - updated_at = updated_at : ON UPDATE 로 "수정 일시"가 조회할 때마다 바뀌는 것을 막음
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE notice
               SET view_count = view_count + 1,
                   updated_at = updated_at
             WHERE notice_id = :id
               AND status = 'ACTIVE'
            """, nativeQuery = true)
    int increaseViewCount(@Param("id") Long id);
}