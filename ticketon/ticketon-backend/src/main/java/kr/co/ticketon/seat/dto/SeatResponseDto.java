package kr.co.ticketon.seat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.entity.VenueSeat;
import kr.co.ticketon.seat.pricing.SeatPricing;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class SeatResponseDto {

    private final Long scheduleSeatId;
    private final Long venueSeatId;

    private final Integer floor;
    private final String section;
    private final String rowLabel;
    private final String seatNumber;

    private final String seatGrade;
    @JsonProperty("isWheelchair")
    private final boolean isWheelchair;
    private final BigDecimal price;
    private final ScheduleSeatStatus status;

    private final BigDecimal posX;
    private final BigDecimal posY;
    private final BigDecimal rotation;

    public SeatResponseDto(
            Long scheduleSeatId,
            Long venueSeatId,
            Integer floor,
            String section,
            String rowLabel,
            String seatNumber,
            String seatGrade,
            boolean isWheelchair,
            BigDecimal price,
            ScheduleSeatStatus status,
            BigDecimal posX,
            BigDecimal posY,
            BigDecimal rotation
    ) {
        this.scheduleSeatId = scheduleSeatId;
        this.venueSeatId = venueSeatId;
        this.floor = floor;
        this.section = section;
        this.rowLabel = rowLabel;
        this.seatNumber = seatNumber;
        this.seatGrade = seatGrade;
        this.isWheelchair = isWheelchair;
        this.price = price;
        this.status = status;
        this.posX = posX;
        this.posY = posY;
        this.rotation = rotation;
    }

    public static SeatResponseDto from(ScheduleSeat scheduleSeat) {
        VenueSeat venueSeat = scheduleSeat.getVenueSeat();

        // 만료된 임시 선점은 정리 스케줄러가 돌기 전에도 예매 가능으로 표시한다.
        ScheduleSeatStatus status = scheduleSeat.getStatus();
        if (status == ScheduleSeatStatus.HELD
                && scheduleSeat.getHoldExpiresAt() != null
                && !scheduleSeat.getHoldExpiresAt().isAfter(LocalDateTime.now())) {
            status = ScheduleSeatStatus.AVAILABLE;
        }


        return new SeatResponseDto(
                scheduleSeat.getScheduleSeatId(),
                venueSeat.getVenueSeatId(),
                venueSeat.getFloor(),
                venueSeat.getSection(),
                venueSeat.getRowLabel(),
                venueSeat.getSeatNumber(),
                scheduleSeat.getSeatGrade(),
                venueSeat.isWheelchair(),
                SeatPricing.displayPrice(scheduleSeat),   // 휠체어석은 50% 적용가
                status,
                venueSeat.getPosX(),
                venueSeat.getPosY(),
                venueSeat.getRotation()
        );
    }

    public Long getScheduleSeatId() {
        return scheduleSeatId;
    }

    public Long getVenueSeatId() {
        return venueSeatId;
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

    @JsonProperty("isWheelchair")
    public boolean isWheelchair() { return isWheelchair; }

    public BigDecimal getPrice() {
        return price;
    }

    public ScheduleSeatStatus getStatus() {
        return status;
    }

    public BigDecimal getPosX() {
        return posX;
    }

    public BigDecimal getPosY() {
        return posY;
    }

    public BigDecimal getRotation() { return rotation; }
}