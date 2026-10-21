package kr.co.ticketon.performance.kopis;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.repository.VenueRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class KopisApiService {

    @Value("${kopis.api.key}")
    private String apiKey;

    @Value("${kopis.api.base-url}")
    private String baseUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final PerformanceImageRepository performanceImageRepository;
    private final ScheduleRepository scheduleRepository; // 💡 1. 스케줄 레포지토리 주입 추가

    @Transactional
    public void fetchAndSavePerformances(String stdate, String eddate, int cpage, int rows) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl + "/pblprfr")
                .queryParam("service", apiKey)
                .queryParam("stdate", stdate)
                .queryParam("eddate", eddate)
                .queryParam("cpage", cpage)
                .queryParam("rows", rows)
                .encode()
                .build()
                .toUri();

        byte[] responseBytes = restTemplate.getForObject(uri, byte[].class);
        if (responseBytes == null || responseBytes.length == 0) {
            return;
        }

        try {
            String xmlResponse = new String(responseBytes, StandardCharsets.UTF_8);

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
            doc.getDocumentElement().normalize();

            NodeList nList = doc.getElementsByTagName("db");

            for (int i = 0; i < nList.getLength(); i++) {
                Element element = (Element) nList.item(i);

                String mt20id = getTagValue("mt20id", element);
                String prfnm = getTagValue("prfnm", element);
                String genrenm = getTagValue("genrenm", element);
                String prfstate = getTagValue("prfstate", element);
                String prfpdfrom = getTagValue("prfpdfrom", element);
                String prfpdto = getTagValue("prfpdto", element);
                String mt10id = getTagValue("mt10id", element);
                String fcltynm = getTagValue("fcltynm", element);
                String posterUrl = getTagValue("poster", element);

                if (mt20id == null || mt20id.isBlank()) continue;

                // 1. 공연장(Venue) 정보 저장 또는 조회
                Venue venue;
                if (mt10id != null && !mt10id.isBlank()) {
                    String finalMt10id = mt10id;
                    venue = venueRepository.findById(finalMt10id).orElseGet(() -> {
                        Venue newVenue = Venue.builder()
                                .venueId(finalMt10id)
                                .name(fcltynm != null && !fcltynm.isBlank() ? fcltynm : "미정공연장")
                                .build();
                        return venueRepository.save(newVenue);
                    });
                } else {
                    // 💡 공연장 ID가 아예 없는 경우를 위한 '기본 공연장' 처리
                    venue = venueRepository.findById("DEFAULT_VENUE").orElseGet(() -> {
                        Venue defaultVenue = Venue.builder()
                                .venueId("DEFAULT_VENUE")
                                .name("기본 공연장")
                                .build();
                        return venueRepository.save(defaultVenue);
                    });
                }

                // 2. 공연(Performance) 정보 저장
                LocalDate startDate = parseDate(prfpdfrom);
                LocalDate endDate = parseDate(prfpdto);

                Venue finalVenue = venue;
                performanceRepository.findById(mt20id).ifPresentOrElse(
                        existing -> {},
                        () -> {
                            Performance performance = Performance.builder()
                                    .performanceId(mt20id)
                                    .title(prfnm)
                                    .genreName(genrenm)
                                    .prfState(prfstate != null && !prfstate.isBlank() ? prfstate : "공연중")
                                    .startDate(startDate)
                                    .endDate(endDate)
                                    .venue(finalVenue)
                                    .build();
                            Performance savedPerformance = performanceRepository.save(performance);

                            // 3. performance_image 테이블에 포스터 정보 저장
                            if (posterUrl != null && !posterUrl.isBlank()) {
                                PerformanceImage image = PerformanceImage.builder()
                                        .performanceId(mt20id)
                                        .imageType("POSTER")
                                        .imageUrl(posterUrl)
                                        .displayOrder(1)
                                        .build();
                                performanceImageRepository.save(image);
                            }

                            // 💡 4. performance_schedule 테이블에 기본 회차(스케줄) 정보 저장 (venue가 null이 아닐 때만 저장)
                            if (savedPerformance.getStartDate() != null && savedPerformance.getVenue() != null) {
                                PerformanceSchedule schedule = PerformanceSchedule.builder()
                                        .performance(savedPerformance)
                                        .venue(savedPerformance.getVenue())
                                        .startAt(savedPerformance.getStartDate().atTime(19, 0)) // 시작일 저녁 7시
                                        .endAt(savedPerformance.getStartDate().atTime(21, 0))   // 시작일 밤 9시
                                        .status("SCHEDULED")
                                        .build();

                                scheduleRepository.save(schedule);
                            }
                        }
                );
            }
            System.out.println(">>> KOPIS API 공연, 이미지 및 회차 데이터 적재 완료!");
        } catch (Exception e) {
            throw new RuntimeException("KOPIS XML 파싱 및 데이터 저장 중 오류 발생: " + e.getMessage(), e);
        }
    }

    private String getTagValue(String tag, Element element) {
        NodeList nlList = element.getElementsByTagName(tag);
        if (nlList.getLength() > 0 && nlList.item(0).getFirstChild() != null) {
            return nlList.item(0).getTextContent();
        }
        return "";
    }

    private LocalDate parseDate(String dateStr) {
        try {
            if (dateStr == null || dateStr.isBlank()) return null;
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd");
            return LocalDate.parse(dateStr, formatter);
        } catch (Exception e) {
            return null;
        }
    }

    @org.springframework.scheduling.annotation.Scheduled(cron = "0 0 3 * * *")
    public void autoSyncPerformances() {
        try {
            LocalDate today = LocalDate.now();
            LocalDate future = today.plusMonths(3);

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
            String stdate = today.format(formatter);
            String eddate = future.format(formatter);

            System.out.println(">>> [자동화 스케줄러] KOPIS 공연 데이터 동기화 시작: " + stdate + " ~ " + eddate);

            fetchAndSavePerformances(stdate, eddate, 1, 100);

            System.out.println(">>> [자동화 스케줄러] KOPIS 공연 데이터 동기화 완료!");
        } catch (Exception e) {
            System.err.println(">>> [자동화 스케줄러 오류] KOPIS 동기화 실패: " + e.getMessage());
        }
    }
}