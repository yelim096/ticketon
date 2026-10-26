package kr.co.ticketon.seat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.entity.VenueSeat;

import java.math.BigDecimal;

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

    private final Integer posX;
    private final Integer posY;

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
            Integer posX,
            Integer posY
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
    }

    public static SeatResponseDto from(ScheduleSeat scheduleSeat) {
        VenueSeat venueSeat = scheduleSeat.getVenueSeat();

        return new SeatResponseDto(
                scheduleSeat.getScheduleSeatId(),
                venueSeat.getVenueSeatId(),
                venueSeat.getFloor(),
                venueSeat.getSection(),
                venueSeat.getRowLabel(),
                venueSeat.getSeatNumber(),
                scheduleSeat.getSeatGrade(),
                venueSeat.isWheelchair(),
                scheduleSeat.getPrice(),
                scheduleSeat.getStatus(),
                venueSeat.getPosX(),
                venueSeat.getPosY()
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

    public Integer getPosX() {
        return posX;
    }

    public Integer getPosY() {
        return posY;
    }
}