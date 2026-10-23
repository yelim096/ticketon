
package kr.co.ticketon.venue.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "venue")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Venue {

    @Id
    @Column(name = "mt10id", length = 20, nullable = false)
    private String venueId;

    @Column(name = "fcltynm", nullable = false, length = 100)
    private String fcltynm;

    @Column(name = "area", length = 50)
    private String area;

    @Builder
    public Venue(String venueId, String fcltynm, String area) {
        this.venueId = venueId;
        this.fcltynm = fcltynm;
        this.area = area;
    }

    public void updateVenue(String fcltynm, String area) {
        this.fcltynm = fcltynm;
        this.area = area;
    }
}
