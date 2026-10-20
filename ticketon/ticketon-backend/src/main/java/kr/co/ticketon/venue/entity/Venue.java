package kr.co.ticketon.venue.entity;

import jakarta.persistence.*;
import kr.co.ticketon.global.entity.BaseTimeEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "venue")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Venue extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "venue_id")
    private Long venueId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "total_seats")
    private Integer totalSeats;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Builder
    public Venue(String name, String address, Integer totalSeats, String status) {
        this.name = name;
        this.address = address;
        this.totalSeats = totalSeats;
        this.status = status != null ? status : "ACTIVE";
    }
}