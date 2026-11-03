package kr.co.ticketon.seat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;

@Entity
@Table(
        name = "venue_seat",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_venue_seat_location",
                        // 실제 DB 유니크 키와 같게 맞춘다 (층·휠체어 여부가 다르면 다른 좌석)
                        columnNames = {
                                "venue_id",
                                "floor",
                                "section",
                                "row_label",
                                "seat_number",
                                "is_wheelchair"
                        }
                )
        }
)
public class VenueSeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "venue_seat_id")
    private Long venueSeatId;

    // 공연장 ID
    @Column(name = "venue_id", nullable = false, length = 20)
    private String venueId;

    // 층 (숫자)
    @Column(name = "floor")
    private Integer floor;

    // 구역 (예: A구역, B구역)
    @Column(name = "section", length = 50)
    private String section = "";

    // 열 (예: 1열, 2열)
    @Column(name = "row_label", length = 20)
    private String rowLabel = "";

    // 좌석 번호
    @Column(name = "seat_number", nullable = false, length = 20)
    private String seatNumber;

    // 좌석 등급 (예: VIP, R, S, A)
    @Column(name = "seat_grade", nullable = false, length = 20)
    private String seatGrade;

    // 휠체어석 여부
    @Column(name = "is_wheelchair", nullable = false)
    private boolean wheelchair = false;

    // 좌석 배치도상의 X 좌표
    @Column(name = "pos_x", precision = 7, scale = 2)
    private BigDecimal posX;

    // 좌석 배치도상의 Y 좌표
    @Column(name = "pos_y", precision = 7, scale = 2)
    private BigDecimal posY;

    @Column(name = "rotation", nullable = false, precision = 5, scale = 2)
    private BigDecimal rotation = BigDecimal.ZERO;

    // 좌석 사용 여부
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected VenueSeat() {
        // JPA 기본 생성자
    }

    public VenueSeat(
            String venueId,
            Integer floor,
            String section,
            String rowLabel,
            String seatNumber,
            String seatGrade,
            boolean wheelchair,
            BigDecimal posX,
            BigDecimal posY
    ) {
        this.venueId = venueId;
        this.floor = floor;
        this.section = section == null ? "" : section;
        this.rowLabel = rowLabel == null ? "" : rowLabel;
        this.seatNumber = seatNumber;
        this.seatGrade = seatGrade;
        this.wheelchair = wheelchair;
        this.posX = posX;
        this.posY = posY;
        this.active = true;
    }

    public Long getVenueSeatId() {
        return venueSeatId;
    }

    public String getVenueId() {
        return venueId;
    }

    public Integer getFloor() { return floor; }

    public String getSection() {
        return section;
    }

    public String getRowLabel() {
        return rowLabel;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public String getSeatGrade() {
        return seatGrade;
    }

    public boolean isWheelchair() { return wheelchair; }

    public BigDecimal getPosX() {
        return posX;
    }

    public BigDecimal getPosY() {
        return posY;
    }

    public BigDecimal getRotation() { return rotation; }

    public void changeRotation(BigDecimal rotation) {
        this.rotation = rotation == null ? BigDecimal.ZERO : rotation;
    }

    public boolean isActive() {
        return active;
    }
}