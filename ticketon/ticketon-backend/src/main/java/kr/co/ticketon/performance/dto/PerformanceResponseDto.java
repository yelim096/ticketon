package kr.co.ticketon.performance.dto;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.venue.dto.VenueResponseDto;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class PerformanceResponseDto {

    // 기존 DTO 필드 유지
    private String performanceId;
    private String title;
    private String genreName;
    private String prfState;
    private LocalDate startDate;
    private LocalDate endDate;
    private String poster;
    private String posterUrl;

    // 프론트엔드 호환 필드
    private String prfnm;
    private String genrenm;
    private LocalDate prfpdfrom;
    private LocalDate prfpdto;

    // 공연장 정보
    private VenueResponseDto venue;

    // 공연 상세 정보
    private String prfruntime;
    private String prfage;
    private String pcseguidance;
    private String prfcast;
    private String entrpsnmP;
    private String dtguidance;

    // 기존 생성자 유지 (상세 조회 등에서 사용)
    public PerformanceResponseDto(Performance performance) {
        this(
                performance,
                performance == null ? null : performance.getPoster()
        );
    }

    // 포스터 URL을 외부에서 전달받는 생성자 (목록 및 랭킹용)
    public PerformanceResponseDto(
            Performance performance,
            String posterUrl
    ) {

        if (performance == null) {
            throw new IllegalArgumentException(
                    "공연 정보가 존재하지 않습니다."
            );
        }

        // 기존 필드
        this.performanceId = performance.getPerformanceId();
        this.title = performance.getPrfnm();
        this.genreName = performance.getGenrenm();
        this.prfState = performance.getPrfState();
        this.startDate = performance.getPrfpdfrom();
        this.endDate = performance.getPrfpdto();

        // 프론트엔드 호환 필드
        this.prfnm = performance.getPrfnm();
        this.genrenm = performance.getGenrenm();
        this.prfpdfrom = performance.getPrfpdfrom();
        this.prfpdto = performance.getPrfpdto();

        // 포스터
        this.poster = posterUrl;
        this.posterUrl = posterUrl;

        // 공연장
        this.venue = performance.getVenue() == null
                ? null
                : VenueResponseDto.from(performance.getVenue());

        // 공연 상세 정보
        this.prfruntime = performance.getPrfruntime();
        this.prfage = performance.getPrfage();
        this.pcseguidance = performance.getPcseguidance();
        this.prfcast = performance.getPrfcast();
        this.entrpsnmP = performance.getEntrpsnmP();
        this.dtguidance = performance.getDtguidance();
    }
}