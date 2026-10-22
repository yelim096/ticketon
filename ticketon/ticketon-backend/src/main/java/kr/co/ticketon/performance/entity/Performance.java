package kr.co.ticketon.performance.entity;

import jakarta.persistence.*;
import kr.co.ticketon.venue.entity.Venue;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "performance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Performance {

    @Id
    @Column(name = "mt20id", length = 20)
    private String performanceId; // 공연 ID (PK)

    @Column(name = "prfnm", nullable = false, length = 200)
    private String prfnm; // 공연명

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mt10id")
    private Venue venue; // 공연시설 FK

    @Column(name = "prfpdfrom")
    private LocalDate prfpdfrom; // 공연시작일

    @Column(name = "prfpdto")
    private LocalDate prfpdto; // 공연종료일

    @Column(name = "genrenm", length = 100)
    private String genrenm; // 장르명

    @Column(name = "prfstate", length = 50)
    private String prfState; // 공연상태

    @Column(name = "prfcast", columnDefinition = "TEXT")
    private String prfcast; // 출연진

    @Column(name = "prfcrew", columnDefinition = "TEXT")
    private String prfcrew; // 제작진

    @Column(name = "prfruntime", length = 50) // 기존 필드 유지
    private String prfruntime; // 런타임

    @Column(name = "prfage", length = 100)
    private String prfage; // 관람 연령

    @Column(name = "entrpsnmP", length = 200)
    private String entrpsnmP; // 제작사

    @Column(name = "pcseguidance", length = 500)
    private String pcseguidance; // 티켓 가격

    @Column(name = "dtguidance", columnDefinition = "TEXT")
    private String dtguidance; // 공연 시간 안내

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    // 💡 1. 이미지 테이블(performance_image)과 1대다 연관관계 매핑 (DB 컬럼 추가 없음)
    @OneToMany(fetch = FetchType.LAZY)
    @JoinColumn(name = "mt20id", referencedColumnName = "mt20id", insertable = false, updatable = false)
    private List<PerformanceImage> images;

    // 💡 2. images 목록에서 'POSTER' 타입을 찾아 URL을 반환하는 헬퍼 메서드
    public String getPoster() {
        if (images != null) {
            return images.stream()
                    .filter(img -> "POSTER".equalsIgnoreCase(img.getImageType()))
                    .map(PerformanceImage::getImageUrl)
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    @Builder
    public Performance(String performanceId, String prfnm, Venue venue, LocalDate prfpdfrom, LocalDate prfpdto,
                       String genrenm, String prfState, String prfcast, String prfcrew, String prfruntime,
                       String prfage, String entrpsnmP, String pcseguidance, String dtguidance) {
        this.performanceId = performanceId;
        this.prfnm = prfnm;
        this.venue = venue;
        this.prfpdfrom = prfpdfrom;
        this.prfpdto = prfpdto;
        this.genrenm = genrenm;
        this.prfState = prfState;
        this.prfcast = prfcast;
        this.prfcrew = prfcrew;
        this.prfruntime = prfruntime;
        this.prfage = prfage;
        this.entrpsnmP = entrpsnmP;
        this.pcseguidance = pcseguidance;
        this.dtguidance = dtguidance;
    }
}