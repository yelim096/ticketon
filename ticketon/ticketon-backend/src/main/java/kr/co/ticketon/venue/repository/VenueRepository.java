package kr.co.ticketon.venue.repository;

import kr.co.ticketon.venue.entity.Venue;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VenueRepository extends JpaRepository<Venue, String> {

    Optional<Venue> findByVenueId(String venueId);

    List<Venue> findAllByVenueId(String venueId);
}