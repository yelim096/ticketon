package kr.co.ticketon.performance.dto;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.venue.dto.VenueResponseDto;
import lombok.Getter;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Getter
public class PerformanceResponseDto {

    // 기존 DTO 필드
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

    // 상세 조회용 INTRO 이미지 목록
    private List<String> introImages = List.of();

    // 상세 조회 생성자
    public PerformanceResponseDto(Performance performance) {
        this(performance, performance == null ? null : performance.getPoster(), true);
    }

    // 목록 및 랭킹용 생성자
    public PerformanceResponseDto(Performance performance, String posterUrl) {
        this(performance, posterUrl, false);
    }

    private PerformanceResponseDto(
            Performance performance,
            String posterUrl,
            boolean includeIntroImages
    ) {
        if (performance == null) {
            throw new IllegalArgumentException("공연 정보가 존재하지 않습니다.");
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

        // 상세 조회에서만 INTRO 이미지 구성
        if (includeIntroImages && performance.getImages() != null) {
            this.introImages = performance.getImages().stream()
                    .filter(image -> image != null)
                    .filter(image -> "INTRO".equalsIgnoreCase(image.getImageType()))
                    .filter(image -> image.getImageUrl() != null && !image.getImageUrl().isBlank())
                    .sorted(
                            Comparator.comparing(PerformanceImage::getDisplayOrder)
                                    .thenComparing(PerformanceImage::getImageId)
                    )
                    .limit(4)
                    .map(PerformanceImage::getImageUrl)
                    .toList();
        }
    }
}