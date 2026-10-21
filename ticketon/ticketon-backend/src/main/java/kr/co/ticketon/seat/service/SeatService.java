/*
package kr.co.ticketon.seat.service;

import kr.co.ticketon.seat.dto.SeatResponseDto;
import kr.co.ticketon.seat.entity.ScheduleSeat;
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

    // 특정 공연 회차의 전체 좌석 조회
    public List<SeatResponseDto> getSeatsBySchedule(Long scheduleId) {
        List<ScheduleSeat> seats =
                scheduleSeatRepository.findAllBySchedule_ScheduleId(scheduleId);

        return seats.stream()
                .map(SeatResponseDto::from)
                .toList();
    }

    // 특정 공연 회차의 좌석을 상태별로 조회
    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    ) {
        List<ScheduleSeat> seats =
                scheduleSeatRepository
                        .findAllBySchedule_ScheduleIdAndStatus(scheduleId, status);

        return seats.stream()
                .map(SeatResponseDto::from)
                .toList();
    }
}*/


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
        return scheduleSeatRepository.findAllByScheduleId(scheduleId)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }

    public List<SeatResponseDto> getSeatsByScheduleAndStatus(
            Long scheduleId,
            ScheduleSeatStatus status
    ) {
        return scheduleSeatRepository
                .findAllByScheduleIdAndStatus(scheduleId, status)
                .stream()
                .map(SeatResponseDto::from)
                .toList();
    }
}

