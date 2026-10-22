package kr.co.ticketon.performance.kopis.service;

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
import org.springframework.scheduling.annotation.Scheduled;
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

    @Value("${app.kopis.api.key}")
    private String apiKey;

    @Value("${app.kopis.api.base-url}")
    private String baseUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final PerformanceImageRepository performanceImageRepository;
    private final ScheduleRepository scheduleRepository;

    public void fetchAndSaveByStateOnly(String targetStateCode, int targetCount) {
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");

        String stdate = today.minusYears(1).format(formatter);
        String eddate = today.plusYears(1).format(formatter);

        int cpage = 1;
        int newlyCollected = 0;
        int rows = 100;

        String cleanBaseUrl = baseUrl != null ? baseUrl.replaceAll(";", "").replaceAll("/$", "") : "http://www.kopis.or.kr/openApi/restful";

        System.out.println("==================================================");
        System.out.println(">>> [수집 시작] 상태코드: " + targetStateCode + " (목표 개수: " + targetCount + "개)");
        System.out.println("==================================================");

        while (newlyCollected < targetCount && cpage <= 25) {
            try {
                Thread.sleep(1500);

                // 💡 목록 API 요청 시 prfstate 파라미터를 추가하여 해당 상태 공연만 효율적으로 조회
                URI uri = UriComponentsBuilder.fromUriString(cleanBaseUrl + "/pblprfr")
                        .queryParam("service", apiKey)
                        .queryParam("stdate", stdate)
                        .queryParam("eddate", eddate)
                        .queryParam("cpage", cpage)
                        .queryParam("rows", rows)
                        .queryParam("prfstate", targetStateCode) // 상태 코드 직접 전달
                        .encode()
                        .build()
                        .toUri();

                System.out.println(">>> [목록 요청] 페이지: " + cpage + ", URL: " + uri);

                byte[] responseBytes = restTemplate.getForObject(uri, byte[].class);
                if (responseBytes == null || responseBytes.length == 0) break;

                String xmlResponse = new String(responseBytes, StandardCharsets.UTF_8);

                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                DocumentBuilder builder = factory.newDocumentBuilder();
                Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
                doc.getDocumentElement().normalize();

                NodeList nList = doc.getElementsByTagName("db");
                System.out.println(">>> [목록 파싱] 현재 페이지(" + cpage + ") 항목 개수: " + nList.getLength());
                if (nList.getLength() == 0) break;

                for (int i = 0; i < nList.getLength(); i++) {
                    if (newlyCollected >= targetCount) break;

                    Element element = (Element) nList.item(i);
                    String mt20id = getTagValue("mt20id", element);
                    String prfnm = getTagValue("prfnm", element);

                    if (mt20id == null || mt20id.isBlank()) continue;

                    if (performanceRepository.existsById(mt20id)) {
                        continue;
                    }

                    System.out.println("   + [타겟 발견] 상세 조회 진입 -> ID: " + mt20id + ", 제목: " + prfnm);

                    try {
                        Thread.sleep(1800); // 400 방화벽 방지 딜레이

                        boolean saved = fetchAndSaveDetail(cleanBaseUrl, mt20id, targetStateCode);
                        if (saved) {
                            newlyCollected++;
                            System.out.println("   👉 [DB 적재 성공 완료!] (" + newlyCollected + "/" + targetCount + ") ID: " + mt20id);
                        }
                    } catch (Exception ex) {
                        System.err.println("   ❌ [예외 발생] ID: " + mt20id + " - 원인: " + ex.getMessage());
                    }
                }
                cpage++;
            } catch (Exception e) {
                System.err.println(">>> [페이지 수집 오류] cpage: " + cpage + " - 원인: " + e.getMessage());
                break;
            }
        }
        System.out.println("==================================================");
        System.out.println(">>> [수집 종료] 최종 적재량: " + newlyCollected + "개");
        System.out.println("==================================================");
    }

    @Transactional
    public boolean fetchAndSaveDetail(String cleanBaseUrl, String mt20id, String targetStateCode) {
        try {
            URI detailUri = UriComponentsBuilder.fromUriString(cleanBaseUrl + "/pblprfr/" + mt20id)
                    .queryParam("service", apiKey)
                    .encode()
                    .build()
                    .toUri();

            byte[] detailBytes = restTemplate.getForObject(detailUri, byte[].class);
            if (detailBytes == null || detailBytes.length == 0) return false;

            String detailXml = new String(detailBytes, StandardCharsets.UTF_8);

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(detailXml)));
            doc.getDocumentElement().normalize();

            NodeList dbList = doc.getElementsByTagName("db");
            if (dbList.getLength() == 0) return false;

            Element detailEl = (Element) dbList.item(0);

            String mt10id = getTagValue("mt10id", detailEl);
            String fcltynm = getTagValue("fcltynm", detailEl);
            String area = getTagValue("area", detailEl);

            // 지역 필터링 (서울, 경기, 인천)
            boolean isSeoulGyeonggi = (area != null && (
                    area.contains("서울") || area.contains("경기") || area.contains("인천") || area.isBlank()
            ));

            if (!isSeoulGyeonggi) {
                return false; // 타 지역은 즉시 스킵
            }

            if (mt10id == null || mt10id.isBlank()) {
                mt10id = "VENUE_" + mt20id;
            }
            if (fcltynm == null || fcltynm.isBlank()) {
                fcltynm = "미정공연장";
            }

            final String finalMt10id = mt10id;
            final String finalFcltynm = fcltynm;

            // Venue 안전 조회 및 저장
            Venue venue = venueRepository.findById(finalMt10id)
                    .orElse(null);

            if (venue == null) {
                Venue newVenue = Venue.builder()
                        .venueId(finalMt10id)
                        .fcltynm(finalFcltynm)
                        .area(area != null ? area : "기타")
                        .build();

                venue = venueRepository.saveAndFlush(newVenue);
            }

            String prfnm = getTagValue("prfnm", detailEl);
            String genrenm = getTagValue("genrenm", detailEl);
            String rawPrfState = getTagValue("prfstate", detailEl);
            String prfpdfrom = getTagValue("prfpdfrom", detailEl);
            String prfpdto = getTagValue("prfpdto", detailEl);
            String posterUrl = getTagValue("poster", detailEl);
            String prfcast = getTagValue("prfcast", detailEl);
            String prfcrew = getTagValue("prfcrew", detailEl);
            String prfruntime = getTagValue("prfruntime", detailEl);
            String prfage = getTagValue("prfage", detailEl);
            String entrpsnmP = getTagValue("entrpsnmP", detailEl);
            String pcseguidance = getTagValue("pcseguidance", detailEl);
            String dtguidance = getTagValue("dtguidance", detailEl);

            String stateName;
            if ("02".equals(rawPrfState) || "공연중".equals(rawPrfState)) {
                stateName = "공연중";
            } else if ("03".equals(rawPrfState) || "공연완료".equals(rawPrfState)) {
                stateName = "공연완료";
            } else {
                stateName = "공연예정";
            }

            LocalDate startDate = parseDate(prfpdfrom);
            LocalDate endDate = parseDate(prfpdto);

            // Performance 저장
            Performance performance = Performance.builder()
                    .performanceId(mt20id)
                    .prfnm(prfnm != null ? prfnm : "제목미정")
                    .venue(venue)
                    .prfpdfrom(startDate)
                    .prfpdto(endDate)
                    .genrenm(genrenm != null ? genrenm : "기타")
                    .prfState(stateName)
                    .prfcast(prfcast)
                    .prfcrew(prfcrew)
                    .prfruntime(prfruntime)
                    .prfage(prfage)
                    .entrpsnmP(entrpsnmP)
                    .pcseguidance(pcseguidance)
                    .dtguidance(dtguidance)
                    .build();

            performanceRepository.save(performance);

            // Image 저장
            if (posterUrl != null && !posterUrl.isBlank()) {
                PerformanceImage image = PerformanceImage.builder()
                        .performanceId(mt20id)
                        .imageType("POSTER")
                        .imageUrl(posterUrl)
                        .displayOrder(1)
                        .build();
                performanceImageRepository.save(image);
            }

            // Schedule 저장
            if (startDate != null) {
                PerformanceSchedule schedule = PerformanceSchedule.builder()
                        .performance(performance)
                        .venue(venue)
                        .startAt(startDate.atTime(19, 0))
                        .endAt(startDate.atTime(21, 0))
                        .status("SCHEDULED")
                        .build();
                scheduleRepository.save(schedule);
            }

            return true;
        } catch (Exception e) {
            System.err.println("      ❌ [상세 저장 중 에러 발생] mt20id: " + mt20id + " | 원인: " + e.getMessage());
            return false;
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

    @Scheduled(cron = "0 0 3 * * *")
    public void autoSyncPerformances() {
        try {
            fetchAndScopeSync();
        } catch (Exception e) {
            System.err.println("스케줄러 오류: " + e.getMessage());
        }
    }

    public void fetchAndScopeSync() {
        fetchAndSaveByStateOnly("02", 5);
        try { Thread.sleep(3000); } catch (Exception ignored) {}
        fetchAndSaveByStateOnly("01", 5);
    }
}