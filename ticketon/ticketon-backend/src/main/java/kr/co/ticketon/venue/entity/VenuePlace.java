
package kr.co.ticketon.venue.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "venue_place")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VenuePlace {

    @Id
    @Column(name = "mt13id", length = 30, nullable = false)
    private String mt13id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mt10id", nullable = false)
    private Venue venue;

    @Column(name = "prfplcnm", length = 100, nullable = false)
    private String prfplcnm;

    @Builder
    public VenuePlace(String mt13id, Venue venue, String prfplcnm) {
        this.mt13id = mt13id;
        this.venue = venue;
        this.prfplcnm = prfplcnm;
    }

    public void updateVenuePlace(Venue venue, String prfplcnm) {
        this.venue = venue;
        this.prfplcnm = prfplcnm;
    }
}
