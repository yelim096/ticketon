package kr.co.ticketon.admin.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import kr.co.ticketon.admin.entity.PointHistory;

/*
 * 포인트 이력 Repository (관리자 지급·회수 저장, 회원별 이력 조회).
 */
public interface AdminPointHistoryRepository extends JpaRepository<PointHistory, Long> {

    /* 회원의 포인트 이력 (최신순) */
    Page<PointHistory> findByMemberIdOrderByPointHistoryIdDesc(Long memberId, Pageable pageable);
}