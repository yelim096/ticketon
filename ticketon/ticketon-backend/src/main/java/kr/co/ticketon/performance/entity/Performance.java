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
    private String performanceId;

    @Column(name = "prfnm", nullable = false, length = 200)
    private String prfnm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mt10id")
    private Venue venue;

    @Column(name = "prfpdfrom")
    private LocalDate prfpdfrom;

    @Column(name = "prfpdto")
    private LocalDate prfpdto;

    @Column(name = "genrenm", length = 100)
    private String genrenm;

    @Column(name = "prfstate", length = 50)
    private String prfState;

    @Column(name = "prfcast", columnDefinition = "TEXT")
    private String prfcast;

    @Column(name = "prfcrew", columnDefinition = "TEXT")
    private String prfcrew;

    @Column(name = "prfplccd", columnDefinition = "TEXT")
    private String prfplccd;

    @Column(name = "prfruntime", length = 50)
    private String prfruntime;

    @Column(name = "prfage", length = 100)
    private String prfage;

    @Column(name = "entrpsnmP", length = 200)
    private String entrpsnmP;

    @Column(name = "pcseguidance", length = 500)
    private String pcseguidance;

    @Column(name = "dtguidance", columnDefinition = "TEXT")
    private String dtguidance;

    @Column(
            name = "created_at",
            insertable = false,
            updatable = false
    )
    private LocalDateTime createdAt;

    @OneToMany(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "mt20id",
            referencedColumnName = "mt20id",
            insertable = false,
            updatable = false
    )
    private List<PerformanceImage> images;

    /**
     * POSTER 타입 이미지 URL 반환
     */
    public String getPoster() {
        if (images != null) {
            return images.stream()
                    .filter(img ->
                            "POSTER".equalsIgnoreCase(img.getImageType()))
                    .map(PerformanceImage::getImageUrl)
                    .filter(url -> url != null && !url.isBlank())
                    .findFirst()
                    .orElse(null);
        }

        return null;
    }

    /**
     * 기존 공연 정보 갱신
     *
     * 공연 ID는 변경하지 않는다.
     */
    public void updatePerformance(
            String prfnm,
            Venue venue,
            LocalDate prfpdfrom,
            LocalDate prfpdto,
            String genrenm,
            String prfState,
            String prfcast,
            String prfcrew,
            String prfruntime,
            String prfage,
            String entrpsnmP,
            String pcseguidance,
            String dtguidance
    ) {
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

    @Builder
    public Performance(
            String performanceId,
            String prfnm,
            Venue venue,
            LocalDate prfpdfrom,
            LocalDate prfpdto,
            String genrenm,
            String prfState,
            String prfcast,
            String prfcrew,
            String prfruntime,
            String prfage,
            String entrpsnmP,
            String pcseguidance,
            String dtguidance
    ) {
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