package kr.co.ticketon.notification.dto;

import java.time.LocalDateTime;

/*
 * 알림에 붙일 공연 정보 한 줄 (NotificationRepository.findPosters 결과)
 * - posterUrl   : 공연 포스터 (작은 이미지용)
 * - firstStartAt: 첫 공연 시각 (취소되지 않은 회차 중 가장 빠른 것) → 선호 장르 팝업의 D-day 표시용
 */
public interface PosterRow {
    String getPerformanceId();
    String getPosterUrl();
    LocalDateTime getFirstStartAt();
}