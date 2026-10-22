package kr.co.ticketon.performance.dto;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class PerformanceResponseDto {
    private String performanceId;
    private String title;
    private String genreName;
    private String prfState;
    private LocalDate startDate;
    private LocalDate endDate;
    private String poster;      // 기존 필드
    private String posterUrl;   // 💡 프론트엔드 호환을 위해 추가

    public PerformanceResponseDto(Performance performance) {
        this.performanceId = performance.getPerformanceId();
        this.title = performance.getPrfnm();
        this.genreName = performance.getGenrenm();
        this.prfState = performance.getPrfState();
        this.startDate = performance.getPrfpdfrom();
        this.endDate = performance.getPrfpdto();

//        String url = null;
//        if (performance.getPoster() != null && !performance.getPoster().isBlank()) {
//            url = performance.getPoster();
//        } else if (performance.getImages() != null) {
//            url = performance.getImages().stream()
//                    .filter(img -> "POSTER".equalsIgnoreCase(img.getImageType()))
//                    .map(PerformanceImage::getImageUrl)
//                    .findFirst()
//                    .orElse(null);
//        }
//
//        this.poster = url;
//        this.posterUrl = url; // 💡 양쪽 다 동일하게 세팅
    }
}