package kr.co.ticketon.booking.dto;

import java.util.List;

public record CancelPendingRequest(List<Long> scheduleSeatIds) {}