package kr.co.ticketon.admin.dto;

/*
 * 회차별 좌석 수 (서비스 내부용, 응답으로 바로 나가지 않음).
 * AdminScheduleSeatRepository.countBySchedules()의 JPQL로 만들어진다.
 */
public record AdminScheduleSeatCount(
        Long scheduleId,
        Long totalSeats,
        Long availableSeats
) {
}