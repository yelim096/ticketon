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
    @Column(name = "mt10id", length = 20)
    private String venueId; // String 타입의 PK

    @Column(name = "fcltynm", nullable = false, length = 100)
    private String name;

    @Builder
    public Venue(String venueId, String name) {
        this.venueId = venueId;
        this.name = name;
    }
}