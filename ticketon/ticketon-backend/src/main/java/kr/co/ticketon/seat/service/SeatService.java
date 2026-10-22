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

    public SeatService(ScheduleSeatRepository scheduleSeatRepository) {
        this.scheduleSeatRepository = scheduleSeatRepository;
    }

    public List<SeatResponseDto> getSeatsBySchedule(Long scheduleId) {
        return scheduleSeatRepository.findAllBySchedule_ScheduleId(scheduleId)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }

    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    ) {
        return scheduleSeatRepository
                .findAllBySchedule_ScheduleIdAndStatus(scheduleId, status)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }
}

