package kr.co.ticketon.venue.repository;

import kr.co.ticketon.venue.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VenueRepository extends JpaRepository<Venue, String> { // <Venue, String>으로 수정!
}