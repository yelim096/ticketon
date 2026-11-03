package kr.co.ticketon.seat.service;

import kr.co.ticketon.seat.dto.SeatResponseDto;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.seat.repository.ScheduleSeatRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class SeatService {

    private final ScheduleSeatRepository scheduleSeatRepository;
    private final BookingWindowValidator bookingWindowValidator;

    public SeatService(ScheduleSeatRepository scheduleSeatRepository, BookingWindowValidator bookingWindowValidator) {
        this.scheduleSeatRepository = scheduleSeatRepository;
        this.bookingWindowValidator = bookingWindowValidator;
    }

    public List<SeatResponseDto> getSeatsBySchedule(Long scheduleId) {
        bookingWindowValidator.validate(scheduleId);
        return scheduleSeatRepository.findAllBySchedule_ScheduleId(scheduleId)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }

    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    ) {
        bookingWindowValidator.validate(scheduleId);
        return scheduleSeatRepository
                .findAllBySchedule_ScheduleIdAndStatus(scheduleId, status)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }
}

