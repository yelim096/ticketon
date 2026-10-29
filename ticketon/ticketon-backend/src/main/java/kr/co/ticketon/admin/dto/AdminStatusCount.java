package kr.co.ticketon.admin.dto;

import kr.co.ticketon.booking.entity.BookingStatus;

/* 예매 상태별 건수 (회원 상세 요약). JPQL "select new ..." 로 만들어진다 */
public record AdminStatusCount(BookingStatus status, Long count) {
}