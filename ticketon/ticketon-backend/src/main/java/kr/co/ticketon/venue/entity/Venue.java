package kr.co.ticketon.venue.entity;

import jakarta.persistence.*;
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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mt10id")
    private String venueId;

    @Column(name = "fcltynm", nullable = false, length = 200)
    private String fcltynm; // 공연시설명

    @Column(name = "area", length = 50)
    private String area; // 지역 (서울, 경기 등)

    @Builder
    public Venue(String venueId, String fcltynm, String area) {
        this.venueId = venueId;
        this.fcltynm = fcltynm;
        this.area = area;
    }
}