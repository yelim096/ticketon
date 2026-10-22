package kr.co.ticketon.seat.dto;

import java.util.List;

public class SeatHoldRequestDto {

    private List<Long> scheduleSeatIds;

    public SeatHoldRequestDto() {
    }

    public List<Long> getScheduleSeatIds() {
        return scheduleSeatIds;
    }

    public void setScheduleSeatIds(List<Long> scheduleSeatIds) {
        this.scheduleSeatIds = scheduleSeatIds;
    }
}
