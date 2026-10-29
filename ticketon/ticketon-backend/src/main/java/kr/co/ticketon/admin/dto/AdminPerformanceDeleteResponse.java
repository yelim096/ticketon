package kr.co.ticketon.admin.dto;

/* 공연 삭제 결과: 지운 공연 ID와 함께 지운 회차 수 (화면 안내용) */
public record AdminPerformanceDeleteResponse(String performanceId, int deletedSchedules) {
}