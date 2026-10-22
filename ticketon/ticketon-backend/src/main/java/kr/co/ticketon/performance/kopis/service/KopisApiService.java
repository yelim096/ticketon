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

    private RestTemplate restTemplate = new RestTemplate();
    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final PerformanceImageRepository performanceImageRepository;
    private final ScheduleRepository scheduleRepository;

    @Transactional
    public void fetchAndSavePerformances(String stdate, String eddate, int cpage, int rows) {
        String cleanBaseUrl = baseUrl != null ? baseUrl.replaceAll(";", "").replaceAll("/$", "") : "http://www.kopis.or.kr/openApi/restful";
        System.out.println("apiKey: " + apiKey);
        System.out.println("baseUrl: " + baseUrl);
        System.out.println("stdate: " + stdate);
        System.out.println("eddate: " + eddate);
        System.out.println("cpage: " + cpage);
        System.out.println("rows: " + rows);
        URI uri = UriComponentsBuilder.fromUriString(cleanBaseUrl + "/pblprfr")
                .queryParam("service", apiKey)
                .queryParam("stdate", stdate)
                .queryParam("eddate", eddate)
                .queryParam("cpage", cpage)
                .queryParam("rows", rows)
                .encode()
                .build()
                .toUri();

        byte[] responseBytes = restTemplate.getForObject(uri, byte[].class);
        if (responseBytes == null || responseBytes.length == 0) return;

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
                if (mt20id != null && !mt20id.isBlank() && !performanceRepository.existsById(mt20id)) {
                    fetchAndSaveDetailWithRegionCheck(cleanBaseUrl, mt20id);
                }
            }
            System.out.println(">>> KOPIS API 공연 데이터 적재 완료!");
        } catch (Exception e) {
            throw new RuntimeException("KOPIS XML 파싱 오류: " + e.getMessage(), e);
        }
    }

    @Transactional
    public void fetchAndSaveByStateOnly(String targetStateCode, int targetCount) {
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");

        try {
            String stDate = today.minusMonths(2).format(formatter);
            String edDate = today.format(formatter);

            System.out.println(">>> [서울·경기권 타겟 수집 시작] 상태코드: " + targetStateCode + " (목표: " + targetCount + "개)");

            int cpage = 1;
            int newlyCollected = 0;
            int rows = 100;

            while (newlyCollected < targetCount && cpage <= 100) {
                String cleanBaseUrl = baseUrl != null ? baseUrl.replaceAll(";", "").replaceAll("/$", "") : "http://www.kopis.or.kr/openApi/restful";

                URI uri = UriComponentsBuilder.fromUriString(cleanBaseUrl + "/pblprfr")
                        .queryParam("service", apiKey)
                        .queryParam("stdate", stDate)
                        .queryParam("eddate", edDate)
                        .queryParam("cpage", cpage)
                        .queryParam("rows", rows)
                        .queryParam("prfstate", targetStateCode)
                        .encode()
                        .build()
                        .toUri();

                Thread.sleep(200);

                System.out.println("url: " + uri.toString());

                byte[] responseBytes = restTemplate.getForObject(uri, byte[].class);
                if (responseBytes == null || responseBytes.length == 0) break;

                String xmlResponse = new String(responseBytes, StandardCharsets.UTF_8);
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                DocumentBuilder builder = factory.newDocumentBuilder();
                Document doc = builder.parse(new InputSource(new StringReader(xmlResponse)));
                doc.getDocumentElement().normalize();

                NodeList nList = doc.getElementsByTagName("db");
                if (nList.getLength() == 0) break;

                int pageNewCount = 0;

                for (int i = 0; i < nList.getLength(); i++) {
                    if (newlyCollected >= targetCount) break;

                    Element element = (Element) nList.item(i);
                    String mt20id = getTagValue("mt20id", element);
                    String rawPrfState = getTagValue("prfstate", element);

                    if (mt20id == null || mt20id.isBlank()) continue;

                    if (targetStateCode.equals(rawPrfState)) {
                        if (performanceRepository.existsById(mt20id)) continue;

                        boolean saved = fetchAndSaveDetailWithRegionCheck(cleanBaseUrl, mt20id);
                        if (saved) {
                            newlyCollected++;
                            pageNewCount++;
                            System.out.println("   👉 [서울/경기 신규 저장] ID: " + mt20id + " (누적: " + newlyCollected + "/" + targetCount + ")");
                        }
                    }
                }
                cpage++;
            }
            System.out.println(">>> [수집 완료] 최종 적재량: " + newlyCollected + "개");
        } catch (Exception e) {
            System.err.println("수집 중 오류 발생: " + e.getMessage());
            throw new RuntimeException("KOPIS 수집 실패: " + e.getMessage(), e);
        }
    }

    private boolean fetchAndSaveDetailWithRegionCheck(String cleanBaseUrl, String mt20id) {
        try {
            URI detailUri = UriComponentsBuilder.fromUriString(cleanBaseUrl + "/pblprfr/" + mt20id)
                    .queryParam("service", apiKey)
                    .encode()
                    .build()
                    .toUri();

            String detailXml = restTemplate.getForObject(detailUri, String.class);
            if (detailXml == null || detailXml.isBlank()) return false;

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(detailXml)));
            doc.getDocumentElement().normalize();

            NodeList dbList = doc.getElementsByTagName("db");
            if (dbList.getLength() == 0) return false;

            Element detailEl = (Element) dbList.item(0);
            String fcltynm = getTagValue("fcltynm", detailEl);
            String mt10id = getTagValue("mt10id", detailEl);
            String area = getTagValue("area", detailEl);

            // 서울·경기권 필터링
            boolean isSeoulGyeonggi = (area != null && (area.contains("서울") || area.contains("경기")));
            if (!isSeoulGyeonggi) {
                return false;
            }

            // Venue 저장 또는 조회
            Venue venue;
            if (mt10id != null && !mt10id.isBlank()) {
                String finalMt10id = mt10id;
                venue = venueRepository.findById(finalMt10id).orElseGet(() -> {
                    Venue newVenue = Venue.builder()
                            .venueId(Long.valueOf(finalMt10id))
                            .fcltynm(fcltynm != null && !fcltynm.isBlank() ? fcltynm : "미정공연장")
                            .area(area)
                            .build();
                    return venueRepository.save(newVenue);
                });
            } else {
                venue = venueRepository.findById("DEFAULT_VENUE").orElseGet(() -> {
                    Venue defaultVenue = Venue.builder()
                            .venueId(Long.valueOf("DEFAULT_VENUE"))
                            .fcltynm("기본 공연장")
                            .area("서울")
                            .build();
                    return venueRepository.save(defaultVenue);
                });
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

            String convertedState;
            if ("02".equals(rawPrfState)) {
                convertedState = "공연중";
            } else if ("03".equals(rawPrfState)) {
                convertedState = "공연완료";
            } else {
                convertedState = "공연예정";
            }

            LocalDate startDate = parseDate(prfpdfrom);
            LocalDate endDate = parseDate(prfpdto);

            Performance performance = Performance.builder()
                    .performanceId(mt20id)
                    .prfnm(prfnm)
                    .venue(venue)
                    .prfpdfrom(startDate)
                    .prfpdto(endDate)
                    .genrenm(genrenm)
                    .prfState(convertedState)
                    .prfcast(prfcast)
                    .prfcrew(prfcrew)
                    .prfruntime(prfruntime)
                    .prfage(prfage)
                    .entrpsnmP(entrpsnmP)
                    .pcseguidance(pcseguidance)
                    .dtguidance(dtguidance)
                    .build();

            performanceRepository.save(performance);

            // 포스터 이미지 저장
            if (posterUrl != null && !posterUrl.isBlank()) {
                PerformanceImage image = PerformanceImage.builder()
                        .performanceId(mt20id)
                        .imageType("POSTER")
                        .imageUrl(posterUrl)
                        .displayOrder(1)
                        .build();
                performanceImageRepository.save(image);
            }

            // 기본 스케줄(회차) 저장
            if (startDate != null && venue != null) {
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
            System.err.println("상세 저장 실패 (mt20id: " + mt20id + "): " + e.getMessage());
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
            fetchAndSaveByStateOnly("02", 150);
        } catch (Exception e) {
            System.err.println("스케줄러 오류: " + e.getMessage());
        }
    }
}