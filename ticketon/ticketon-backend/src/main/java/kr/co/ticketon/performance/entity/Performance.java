package kr.co.ticketon.performance.entity;

import jakarta.persistence.*;
import kr.co.ticketon.venue.entity.Venue;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Entity
@Table(name = "performance")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Performance {

    @Id
    @Column(name = "mt20id", length = 20)
    private String mt20id; // 공연 ID (PK)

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

    @Column(name = "prfruntime", length = 50)
    private String prfruntime; // 런타임

    @Column(name = "prfage", length = 100)
    private String prfage; // 관람 연령

    @Column(name = "entrpsnmP", length = 200)
    private String entrpsnmP; // 제작사

    @Column(name = "pcseguidance", length = 500)
    private String pcseguidance; // 티켓 가격

    @Column(name = "dtguidance", columnDefinition = "TEXT")
    private String dtguidance; // 공연 시간 안내

    @Builder
    public Performance(String mt20id, String prfnm, Venue venue, LocalDate prfpdfrom, LocalDate prfpdto,
                       String genrenm, String prfState, String prfcast, String prfcrew, String prfruntime,
                       String prfage, String entrpsnmP, String pcseguidance, String dtguidance) {
        this.mt20id = mt20id;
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