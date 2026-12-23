package kr.co.ticketon.admin.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import kr.co.ticketon.admin.entity.PointHistory;

/*
 * 포인트 이력 Repository (관리자 지급·회수 저장, 회원별 이력 조회).
 */
public interface AdminPointHistoryRepository extends JpaRepository<PointHistory, Long> {

    /* 회원의 포인트 이력 (날짜 최신순. 나중에 채운 과거 이력은 ID 가 커서 ID 순으로는 맨 위에 나온다) */
    Page<PointHistory> findByMemberIdOrderByCreatedAtDescPointHistoryIdDesc(Long memberId, Pageable pageable);

    /* 예매 건 보상 이력 (관리자 지급 + booking_id) — 예매 상세에 표시 */
    List<PointHistory> findByBookingIdAndTypeOrderByPointHistoryIdDesc(Long bookingId, String type);

    /* 예매 건 보상 횟수 — 중복 지급 확인 */
    long countByBookingIdAndType(Long bookingId, String type);
}