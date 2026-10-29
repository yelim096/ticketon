package kr.co.ticketon.admin.repository;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.performance.entity.Performance;

/*
 * 관리자 전용 공연 조회 Repository.
 * 최현이 님의 PerformanceRepository는 건드리지 않고, 관리자 검색만 둔다.
 * - 장르·상태·공연명: 빈 문자열("")이면 조건 무시
 * - 상태: DB 기준은 한글 이름(공연예정/공연중/공연완료).
 *         예전에 코드(01/02/03)로 저장된 데이터도 같이 찾도록 이름·코드 둘 다 비교한다
 * - 기간(from~to): null이면 조건 무시. 공연 기간이 검색 기간과 하루라도 겹치면 포함
 *   겹침 조건: 공연 종료일 >= from  AND  공연 시작일 <= to
 */
public interface AdminPerformanceRepository extends JpaRepository<Performance, String> {

    @EntityGraph(attributePaths = "venue")   // 공연장 이름을 같이 가져와 N+1 방지
    @Query(
            value = """
                    select p
                    from Performance p
                    where (:genre = '' or p.genrenm = :genre)
                      and (:stateName = '' or p.prfState = :stateName or p.prfState = :stateCode)
                      and (:keyword = '' or p.prfnm like concat('%', :keyword, '%'))
                      and (:from is null or p.prfpdto >= :from)
                      and (:to is null or p.prfpdfrom <= :to)
                    """,
            countQuery = """
                    select count(p)
                    from Performance p
                    where (:genre = '' or p.genrenm = :genre)
                      and (:stateName = '' or p.prfState = :stateName or p.prfState = :stateCode)
                      and (:keyword = '' or p.prfnm like concat('%', :keyword, '%'))
                      and (:from is null or p.prfpdto >= :from)
                      and (:to is null or p.prfpdfrom <= :to)
                    """
    )
    Page<Performance> search(
            @Param("genre") String genre,
            @Param("stateName") String stateName,   // 공연예정 / 공연중 / 공연완료 (빈 값이면 조건 무시)
            @Param("stateCode") String stateCode,   // 01 / 02 / 03 (예전 코드로 저장된 데이터도 같이 찾기)
            @Param("keyword") String keyword,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            Pageable pageable
    );

    // 관리자가 등록한 공연 ID(TO000001 형식) 중 가장 큰 값. 없으면 null
    // 자릿수가 같아서(TO + 숫자 6자리) 문자열 max가 숫자 max와 같다
    @Query("select max(p.performanceId) from Performance p where p.performanceId like 'TO%'")
    String findMaxAdminPerformanceId();
}