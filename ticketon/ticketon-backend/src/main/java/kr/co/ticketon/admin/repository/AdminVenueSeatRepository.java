package kr.co.ticketon.admin.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import kr.co.ticketon.admin.dto.AdminSeatGradeCount;
import kr.co.ticketon.admin.dto.AdminVenuePlaceResponse;
import kr.co.ticketon.seat.entity.VenueSeat;

/*
 * 관리자 회차 좌석 생성용 공연장 좌석 조회 (읽기만).
 * VenueSeat·VenuePlace 엔티티는 박지민 님·최현이 님 것 → 수정하지 않는다.
 *
 * venue_seat.venue_id 는 공연시설(mt10id)이 아니라 세부 공연장(venue_place.mt13id) ID 다.
 *   회차(performance_schedule.venue_id) = 공연시설 FC000001 (예술의전당)
 *   좌석(venue_seat.venue_id)           = 세부 공연장 FC000001-01 (오페라극장)
 */
public interface AdminVenueSeatRepository extends JpaRepository<VenueSeat, Long> {

    /* 공연시설 안의 세부 공연장 ID 전부 */
    @Query("""
            select p.mt13id
            from VenuePlace p
            where p.venue.venueId = :venueId
            """)
    List<String> findPlaceIds(@Param("venueId") String venueId);

    /* 공연시설 안에서 "사용 중인 좌석이 있는" 세부 공연장 ID */
    @Query("""
            select distinct vs.venueId
            from VenueSeat vs
            where vs.active = true
              and vs.venueId in (select p.mt13id from VenuePlace p where p.venue.venueId = :venueId)
            """)
    List<String> findSeatedPlaceIds(@Param("venueId") String venueId);

    /*
     * 공연시설 안의 세부 공연장 목록 + 홀마다 사용 중 좌석 수 (공연 등록 화면 select 용, 이름순).
     * 좌석 수는 상관 서브쿼리 → 홀이 몇 개 안 돼서 부담 없음
     */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminVenuePlaceResponse(
                p.mt13id,
                p.prfplcnm,
                (select count(vs) from VenueSeat vs where vs.venueId = p.mt13id and vs.active = true)
            )
            from VenuePlace p
            where p.venue.venueId = :venueId
            order by p.prfplcnm asc
            """)
    List<AdminVenuePlaceResponse> findPlacesWithSeatCount(@Param("venueId") String venueId);

    /* 세부 공연장 이름 (예: 오페라극장) */
    @Query("""
            select p.prfplcnm
            from VenuePlace p
            where p.mt13id = :placeId
            """)
    Optional<String> findPlaceName(@Param("placeId") String placeId);

    /* 세부 공연장의 등급별 사용 중 좌석 수 (좌석 번호가 앞선 등급부터 → 보통 VIP, R, S, A 순) */
    @Query("""
            select new kr.co.ticketon.admin.dto.AdminSeatGradeCount(vs.seatGrade, count(vs))
            from VenueSeat vs
            where vs.venueId = :placeId
              and vs.active = true
            group by vs.seatGrade
            order by min(vs.venueSeatId)
            """)
    List<AdminSeatGradeCount> countActiveByGrade(@Param("placeId") String placeId);
}