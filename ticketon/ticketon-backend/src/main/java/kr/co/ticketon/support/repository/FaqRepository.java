package kr.co.ticketon.support.repository;

import kr.co.ticketon.support.entity.Faq;
import kr.co.ticketon.support.entity.FaqStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FaqRepository extends JpaRepository<Faq, Long> {

    List<Faq> findByStatusOrderBySortOrderAscIdAsc(FaqStatus status);
}
