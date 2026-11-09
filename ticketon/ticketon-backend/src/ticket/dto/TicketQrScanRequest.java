package kr.co.ticketon.ticket.dto;

import jakarta.validation.constraints.NotBlank;

public record TicketQrScanRequest(@NotBlank String qrToken) {}
