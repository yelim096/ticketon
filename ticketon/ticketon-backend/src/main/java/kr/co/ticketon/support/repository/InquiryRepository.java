package kr.co.ticketon.support.repository;

import kr.co.ticketon.support.entity.Inquiry;
import kr.co.ticketon.support.entity.InquiryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    //사용자 : 내 목의 목록
    List<Inquiry> findByMember_IdOrderByIdDesc(Long memberId);

    //관리자 : 전체 목록(페이징, 작성자 정보 함께 조회)
    @EntityGraph(attributePaths = "member")
    Page<Inquiry> findAllByOrderByIdDesc(Pageable pageable);

    //관리자 : 상태별 목록
    @EntityGraph(attributePaths = "member")
    Page<Inquiry> findByStatusOrderByIdDesc(InquiryStatus status, Pageable pageable);

    // 상태별 문의 수 (답변 대기 개수)
    long countByStatus(InquiryStatus status);
}
