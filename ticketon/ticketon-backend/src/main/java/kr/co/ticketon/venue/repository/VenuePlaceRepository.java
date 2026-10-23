
package kr.co.ticketon.venue.repository;

import kr.co.ticketon.venue.entity.VenuePlace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VenuePlaceRepository
        extends JpaRepository<VenuePlace, String> {

    List<VenuePlace> findByVenue_VenueId(String venueId);
}
