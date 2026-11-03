package kr.co.ticketon.admin.repository;

import kr.co.ticketon.admin.dto.AdminVenuePlaceResponse;
import kr.co.ticketon.venue.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/*
 * 관리자 전용 공연장 조회 Repository.
 */
public interface AdminVenueRepository extends JpaRepository<Venue, String> {

    // 공연 등록 화면의 공연장 select (이름순)
    List<Venue> findAllByOrderByFcltynmAsc();

}