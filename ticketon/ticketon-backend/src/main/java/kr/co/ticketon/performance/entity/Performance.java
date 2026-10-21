package kr.co.ticketon.performance.entity;

import jakarta.persistence.*;
import kr.co.ticketon.venue.entity.Venue;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "performance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Performance {

    @Id
    @Column(name = "mt20id", length = 20)
    private String performanceId;

    @Column(name = "prfnm", nullable = false, length = 200)
    private String title;

    @Column(name = "genrenm", length = 50)
    private String genreName;

    @Column(name = "prfstate", length = 50)
    private String prfState;

    @Column(name = "prfpdfrom")
    private LocalDate startDate;

    @Column(name = "prfpdto")
    private LocalDate endDate;

    @Column(name = "poster", length = 500)
    private String poster;

    // 💡 createdAt 필드는 클래스 레벨에 선언해야 합니다!
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mt10id")
    private Venue venue;

    @Builder
    public Performance(String performanceId, String title, String genreName, String prfState,
                       LocalDate startDate, LocalDate endDate, String poster, Venue venue) {
        this.performanceId = performanceId;
        this.title = title;
        this.genreName = genreName;
        this.prfState = prfState;
        this.startDate = startDate;
        this.endDate = endDate;
        this.poster = poster;
        this.venue = venue;
        // 생성자 안에는 필드 선언을 넣지 않습니다.
    }
}