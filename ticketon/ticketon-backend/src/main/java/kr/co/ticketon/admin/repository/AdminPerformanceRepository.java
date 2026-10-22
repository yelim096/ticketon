package kr.co.ticketon.admin.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminPerformanceListResponse;
import kr.co.ticketon.performance.entity.Performance;

/*
 * 관리자 전용 공연 조회 Repository.
 * 최현이 님의 PerformanceRepository와 별개로, 관리자 화면에 필요한 쿼리만 둔다.
 */
public interface AdminPerformanceRepository extends JpaRepository<Performance, String> {

    /*
     * 공연 목록 + 공연장명 + 회차 수를 한 번의 쿼리로 가져온다.
     * DTO로 바로 받기 때문에 venue, images LAZY 로딩으로 인한 N+1이 생기지 않는다.
     */
    @Query(value = """
            select new kr.co.ticketon.admin.dto.AdminPerformanceListResponse(
                p.performanceId,
                p.prfnm,
                v.fcltynm,
                p.prfpdfrom,
                p.prfpdto,
                p.prfState,
                p.genrenm,
                (select count(s) from PerformanceSchedule s where s.performance = p)
            )
            from Performance p
            left join p.venue v
            where (:keyword is null or p.prfnm like concat('%', :keyword, '%'))
              and (:state is null or p.prfState = :state)
            order by p.prfpdfrom desc, p.performanceId
            """,
            countQuery = """
            select count(p)
            from Performance p
            where (:keyword is null or p.prfnm like concat('%', :keyword, '%'))
              and (:state is null or p.prfState = :state)
            """)
    Page<AdminPerformanceListResponse> search(
            @Param("keyword") String keyword,
            @Param("state") String state,
            Pageable pageable
    );
}