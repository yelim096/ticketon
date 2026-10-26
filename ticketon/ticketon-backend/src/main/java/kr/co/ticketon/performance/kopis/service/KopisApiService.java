package kr.co.ticketon.performance.kopis.service;

import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.performance.entity.PerformanceImage;
import kr.co.ticketon.performance.repository.PerformanceImageRepository;
import kr.co.ticketon.performance.repository.PerformanceRepository;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import kr.co.ticketon.schedule.repository.ScheduleRepository;
import kr.co.ticketon.venue.entity.Venue;
import kr.co.ticketon.venue.entity.VenuePlace;
import kr.co.ticketon.venue.repository.VenuePlaceRepository;
import kr.co.ticketon.venue.repository.VenueRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.time.ZoneId;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class KopisApiService {

    @Value("${app.kopis.api.key}")
    private String apiKey;

    @Value("${app.kopis.api.base-url}")
    private String baseUrl;

    private final PerformanceRepository performanceRepository;
    private final VenueRepository venueRepository;
    private final VenuePlaceRepository venuePlaceRepository;
    private final PerformanceImageRepository performanceImageRepository;
    private final ScheduleRepository scheduleRepository;
    private final JdbcTemplate jdbcTemplate;

    private final RestTemplate restTemplate = new RestTemplate();

    private static final String TARGET_MT10ID = "FC000001";
    private static final String TARGET_AREA = "서울";
    private static final List<String> TARGET_STATES = List.of("01", "02");

    /*
     * KOPIS 공연 상태 코드
     * 01: 공연 예정
     * 02: 공연 중
     * 03: 공연 완료
     */
    private static final String STATE_SCHEDULED = "01";
    private static final String STATE_RUNNING = "02";

    private static final Set<String> ALLOWED_STATE_CODES = Set.of(
            STATE_SCHEDULED,
            STATE_RUNNING
    );

    /*
     * DB 저장용 한글 공연 상태명
     */
    private static final String STATE_NAME_SCHEDULED = "공연예정";
    private static final String STATE_NAME_RUNNING = "공연중";

    /*
     * FC000001에 속한 세부 공연장 코드
     */
    private static final List<String> TARGET_PLACE_CODES = List.of(
            "FC000001-01",
            "FC000001-02",
            "FC000001-03",
            "FC000001-04",
            "FC000001-05",
            "FC000001-06",
            "FC000001-07",
            "FC000001-08",
            "FC000001-09",
            "FC000001-10",
            "FC000001-11"
    );

    private static final int ROWS = 100;
    private static final int MAX_RETRY_PER_RUN = 50;

    private static final DateTimeFormatter API_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final DateTimeFormatter PERFORMANCE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy.MM.dd");

    /*
     * 적재 실행 통계
     */
    private static class RunStats {

        int listRequests;
        int listRecords;
        int detailRequests;

        int detailSuccess;
        int detailFailures;
        int filteredPerformances;
        int filteredByState;
        int filteredByVenue;

        int performanceInserted;
        int performanceUpdated;
        int posterSaved;

        int venueSaved;
        int venuePlaceSaved;

        int retryAttempted;
        int retrySuccess;

        int unexpectedErrors;

        void print() {
            System.out.println();
            System.out.println("==================================================");
            System.out.println("              KOPIS 적재 최종 통계");
            System.out.println("==================================================");
            System.out.println("대상 시설 ID             : " + TARGET_MT10ID);
            System.out.println("허용 상태 코드           : " + ALLOWED_STATE_CODES);
            System.out.println("대상 세부 공연장 코드 수 : " + TARGET_PLACE_CODES.size());
            System.out.println("공연 목록 API 요청       : " + listRequests);
            System.out.println("공연 목록 응답 레코드    : " + listRecords);
            System.out.println("공연 상세 API 요청       : " + detailRequests);
            System.out.println("상세 처리 성공           : " + detailSuccess);
            System.out.println("상태로 제외              : " + filteredByState);
            System.out.println("시설로 제외              : " + filteredByVenue);
            System.out.println("전체 필터링 제외         : " + filteredPerformances);
            System.out.println("상세 처리 실패           : " + detailFailures);
            System.out.println("공연 신규 등록           : " + performanceInserted);
            System.out.println("공연 기존 데이터 갱신    : " + performanceUpdated);
            System.out.println("포스터 저장/갱신         : " + posterSaved);
            System.out.println("시설 저장/갱신           : " + venueSaved);
            System.out.println("세부 공연장 저장/갱신    : " + venuePlaceSaved);
            System.out.println("실패 공연 재시도         : " + retryAttempted);
            System.out.println("실패 공연 재시도 성공    : " + retrySuccess);
            System.out.println("예상하지 못한 오류       : " + unexpectedErrors);
            System.out.println("==================================================");
            System.out.println();
        }
    }

    private enum DetailResult {
        SUCCESS,
        FILTERED,
        FILTERED_BY_STATE,
        FILTERED_BY_VENUE,
        FAILED
    }

    /*
     * 로그에 API 키가 노출되지 않도록 마스킹
     */
    private String safeUrl(URI uri) {

        if (uri == null) {
            return "(URL 없음)";
        }

        return uri.toString()
                .replaceAll("(?i)(service=)[^&]*", "$1****");
    }

    /*
     * 단계별 로그와 전체 스택 트레이스
     */
    private void logException(
            String stage,
            String id,
            Exception e
    ) {

        System.err.println();
        System.err.println("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
        System.err.println("[오류 발생]");
        System.err.println("단계      : " + stage);
        System.err.println("대상 ID   : " + id);
        System.err.println("발생 시각 : " + LocalDateTime.now());
        System.err.println("예외 종류 : " + e.getClass().getName());
        System.err.println("오류 내용 : " + e.getMessage());

        e.printStackTrace(System.err);

        System.err.println("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
        System.err.println();
    }

    /*
     * HTTP 오류 상태와 응답 본문 출력
     */
    private void logHttpError(
            String stage,
            String id,
            RestClientResponseException e
    ) {

        System.err.println();
        System.err.println("!!!!!!!!!!!!!!!! HTTP 오류 !!!!!!!!!!!!!!!!");
        System.err.println("단계       : " + stage);
        System.err.println("대상 ID    : " + id);
        System.err.println("HTTP 상태 : " + e.getStatusCode());
        System.err.println("응답 본문 : " + e.getResponseBodyAsString());
        System.err.println("오류 메시지: " + e.getMessage());
        System.err.println("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
        System.err.println();
    }

    /*
     * 기본 URL 정리
     */
    private String getCleanBaseUrl() {

        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException(
                    "app.kopis.api.base-url 설정이 비어 있습니다."
            );
        }

        String clean = baseUrl.trim().replaceAll("/+$", "");

        clean = clean.replaceFirst(
                "(?i)^(https?://)www\\.(kopis\\.or\\.kr)",
                "$1$2"
        );

        if (clean.startsWith("http://kopis.or.kr")) {
            clean = clean.replaceFirst("(?i)^http://", "https://");
        }

        return clean;
    }

    /*
     * API URI 생성
     */
    private URI buildUri(
            String endpoint,
            Map<String, String> params
    ) {

        UriComponentsBuilder builder =
                UriComponentsBuilder.fromUriString(
                        getCleanBaseUrl() + endpoint
                );

        System.out.println("KOPIS API KEY 설정 여부: "
                + (apiKey != null && !apiKey.isBlank()));

        System.out.println("KOPIS API KEY 길이: "
                + (apiKey == null ? 0 : apiKey.length()));

        System.out.println("KOPIS BASE URL: " + baseUrl);

        builder.queryParam("service", apiKey);

        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.queryParam(entry.getKey(), entry.getValue());
        }

        return builder.build().encode().toUri();
    }

    /*
     * API 응답을 byte[]로 받아 UTF-8로 디코딩한다.
     */
    private String requestXml(
            URI uri,
            String stage,
            String id
    ) {

        System.out.println();
        System.out.println("========== [HTTP 요청 시작] ==========");
        System.out.println("[단계] " + stage);
        System.out.println("[대상 ID] " + id);
        System.out.println("[요청 URL] " + safeUrl(uri));

        try {

            ResponseEntity<byte[]> responseEntity =
                    restTemplate.getForEntity(uri, byte[].class);

            byte[] responseBytes = responseEntity.getBody();

            System.out.println("========== [HTTP 응답 수신] ==========");
            System.out.println("[단계] " + stage);
            System.out.println("[HTTP 상태] " + responseEntity.getStatusCode());
            System.out.println(
                    "[Content-Type] "
                            + responseEntity.getHeaders().getContentType()
            );
            System.out.println(
                    "[Content-Length 헤더] "
                            + responseEntity.getHeaders().getContentLength()
            );

            if (responseBytes == null || responseBytes.length == 0) {
                System.err.println("[응답 오류] 응답 바이트가 비어 있습니다.");
                return null;
            }

            System.out.println("[실제 응답 바이트 수] " + responseBytes.length);

            String xml = new String(
                    responseBytes,
                    StandardCharsets.UTF_8
            );

            System.out.println("[UTF-8 디코딩 문자 수] " + xml.length());

            System.out.println("========== [UTF-8 디코딩 결과 앞부분] ==========");
            System.out.println(
                    xml.substring(0, Math.min(xml.length(), 1000))
            );
            System.out.println("========== [디코딩 결과 끝] ==========");

            if (xml.contains("�")) {
                System.err.println(
                        "[인코딩 경고] UTF-8 디코딩 결과에 대체 문자(�)가 있습니다."
                );
            }

            if (xml.contains("ë") || xml.contains("ì")) {
                System.err.println(
                        "[인코딩 경고] 한글이 잘못 디코딩된 흔적이 있는지 확인하세요."
                );
            }

            return xml;

        } catch (RestClientResponseException e) {
            logHttpError(stage, id, e);
            throw e;
        } catch (Exception e) {
            logException(stage, id, e);
            throw e;
        }
    }

    /*
     * XML 문자열을 Document로 변환
     */
    private Document parseXml(String xml) throws Exception {

        if (xml == null || xml.isBlank()) {
            throw new IllegalArgumentException(
                    "XML 파싱 대상 문자열이 비어 있습니다."
            );
        }

        System.out.println("[XML 파싱 시작] 문자 수: " + xml.length());

        DocumentBuilderFactory factory =
                DocumentBuilderFactory.newInstance();

        factory.setFeature(
                "http://apache.org/xml/features/disallow-doctype-decl",
                true
        );

        factory.setFeature(
                "http://xml.org/sax/features/external-general-entities",
                false
        );

        factory.setFeature(
                "http://xml.org/sax/features/external-parameter-entities",
                false
        );

        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);

        DocumentBuilder builder = factory.newDocumentBuilder();

        Document document = builder.parse(
                new InputSource(new StringReader(xml))
        );

        document.getDocumentElement().normalize();

        System.out.println(
                "[XML 파싱 성공] 루트 태그: "
                        + document.getDocumentElement().getTagName()
        );

        return document;
    }

    /*
     * XML 태그 값 가져오기
     */
    private String getTagValue(
            String tag,
            Element element
    ) {

        if (element == null) {
            return "";
        }

        NodeList nodeList = element.getElementsByTagName(tag);

        if (nodeList.getLength() == 0
                || nodeList.item(0) == null) {
            return "";
        }

        return nodeList.item(0).getTextContent().trim();
    }

    /*
     * XML 요소의 직접 하위 태그 이름과 값을 출력
     */
    private void logElementTags(
            String stage,
            Element element
    ) {

        if (element == null) {
            System.out.println("[" + stage + "] 출력할 요소가 없습니다.");
            return;
        }

        System.out.println("========== [" + stage + "] 태그 목록 ==========");

        NodeList children = element.getChildNodes();

        for (int i = 0; i < children.getLength(); i++) {

            if (children.item(i) instanceof Element child) {
                String value = child.getTextContent().trim();

                if (value.length() > 200) {
                    value = value.substring(0, 200) + "...";
                }

                System.out.println(
                        "<" + child.getTagName() + ">"
                                + value
                                + "</" + child.getTagName() + ">"
                );
            }
        }

        System.out.println("========== [태그 목록 끝] ==========");
    }

    /*
     * 공연 날짜 변환
     */
    private LocalDate parseDate(String dateStr) {

        if (dateStr == null || dateStr.isBlank()) {
            System.out.println("[날짜 변환 생략] 날짜가 비어 있습니다.");
            return null;
        }

        String value = dateStr.trim();

        try {

            if (value.matches("\\d{4}\\.\\d{2}\\.\\d{2}")) {
                LocalDate parsed = LocalDate.parse(
                        value,
                        PERFORMANCE_DATE_FORMAT
                );

                System.out.println(
                        "[날짜 변환 성공] " + value + " -> " + parsed
                );

                return parsed;
            }

            if (value.matches("\\d{8}")) {
                LocalDate parsed = LocalDate.parse(
                        value,
                        API_DATE_FORMAT
                );

                System.out.println(
                        "[날짜 변환 성공] " + value + " -> " + parsed
                );

                return parsed;
            }

            System.err.println(
                    "[날짜 변환 실패] 지원하지 않는 형식: " + value
            );

        } catch (Exception e) {
            logException("날짜 변환", value, e);
        }

        return null;
    }

    /*
     * KOPIS 원본 상태를 내부 상태 코드로 정규화
     *
     * 이 메서드는 상태 필터링을 위해 코드값을 반환한다.
     * DB에 저장할 때는 convertPerformanceStateName()을 사용한다.
     */
    private String convertPerformanceState(String apiState) {

        if (apiState == null || apiState.isBlank()) {
            System.out.println("[상태 변환 실패] 상태 값이 비어 있습니다.");
            return "";
        }

        String state = apiState.trim();

        System.out.println("[상태 변환 시작] 원본 상태: " + state);

        if ("01".equals(state)
                || "02".equals(state)
                || "03".equals(state)) {

            System.out.println("[상태 변환 결과] " + state);
            return state;
        }

        if (state.contains("공연예정")) {
            System.out.println("[상태 변환 결과] 01 - 공연 예정");
            return STATE_SCHEDULED;
        }

        if (state.contains("공연중")) {
            System.out.println("[상태 변환 결과] 02 - 공연 중");
            return STATE_RUNNING;
        }

        if (state.contains("공연완료")) {
            System.out.println("[상태 변환 결과] 03 - 공연 완료");
            return "03";
        }

        System.out.println("[상태 변환 실패] 매핑되지 않은 상태: " + state);

        return "";
    }

    /*
     * 내부 상태 코드를 DB 저장용 한글 상태명으로 변환
     */
    private String convertPerformanceStateName(String stateCode) {

        if (STATE_SCHEDULED.equals(stateCode)) {
            return STATE_NAME_SCHEDULED;
        }

        if (STATE_RUNNING.equals(stateCode)) {
            return STATE_NAME_RUNNING;
        }

        return "";
    }

    /*
     * API 요청 사이에 잠시 대기
     */
    private void sleepBetweenRequests() {

        try {
            Thread.sleep(300);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "API 요청 대기 중 인터럽트가 발생했습니다.",
                    e
            );
        }
    }

    /*
     * 메인 적재 실행
     */
    public int fetchAndSaveArtsCenterPerformances() {

        RunStats stats = new RunStats();

        System.out.println();
        System.out.println("==================================================");
        System.out.println("           KOPIS 공연 데이터 적재 시작");
        System.out.println("시작 시각       : " + LocalDateTime.now());
        System.out.println("대상 시설       : " + TARGET_MT10ID);
        System.out.println("대상 공연장 코드: " + TARGET_PLACE_CODES);
        System.out.println("허용 상태 코드  : " + ALLOWED_STATE_CODES);
        System.out.println("==================================================");

        String cleanBaseUrl = getCleanBaseUrl();

        Map<String, String> targetVenues = new LinkedHashMap<>();

        try {

            System.out.println();
            System.out.println("[1단계] 대상 공연시설 조회 및 저장 시작");

            targetVenues = fetchTargetVenues(cleanBaseUrl);

            if (!targetVenues.containsKey(TARGET_MT10ID)) {

                System.err.println(
                        "[중단] 대상 시설 " + TARGET_MT10ID
                                + " 정보를 가져오지 못했습니다."
                );

                return 0;
            }

            stats.venueSaved++;

            System.out.println(
                    "[시설 확인 완료] " + targetVenues
            );

            System.out.println();
            System.out.println("[2단계] 세부 공연장 조회 및 저장 시작");

            stats.venuePlaceSaved =
                    fetchAndSaveAllVenuePlaces(cleanBaseUrl);

            System.out.println(
                    "[세부 공연장 처리 완료] 처리 건수: "
                            + stats.venuePlaceSaved
            );

        } catch (Exception e) {

            stats.unexpectedErrors++;

            logException("공연시설 준비", TARGET_MT10ID, e);

            stats.print();

            return 0;
        }

        System.out.println();
        System.out.println("[3단계] 실패 이력 재시도 시작");

        retryFailedDetails(cleanBaseUrl, targetVenues, stats);

        ZoneId zoneId = ZoneId.of("Asia/Seoul");
        LocalDate today = LocalDate.now(zoneId);

        LocalDate startDate = today;
        LocalDate endDate = today.plusYears(1);

        System.out.println();
        System.out.println("========== [조회 날짜 계산 확인] ==========");
        System.out.println("한국 기준 현재 날짜: " + today);
        System.out.println("조회 시작일        : " + startDate);
        System.out.println("조회 종료일        : " + endDate);
        System.out.println("조회 시작일 문자열 : " + startDate.format(API_DATE_FORMAT));
        System.out.println("조회 종료일 문자열 : " + endDate.format(API_DATE_FORMAT));
        System.out.println("==========================================");

        LocalDate chunkStart = startDate;

        Set<String> processedIds = new HashSet<>();

        while (!chunkStart.isAfter(endDate)) {

            LocalDate chunkEnd = chunkStart.plusDays(30);

            if (chunkEnd.isAfter(endDate)) {
                chunkEnd = endDate;
            }

            String stdate = chunkStart.format(API_DATE_FORMAT);
            String eddate = chunkEnd.format(API_DATE_FORMAT);

            System.out.println();
            System.out.println("----------------------------------------------");
            System.out.println("[기간 조회]");
            System.out.println("시작일: " + stdate);
            System.out.println("종료일: " + eddate);
            System.out.println("----------------------------------------------");

            for (String placeCode : TARGET_PLACE_CODES) {
                for (String stateCode : List.of("01", "02")) {
                    fetchListForPlaceAndDate(
                            cleanBaseUrl,
                            placeCode,
                            stdate,
                            eddate,
                            stateCode,
                            targetVenues,
                            processedIds,
                            stats
                    );
                }
            }

            chunkStart = chunkEnd.plusDays(1);
        }

        System.out.println();
        System.out.println("[5단계] 일반 적재 완료");
        System.out.println("실패 건은 kopis_ingest_failure 테이블을 확인하세요.");

        stats.print();

        System.out.println("종료 시각: " + LocalDateTime.now());

        return stats.detailSuccess;
    }

    /*
     * 대상 시설 조회 및 저장
     */
    private Map<String, String> fetchTargetVenues(
            String base
    ) throws Exception {

        Map<String, String> targetVenues = new LinkedHashMap<>();

        String endpoint = "/prfplc/" + TARGET_MT10ID;

        System.out.println("KOPIS API KEY 설정 여부: "
                + (apiKey != null && !apiKey.isBlank()));

        System.out.println("KOPIS API KEY 길이: "
                + (apiKey == null ? 0 : apiKey.length()));

        System.out.println("KOPIS BASE URL: " + baseUrl);

        URI uri = UriComponentsBuilder
                .fromUriString(base + endpoint)
                .queryParam("service", apiKey)
                .build()
                .encode()
                .toUri();

        String response = requestXml(
                uri,
                "공연시설 조회",
                TARGET_MT10ID
        );

        if (response == null || response.isBlank()) {
            throw new IllegalStateException(
                    "시설 API 응답이 비어 있습니다."
            );
        }

        Document document = parseXml(response);

        NodeList nodes = document.getElementsByTagName("db");

        if (nodes.getLength() == 0) {
            nodes = document.getElementsByTagName("prfplc");
        }

        Element facility = null;

        if (nodes.getLength() > 0
                && nodes.item(0) instanceof Element) {
            facility = (Element) nodes.item(0);
        }

        if (facility == null) {

            Element root = document.getDocumentElement();

            if (root != null
                    && TARGET_MT10ID.equals(getTagValue("mt10id", root))) {
                facility = root;
            }
        }

        if (facility == null) {
            throw new IllegalStateException(
                    "시설 응답에서 시설 정보를 찾지 못했습니다. 응답 앞부분: "
                            + response.substring(
                            0, Math.min(300, response.length())
                    )
            );
        }

        logElementTags("시설 API 태그", facility);

        String mt10id = getTagValue("mt10id", facility);
        String fcltynm = getTagValue("fcltynm", facility);
        String area = resolveArea(
                getTagValue("sidonm", facility),
                getTagValue("area", facility),
                getTagValue("adres", facility)
        );

        System.out.println("[시설 파싱 결과]");
        System.out.println("mt10id  : " + mt10id);
        System.out.println("fcltynm : " + fcltynm);
        System.out.println("area    : " + area);

        if (!TARGET_MT10ID.equals(mt10id)) {
            throw new IllegalStateException(
                    "조회된 시설 ID가 대상과 다릅니다. 응답 ID: " + mt10id
            );
        }

        if (fcltynm.isBlank()) {
            throw new IllegalStateException(
                    "시설명 fcltynm이 비어 있습니다."
            );
        }

        saveOrUpdateVenue(mt10id, fcltynm, area);

        targetVenues.put(mt10id, area);

        System.out.println("[시설 조회 완료] " + targetVenues);

        return targetVenues;
    }

    /*
     * KOPIS 응답의 지역 정보를 정규화
     */
    private String resolveArea(String sidoName, String areaName, String address) {

        String candidate = firstNonBlank(sidoName, areaName, address);

        if (candidate.isBlank()) {
            System.err.println("[지역 확인 불가] KOPIS 응답에 시도/지역/주소가 없습니다.");
            return "";
        }

        String value = candidate.replaceAll("\\s+", " ").trim();

        if (value.startsWith("서울")) return "서울";
        if (value.startsWith("부산")) return "부산";
        if (value.startsWith("대구")) return "대구";
        if (value.startsWith("인천")) return "인천";
        if (value.startsWith("광주")) return "광주";
        if (value.startsWith("대전")) return "대전";
        if (value.startsWith("울산")) return "울산";
        if (value.startsWith("세종")) return "세종";
        if (value.startsWith("경기")) return "경기";
        if (value.startsWith("강원")) return "강원";
        if (value.startsWith("충청북") || value.startsWith("충북")) return "충북";
        if (value.startsWith("충청남") || value.startsWith("충남")) return "충남";
        if (value.startsWith("전라북") || value.startsWith("전북")) return "전북";
        if (value.startsWith("전라남") || value.startsWith("전남")) return "전남";
        if (value.startsWith("경상북") || value.startsWith("경북")) return "경북";
        if (value.startsWith("경상남") || value.startsWith("경남")) return "경남";
        if (value.startsWith("제주")) return "제주";

        System.err.println("[지역 정규화 확인 필요] 원본 값: " + candidate);

        return value;
    }

    private String firstNonBlank(String... values) {

        for (String value : values) {
            if (value != null && !value.isBlank()) return value.trim();
        }

        return "";
    }

    /*
     * 시설 신규 등록 또는 갱신
     */
    public void saveOrUpdateVenue(
            String mt10id,
            String fcltynm,
            String area
    ) {

        System.out.println(
                "[DB 시설 저장 시작] ID=" + mt10id
                        + ", 이름=" + fcltynm
                        + ", 지역=" + area
        );

        Venue venue = venueRepository.findById(mt10id)
                .orElse(null);

        if (area == null || area.isBlank()) {

            if (venue != null
                    && venue.getArea() != null
                    && !venue.getArea().isBlank()) {

                area = venue.getArea();

                System.err.println(
                        "[지역 보정 생략] API 지역 값이 없어 기존 지역을 유지합니다: "
                                + area
                );

            } else {

                throw new IllegalStateException(
                        "시설 지역을 확인할 수 없어 잘못된 지역으로 저장하지 않습니다. mt10id="
                                + mt10id
                );
            }
        }

        if (venue == null) {

            System.out.println("[DB 시설 작업] INSERT");

            venue = Venue.builder()
                    .venueId(mt10id)
                    .fcltynm(fcltynm)
                    .area(area)
                    .build();

            venueRepository.saveAndFlush(venue);

            System.out.println("[DB 시설 INSERT 완료] " + mt10id);

        } else {

            System.out.println("[DB 시설 작업] UPDATE");

            venue.updateVenue(fcltynm, area);

            venueRepository.saveAndFlush(venue);

            System.out.println("[DB 시설 UPDATE 완료] " + mt10id);
        }
    }

    /*
     * 대상 시설의 세부 공연장 목록 조회 및 저장
     */
    private int fetchAndSaveAllVenuePlaces(String base) throws Exception {

        String endpoint = "/prfplc/" + TARGET_MT10ID;

        URI uri = UriComponentsBuilder
                .fromUriString(base + endpoint)
                .queryParam("service", apiKey)
                .build()
                .encode()
                .toUri();

        String response = requestXml(
                uri,
                "세부 공연장 조회",
                TARGET_MT10ID
        );

        if (response == null || response.isBlank()) {
            throw new IllegalStateException(
                    "세부 공연장 API 응답이 비어 있습니다."
            );
        }

        Document document = parseXml(response);

        NodeList nodes = document.getElementsByTagName("mt13");

        System.out.println(
                "[세부 공연장 응답] mt13 레코드 수: " + nodes.getLength()
        );

        int saved = 0;
        Set<String> processedCodes = new HashSet<>();

        for (int i = 0; i < nodes.getLength(); i++) {

            if (!(nodes.item(i) instanceof Element element)) {
                continue;
            }

            String mt13id = getTagValue("mt13id", element).trim();
            String prfplcnm = getTagValue("prfplcnm", element).trim();

            System.out.println(
                    "[세부 공연장 확인] "
                            + mt13id + " / " + prfplcnm
            );

            if (mt13id.isBlank() || prfplcnm.isBlank()) {
                continue;
            }

            if (!TARGET_PLACE_CODES.contains(mt13id)) {
                System.out.println(
                        "[세부 공연장 제외] 허용 목록 외 코드: " + mt13id
                );
                continue;
            }

            if (!processedCodes.add(mt13id)) {
                continue;
            }

            saveOrUpdateVenuePlace(
                    mt13id,
                    TARGET_MT10ID,
                    prfplcnm
            );

            saved++;

            System.out.println(
                    "[세부 공연장 저장 완료] "
                            + mt13id + " / " + prfplcnm
            );
        }

        System.out.println(
                "[세부 공연장 저장 종료] 처리 건수: " + saved
        );

        return saved;
    }

    /*
     * 세부 공연장 신규 등록 또는 갱신
     */
    public void saveOrUpdateVenuePlace(
            String mt13id,
            String mt10id,
            String prfplcnm
    ) {

        System.out.println(
                "[DB 세부 공연장 저장 시작] "
                        + mt13id + " / " + prfplcnm
        );

        Venue venue = venueRepository.findById(mt10id)
                .orElse(null);

        if (venue == null) {
            throw new IllegalStateException(
                    "세부 공연장에 연결할 시설이 없습니다: " + mt10id
            );
        }

        VenuePlace place = venuePlaceRepository.findById(mt13id)
                .orElse(null);

        if (place == null) {

            System.out.println("[DB 세부 공연장 작업] INSERT");

            place = VenuePlace.builder()
                    .mt13id(mt13id)
                    .venue(venue)
                    .prfplcnm(prfplcnm)
                    .build();

            venuePlaceRepository.saveAndFlush(place);

            System.out.println(
                    "[DB 세부 공연장 INSERT 완료] " + mt13id
            );

        } else {

            System.out.println("[DB 세부 공연장 작업] UPDATE");

            place.updateVenuePlace(venue, prfplcnm);

            venuePlaceRepository.saveAndFlush(place);

            System.out.println(
                    "[DB 세부 공연장 UPDATE 완료] " + mt13id
            );
        }
    }

    /*
     * 공연장 코드와 기간에 맞는 공연 목록 조회
     */
    private void fetchListForPlaceAndDate(
            String base,
            String placeCode,
            String stdate,
            String eddate,
            String stateCode,
            Map<String, String> targetVenues,
            Set<String> processedIds,
            RunStats stats
    ) {

        int page = 1;

        while (true) {

            Map<String, String> params = new LinkedHashMap<>();

            params.put("stdate", stdate);
            params.put("eddate", eddate);
            params.put("cpage", String.valueOf(page));
            params.put("rows", String.valueOf(ROWS));
            params.put("prfplccd", placeCode);
            params.put("prfstate", stateCode);

            URI uri = buildUri("/pblprfr", params);

            System.out.println();
            System.out.println("========== [공연 목록 API 요청] ==========");
            System.out.println("공연장 코드: " + placeCode);
            System.out.println("조회 기간  : " + stdate + " ~ " + eddate);
            System.out.println("페이지      : " + page);
            System.out.println("요청 URL    : " + safeUrl(uri));

            String response;

            try {

                stats.listRequests++;

                response = requestXml(
                        uri,
                        "공연 목록 조회",
                        placeCode + " / page=" + page
                );

            } catch (RestClientResponseException e) {

                stats.unexpectedErrors++;

                logHttpError(
                        "공연 목록 조회",
                        placeCode + " / page=" + page,
                        e
                );

                break;

            } catch (Exception e) {

                stats.unexpectedErrors++;

                logException(
                        "공연 목록 조회",
                        placeCode + " / page=" + page,
                        e
                );

                break;
            }

            if (response == null || response.isBlank()) {

                System.err.println(
                        "[공연 목록 오류] 응답이 비어 있습니다."
                );

                break;
            }

            try {

                System.out.println(
                        "========== KOPIS 목록 XML 원문 =========="
                );

                System.out.println(
                        response.substring(
                                0,
                                Math.min(response.length(), 3000)
                        )
                );

                System.out.println(
                        "========== XML 원문 끝 =========="
                );

                Document document = parseXml(response);

                NodeList records =
                        document.getElementsByTagName("db");

                int recordCount = records.getLength();

                System.out.println(
                        "[공연 목록 파싱] 페이지=" + page
                                + ", 레코드 수=" + recordCount
                );

                stats.listRecords += recordCount;

                if (recordCount == 0) {
                    System.out.println(
                            "[페이지 종료] 조회 결과가 없습니다."
                    );
                    break;
                }

                for (int i = 0; i < recordCount; i++) {

                    if (!(records.item(i) instanceof Element)) {
                        continue;
                    }

                    Element item = (Element) records.item(i);

                    String mt20id = getTagValue("mt20id", item);
                    String prfnm = getTagValue("prfnm", item);
                    String prfplccd = getTagValue("prfplccd", item);
                    String mt10id = getTagValue("mt10id", item);
                    String fcltynm = getTagValue("fcltynm", item);
                    String prfstate = getTagValue("prfstate", item);

                    System.out.println();
                    System.out.println(
                            "========== [목록 레코드] "
                                    + (i + 1) + "/" + recordCount
                                    + " =========="
                    );
                    System.out.println("mt20id   : " + mt20id);
                    System.out.println("prfnm    : " + prfnm);
                    System.out.println("prfplccd : " + prfplccd);
                    System.out.println("mt10id   : " + mt10id);
                    System.out.println("fcltynm  : " + fcltynm);
                    System.out.println("prfstate : " + prfstate);

                    logElementTags("목록 XML 태그", item);

                    if (mt20id.isBlank()) {
                        System.err.println(
                                "[목록 제외] mt20id가 비어 있습니다."
                        );
                        continue;
                    }

                    if (!prfplccd.isBlank()
                            && !placeCode.equals(prfplccd)) {

                        System.out.println(
                                "[목록 제외] 공연장 코드 불일치"
                                        + " / 요청=" + placeCode
                                        + " / 응답=" + prfplccd
                        );

                        continue;
                    }

                    if (!processedIds.add(mt20id)) {

                        System.out.println(
                                "[중복 목록 제외] 이미 처리한 공연: "
                                        + mt20id
                        );

                        continue;
                    }

                    stats.detailRequests++;

                    DetailResult result = processDetail(
                            base,
                            mt20id,
                            placeCode,
                            targetVenues
                    );

                    switch (result) {
                        case SUCCESS -> stats.detailSuccess++;

                        case FILTERED -> stats.filteredPerformances++;

                        case FILTERED_BY_STATE -> {
                            stats.filteredPerformances++;
                            stats.filteredByState++;
                        }

                        case FILTERED_BY_VENUE -> {
                            stats.filteredPerformances++;
                            stats.filteredByVenue++;
                        }

                        case FAILED -> stats.detailFailures++;
                    }

                    sleepBetweenRequests();
                }

                if (recordCount < ROWS) {

                    System.out.println(
                            "[페이지 종료] 응답 건수 " + recordCount
                                    + "건 < " + ROWS + "건"
                    );

                    break;
                }

                page++;

            } catch (Exception e) {

                stats.unexpectedErrors++;

                logException(
                        "공연 목록 XML 파싱/처리",
                        placeCode + " / page=" + page,
                        e
                );

                break;
            }
        }
    }

    /*
     * 공연 상세 조회 및 저장
     */
    private DetailResult processDetail(
            String base,
            String mt20id,
            String requestedPlaceCode,
            Map<String, String> targetVenues
    ) {

        System.out.println();
        System.out.println("==================================================");
        System.out.println("[공연 상세 처리 시작] " + mt20id);
        System.out.println("[요청 공연장 코드] " + requestedPlaceCode);
        System.out.println("==================================================");

        System.out.println("KOPIS API KEY 설정 여부: "
                + (apiKey != null && !apiKey.isBlank()));

        System.out.println("KOPIS API KEY 길이: "
                + (apiKey == null ? 0 : apiKey.length()));

        System.out.println("KOPIS BASE URL: " + baseUrl);

        URI uri = UriComponentsBuilder
                .fromUriString(base + "/pblprfr/" + mt20id)
                .queryParam("service", apiKey)
                .build()
                .encode()
                .toUri();

        String response;

        try {

            response = requestXml(
                    uri,
                    "공연 상세 조회",
                    mt20id
            );

        } catch (RestClientResponseException e) {

            recordFailure(mt20id, e.getMessage());

            return DetailResult.FAILED;

        } catch (Exception e) {

            logException("공연 상세 조회", mt20id, e);

            recordFailure(mt20id, e.getMessage());

            return DetailResult.FAILED;
        }

        if (response == null || response.isBlank()) {

            String error = "공연 상세 API 응답이 비어 있습니다.";

            System.err.println(
                    "[상세 조회 실패] " + mt20id + " / " + error
            );

            recordFailure(mt20id, error);

            return DetailResult.FAILED;
        }

        try {

            Document document = parseXml(response);

            Element detail = document.getDocumentElement();

            NodeList dbNodes = document.getElementsByTagName("db");

            if (dbNodes.getLength() > 0
                    && dbNodes.item(0) instanceof Element) {
                detail = (Element) dbNodes.item(0);
            }

            logElementTags("공연 상세 XML 태그", detail);

            String actualMt20id = getTagValue("mt20id", detail);
            String prfnm = getTagValue("prfnm", detail);
            String mt10id = getTagValue("mt10id", detail);

            String prfpdfrom = getTagValue("prfpdfrom", detail);
            String prfpdto = getTagValue("prfpdto", detail);
            String genrenm = getTagValue("genrenm", detail);
            String prfstate = getTagValue("prfstate", detail);

            String prfcast = getTagValue("prfcast", detail);
            String prfcrew = getTagValue("prfcrew", detail);
            String prfruntime = getTagValue("prfruntime", detail);
            String prfage = getTagValue("prfage", detail);

            String entrpsnmP = getTagValue("entrpsnmP", detail);
            String pcseguidance = getTagValue("pcseguidance", detail);
            String dtguidance = getTagValue("dtguidance", detail);
            String posterUrl = getTagValue("poster", detail);

            String prfplccd = getTagValue("prfplccd", detail);
            String mt13id = getTagValue("mt13id", detail);
            String prfplc = getTagValue("prfplc", detail);
            String prfplcnm = getTagValue("prfplcnm", detail);

            String stateCode = convertPerformanceState(prfstate);

            System.out.println();
            System.out.println("========== [상세 파싱 결과] ==========");
            System.out.println("요청 mt20id  : " + mt20id);
            System.out.println("응답 mt20id  : " + actualMt20id);
            System.out.println("공연명       : " + prfnm);
            System.out.println("시설 ID      : " + mt10id);
            System.out.println("공연장 코드  : " + prfplccd);
            System.out.println("세부 시설 ID : " + mt13id);
            System.out.println("공연장       : " + prfplc);
            System.out.println("공연장 이름  : " + prfplcnm);
            System.out.println("시작일       : " + prfpdfrom);
            System.out.println("종료일       : " + prfpdto);
            System.out.println("장르         : " + genrenm);
            System.out.println("KOPIS 상태   : " + prfstate);
            System.out.println("내부 상태 코드: " + stateCode);
            System.out.println("출연진       : " + prfcast);
            System.out.println("제작진       : " + prfcrew);
            System.out.println("공연 시간    : " + prfruntime);
            System.out.println("관람 연령    : " + prfage);
            System.out.println("기획/제작    : " + entrpsnmP);
            System.out.println("가격 안내    : " + pcseguidance);
            System.out.println("공연 시간 안내: " + dtguidance);
            System.out.println("포스터 URL   : " + posterUrl);
            System.out.println("======================================");

            if (actualMt20id.isBlank()) {
                actualMt20id = mt20id;
            }

            if (!mt20id.equals(actualMt20id)) {

                String error = "요청 ID와 응답 ID가 다릅니다.";

                System.err.println(
                        "[상세 제외] " + error
                                + " 요청=" + mt20id
                                + ", 응답=" + actualMt20id
                );

                recordFailure(mt20id, error);

                return DetailResult.FAILED;
            }

            /*
             * 1. 시설 필터
             */
            if (!targetVenues.containsKey(mt10id)) {

                System.out.println("[시설 필터링 - 제외]");
                System.out.println("공연 ID: " + mt20id);
                System.out.println("공연명 : " + prfnm);
                System.out.println("응답 시설 ID: " + mt10id);
                System.out.println("허용 시설 ID: " + targetVenues.keySet());

                clearFailure(mt20id);

                return DetailResult.FILTERED_BY_VENUE;
            }

            /*
             * 2. 상태 필터
             * DB 저장용 한글 변환 전, 기존 코드로 필터링한다.
             */
            if (!ALLOWED_STATE_CODES.contains(stateCode)) {

                System.out.println();
                System.out.println("[공연 상태 필터링 - 제외]");
                System.out.println("공연 ID        : " + mt20id);
                System.out.println("공연명         : " + prfnm);
                System.out.println("KOPIS 원본 상태: " + prfstate);
                System.out.println("변환 상태 코드 : " + stateCode);
                System.out.println("허용 상태 코드 : " + ALLOWED_STATE_CODES);
                System.out.println("제외 사유      : 공연 예정/공연 중이 아님");

                clearFailure(mt20id);

                return DetailResult.FILTERED_BY_STATE;
            }

            /*
             * 상태 코드를 DB 저장용 한글 상태명으로 변환한다.
             */
            String stateName = convertPerformanceStateName(stateCode);

            if (stateName.isBlank()) {

                String error = "DB 저장용 공연 상태명 변환에 실패했습니다: " + stateCode;

                System.err.println("[공연 상태 변환 실패] " + error);

                recordFailure(mt20id, error);

                return DetailResult.FAILED;
            }

            System.out.println();
            System.out.println("[공연 상태 필터링 - 통과]");
            System.out.println("공연 ID       : " + mt20id);
            System.out.println("공연명        : " + prfnm);
            System.out.println("상태 코드     : " + stateCode);
            System.out.println("DB 저장 상태명: " + stateName);

            if (prfnm.isBlank()) {

                String error = "공연명 prfnm이 비어 있습니다.";

                System.err.println(
                        "[상세 저장 실패] " + mt20id + " / " + error
                );

                recordFailure(mt20id, error);

                return DetailResult.FAILED;
            }

            /*
             * 3. 세부 공연장 코드 검증
             */
            System.out.println();
            System.out.println("[세부 공연장 검증 시작]");
            System.out.println("공연 ID             : " + mt20id);
            System.out.println("목록 요청 공연장 코드: " + requestedPlaceCode);
            System.out.println("상세 응답 공연장 ID  : " + mt13id);

            if (mt13id == null || mt13id.isBlank()) {

                String error =
                        "상세 응답에 mt13id가 없어 실제 공연장을 확인할 수 없습니다.";

                System.err.println("[공연 저장 차단] " + error);
                System.err.println("공연 ID: " + mt20id);

                recordFailure(mt20id, error);

                return DetailResult.FAILED;
            }

            if (!TARGET_PLACE_CODES.contains(mt13id)) {

                System.out.println("[세부 공연장 검증 실패 - 저장 제외]");
                System.out.println("공연 ID       : " + mt20id);
                System.out.println("공연명        : " + prfnm);
                System.out.println("실제 공연장 ID: " + mt13id);
                System.out.println("허용 공연장 ID: " + TARGET_PLACE_CODES);

                clearFailure(mt20id);

                return DetailResult.FILTERED;
            }

            System.out.println("[세부 공연장 검증 통과]");
            System.out.println("공연 ID       : " + mt20id);
            System.out.println("실제 공연장 ID: " + mt13id);

            /*
             * 4. DB 시설 조회
             */
            System.out.println("[DB 시설 조회 시작] " + mt10id);

            Venue venue = venueRepository.findById(mt10id)
                    .orElse(null);

            if (venue == null) {

                String error =
                        "공연에 연결할 시설이 DB에 없습니다: " + mt10id;

                System.err.println(
                        "[상세 저장 실패] " + mt20id + " / " + error
                );

                recordFailure(mt20id, error);

                return DetailResult.FAILED;
            }

            System.out.println(
                    "[DB 시설 조회 성공] " + venue.getVenueId()
            );

            LocalDate startDate = parseDate(prfpdfrom);
            LocalDate endDate = parseDate(prfpdto);

            /*
             * 5. 공연 INSERT 또는 UPDATE
             * prfstate에는 stateCode가 아닌 stateName을 저장한다.
             */
            System.out.println();
            System.out.println("[DB 공연 저장 시작] " + mt20id);
            System.out.println("[DB 공연 조회 시작] " + actualMt20id);

            Performance existing = performanceRepository
                    .findById(actualMt20id)
                    .orElse(null);

            if (existing == null) {

                System.out.println("[DB 공연 작업] INSERT");

                Performance performance = Performance.builder()
                        .performanceId(actualMt20id)
                        .prfnm(prfnm)
                        .venue(venue)
                        .prfpdfrom(startDate)
                        .prfpdto(endDate)
                        .genrenm(genrenm)
                        .prfState(stateName)
                        .prfcast(prfcast)
                        .prfcrew(prfcrew)
                        .prfruntime(prfruntime)
                        .prfage(prfage)
                        .entrpsnmP(entrpsnmP)
                        .pcseguidance(pcseguidance)
                        .dtguidance(dtguidance)
                        .build();

                performanceRepository.saveAndFlush(performance);

                System.out.println(
                        "[DB 공연 INSERT 성공] " + actualMt20id
                );

            } else {

                System.out.println("[DB 공연 작업] UPDATE");

                existing.updatePerformance(
                        prfnm,
                        venue,
                        startDate,
                        endDate,
                        genrenm,
                        stateName,
                        prfcast,
                        prfcrew,
                        prfruntime,
                        prfage,
                        entrpsnmP,
                        pcseguidance,
                        dtguidance
                );

                performanceRepository.saveAndFlush(existing);

                System.out.println(
                        "[DB 공연 UPDATE 성공] " + actualMt20id
                );
            }

            /*
             * 6. 포스터 저장 또는 갱신
             */
            if (!posterUrl.isBlank()) {

                System.out.println();
                System.out.println("[DB 포스터 저장 시작] " + actualMt20id);
                System.out.println("[포스터 URL] " + posterUrl);

                List<PerformanceImage> images =
                        performanceImageRepository
                                .findByPerformanceId(actualMt20id);

                System.out.println(
                        "[기존 포스터 조회 결과] " + images.size() + "건"
                );

                PerformanceImage existingImage =
                        images.isEmpty() ? null : images.get(0);

                if (existingImage == null) {

                    System.out.println("[DB 포스터 작업] INSERT");

                    PerformanceImage image = PerformanceImage.builder()
                            .performanceId(actualMt20id)
                            .imageType("POSTER")
                            .imageUrl(posterUrl)
                            .displayOrder(1)
                            .build();

                    performanceImageRepository.saveAndFlush(image);

                    System.out.println(
                            "[DB 포스터 INSERT 성공] " + actualMt20id
                    );

                } else {

                    System.out.println("[DB 포스터 작업] UPDATE");

                    existingImage.updateImageUrl(posterUrl);

                    performanceImageRepository.saveAndFlush(
                            existingImage
                    );

                    System.out.println(
                            "[DB 포스터 UPDATE 성공] " + actualMt20id
                    );
                }

            } else {

                System.out.println(
                        "[포스터 저장 생략] URL이 없습니다: " + actualMt20id
                );
            }

            /*
             * 7. dtguidance의 요일별 실제 안내 시각을 날짜별 회차로 저장한다.
             */
            Performance savedPerformance = performanceRepository.findById(actualMt20id)
                    .orElse(null);

            if (savedPerformance != null && startDate != null && endDate != null) {
                saveSchedulesFromGuidance(
                        savedPerformance, venue, startDate, endDate, dtguidance, prfruntime
                );
            } else {
                System.out.println("[회차 저장 생략] 공연 날짜 또는 저장된 공연 정보가 없습니다.");
            }

            /*
             * 8. 실패 이력 삭제
             */
            clearFailure(actualMt20id);

            System.out.println();
            System.out.println("========== [공연 상세 처리 성공] ==========");
            System.out.println("공연 ID       : " + actualMt20id);
            System.out.println("공연명        : " + prfnm);
            System.out.println("상태 코드     : " + stateCode);
            System.out.println("DB 저장 상태명: " + stateName);
            System.out.println("시설 ID       : " + mt10id);
            System.out.println("============================================");

            return DetailResult.SUCCESS;

        } catch (Exception e) {

            logException("공연 상세 파싱/DB 저장", mt20id, e);

            recordFailure(mt20id, e.getMessage());

            return DetailResult.FAILED;
        }
    }

    /*
     * 기존 코드에서 호출하던 상세 조회 메서드와의 호환용
     */
    public boolean fetchAndSaveDetail(
            String cleanBaseUrl,
            String mt20id,
            String targetStateCode
    ) {

        Map<String, String> targetVenues = new LinkedHashMap<>();
        targetVenues.put(TARGET_MT10ID, TARGET_AREA);

        return processDetail(
                cleanBaseUrl,
                mt20id,
                "",
                targetVenues
        ) == DetailResult.SUCCESS;
    }

    /*
     * 기존 코드에서 Map까지 전달하던 메서드와의 호환용
     */
    public boolean fetchAndSaveDetail(
            String cleanBaseUrl,
            String mt20id,
            String targetStateCode,
            Map<String, String> targetVenues
    ) {

        return processDetail(
                cleanBaseUrl,
                mt20id,
                "",
                targetVenues
        ) == DetailResult.SUCCESS;
    }

    /*
     * dtguidance를 날짜별 회차로 저장
     */
    private int saveSchedulesFromGuidance(
            Performance performance,
            Venue venue,
            LocalDate startDate,
            LocalDate endDate,
            String dtguidance,
            String runtimeText
    ) {

        if (dtguidance == null || dtguidance.isBlank() || startDate.isAfter(endDate)) {
            System.out.println("[회차 저장 생략] 공연 기간 또는 dtguidance가 비어 있습니다.");
            return 0;
        }

        Integer runtimeMinutes = parseRuntimeMinutes(runtimeText);

        if (runtimeMinutes == null || runtimeMinutes <= 0) {
            System.out.println("[회차 저장 생략] 종료 시각 계산에 필요한 공연 시간 형식이 없습니다: " + runtimeText);
            return 0;
        }

        Map<DayOfWeek, List<LocalTime>> weeklyTimes = parseGuidanceTimes(dtguidance);

        if (weeklyTimes.isEmpty()) {
            System.out.println("[회차 저장 생략] 요일별 시각을 해석하지 못했습니다: " + dtguidance);
            return 0;
        }

        List<PerformanceSchedule> existingSchedules =
                scheduleRepository.findByPerformance_PerformanceIdAndStartAtBetween(
                        performance.getPerformanceId(),
                        startDate.atStartOfDay(),
                        endDate.plusDays(1).atStartOfDay().minusNanos(1)
                );

        Set<LocalDateTime> existingStarts = new HashSet<>();

        for (PerformanceSchedule item : existingSchedules) {
            existingStarts.add(item.getStartAt());
        }

        int saved = 0;

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {

            List<LocalTime> times = weeklyTimes.get(date.getDayOfWeek());

            if (times == null) continue;

            for (LocalTime time : times) {

                LocalDateTime startAt = date.atTime(time);

                if (existingStarts.contains(startAt)) continue;

                PerformanceSchedule schedule = PerformanceSchedule.builder()
                        .performance(performance)
                        .venue(venue)
                        .startAt(startAt)
                        .endAt(startAt.plusMinutes(runtimeMinutes))
                        .status("SCHEDULED")
                        .build();

                scheduleRepository.save(schedule);
                existingStarts.add(startAt);
                saved++;
            }
        }

        if (saved > 0) scheduleRepository.flush();

        System.out.println("[회차 저장 완료] 공연=" + performance.getPerformanceId()
                + ", 신규=" + saved + ", 기존 포함=" + existingStarts.size());

        return saved;
    }

    private Map<DayOfWeek, List<LocalTime>> parseGuidanceTimes(String guidance) {

        Map<DayOfWeek, List<LocalTime>> result = new HashMap<>();

        String normalized = guidance.replace('（', '(').replace('）', ')')
                .replace('，', ',').replace('：', ':')
                .replaceAll("\\s+", " ").trim();

        Matcher matcher = Pattern.compile("([^,;]+?)\\s*\\(([^()]*)\\)").matcher(normalized);

        while (matcher.find()) {

            Set<DayOfWeek> days = parseDays(matcher.group(1));
            List<LocalTime> times = parseTimes(matcher.group(2));

            if (days.isEmpty() || times.isEmpty()) continue;

            for (DayOfWeek day : days) {

                List<LocalTime> values = result.computeIfAbsent(day, key -> new ArrayList<>());

                for (LocalTime time : times) {
                    if (!values.contains(time)) values.add(time);
                }

                values.sort(Comparator.naturalOrder());
            }
        }

        return result;
    }

    private Set<DayOfWeek> parseDays(String text) {

        Set<DayOfWeek> days = new HashSet<>();

        Map<String, DayOfWeek> map = Map.of(
                "월", DayOfWeek.MONDAY, "화", DayOfWeek.TUESDAY,
                "수", DayOfWeek.WEDNESDAY, "목", DayOfWeek.THURSDAY,
                "금", DayOfWeek.FRIDAY, "토", DayOfWeek.SATURDAY,
                "일", DayOfWeek.SUNDAY
        );

        String compact = text.replaceAll("\\s+", "");

        if (compact.contains("매일")) {
            days.addAll(map.values());
            return days;
        }

        if (compact.contains("평일")) {
            days.addAll(List.of(
                    DayOfWeek.MONDAY,
                    DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY,
                    DayOfWeek.FRIDAY
            ));
            return days;
        }

        if (compact.contains("주말")) {
            days.add(DayOfWeek.SATURDAY);
            days.add(DayOfWeek.SUNDAY);
            return days;
        }

        Matcher range = Pattern.compile("([월화수목금토일])요일?~([월화수목금토일])요일?").matcher(compact);

        if (range.find()) {

            DayOfWeek from = map.get(range.group(1));
            DayOfWeek to = map.get(range.group(2));
            DayOfWeek current = from;

            while (true) {
                days.add(current);
                if (current == to) break;
                current = current.plus(1);
            }

            return days;
        }

        Matcher individual = Pattern.compile("([월화수목금토일])요일?").matcher(compact);

        while (individual.find()) {
            days.add(map.get(individual.group(1)));
        }

        return days;
    }

    private List<LocalTime> parseTimes(String text) {

        List<LocalTime> times = new ArrayList<>();

        Matcher matcher = Pattern.compile("(?<!\\d)(\\d{1,2}:\\d{2})(?!\\d)").matcher(text);

        while (matcher.find()) {

            try {

                LocalTime time = LocalTime.parse(matcher.group(1));

                if (!times.contains(time)) times.add(time);

            } catch (Exception ignored) {
                // 형식이 잘못된 시간은 저장하지 않는다.
            }
        }

        return times;
    }

    private Integer parseRuntimeMinutes(String runtimeText) {

        if (runtimeText == null || runtimeText.isBlank()) return null;

        int total = 0;

        Matcher hours = Pattern.compile("(\\d+)\\s*시간").matcher(runtimeText);
        Matcher minutes = Pattern.compile("(\\d+)\\s*분").matcher(runtimeText);

        if (hours.find()) total += Integer.parseInt(hours.group(1)) * 60;
        if (minutes.find()) total += Integer.parseInt(minutes.group(1));

        return total > 0 ? total : null;
    }

    /*
     * 실패 이력 저장
     */
    private void recordFailure(
            String mt20id,
            String errorMessage
    ) {

        try {

            String error = errorMessage == null
                    ? "원인을 확인할 수 없는 오류"
                    : errorMessage;

            if (error.length() > 60000) {
                error = error.substring(0, 60000);
            }

            String sql =
                    "INSERT INTO kopis_ingest_failure " +
                            "(mt20id, retry_count, last_error, " +
                            "last_failed_at, next_retry_at) " +
                            "VALUES (?, 1, ?, NOW(), DATE_ADD(NOW(), INTERVAL 10 MINUTE)) " +
                            "ON DUPLICATE KEY UPDATE " +
                            "retry_count = retry_count + 1, " +
                            "last_error = VALUES(last_error), " +
                            "last_failed_at = NOW(), " +
                            "next_retry_at = DATE_ADD(NOW(), INTERVAL 10 MINUTE)";

            jdbcTemplate.update(sql, mt20id, error);

            System.err.println(
                    "[실패 이력 저장 완료] mt20id=" + mt20id
            );

            System.err.println("[다음 재시도 예정] 약 10분 후");

        } catch (Exception e) {

            System.err.println(
                    "[실패 이력 DB 저장 실패] mt20id=" + mt20id
            );

            logException("실패 이력 저장", mt20id, e);
        }
    }

    /*
     * 성공적으로 처리됐거나 필터링된 공연의 실패 이력 삭제
     */
    private void clearFailure(String mt20id) {

        try {

            int deleted = jdbcTemplate.update(
                    "DELETE FROM kopis_ingest_failure WHERE mt20id = ?",
                    mt20id
            );

            if (deleted > 0) {
                System.out.println(
                        "[실패 이력 삭제 완료] " + mt20id
                );
            }

        } catch (Exception e) {

            logException("실패 이력 삭제", mt20id, e);
        }
    }

    /*
     * 재시도 시각이 도래한 실패 공연을 최대 50건 재처리
     */
    private void retryFailedDetails(
            String base,
            Map<String, String> targetVenues,
            RunStats stats
    ) {

        List<String> failedIds;

        try {

            String sql =
                    "SELECT mt20id " +
                            "FROM kopis_ingest_failure " +
                            "WHERE next_retry_at IS NULL " +
                            "   OR next_retry_at <= NOW() " +
                            "ORDER BY last_failed_at ASC " +
                            "LIMIT " + MAX_RETRY_PER_RUN;

            failedIds = jdbcTemplate.queryForList(
                    sql,
                    String.class
            );

        } catch (Exception e) {

            stats.unexpectedErrors++;

            logException(
                    "실패 공연 목록 조회",
                    "kopis_ingest_failure",
                    e
            );

            return;
        }

        System.out.println(
                "[실패 공연 재시도 대상 수] " + failedIds.size()
        );

        if (failedIds.isEmpty()) {
            System.out.println(
                    "[재시도 생략] 재시도할 실패 공연이 없습니다."
            );
            return;
        }

        for (String mt20id : failedIds) {

            System.out.println();
            System.out.println("[실패 공연 재시도] " + mt20id);

            stats.retryAttempted++;

            DetailResult result = processDetail(
                    base,
                    mt20id,
                    "",
                    targetVenues
            );

            if (result == DetailResult.SUCCESS) {

                stats.retrySuccess++;

                System.out.println("[재시도 성공] " + mt20id);

            } else if (result == DetailResult.FILTERED
                    || result == DetailResult.FILTERED_BY_STATE
                    || result == DetailResult.FILTERED_BY_VENUE) {

                System.out.println(
                        "[재시도 종료] 필터링 대상 공연: " + mt20id
                );

            } else {

                System.err.println("[재시도 실패] " + mt20id);
            }

            sleepBetweenRequests();
        }
    }

    /*
     * 기존 메서드 호환용
     */
    public void fetchAndSaveByStateOnly(
            String targetStateCode,
            int targetCount
    ) {

        System.out.println(
                "[호환 메서드 호출] fetchAndSaveByStateOnly"
        );

        System.out.println("[전달된 지역 코드] " + targetStateCode);
        System.out.println("[전달된 목표 건수] " + targetCount);

        fetchAndSaveArtsCenterPerformances();
    }

    /*
     * 매일 오전 3시 자동 적재
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void autoSyncPerformances() {

        System.out.println();
        System.out.println(
                "[스케줄러 실행] " + LocalDateTime.now()
        );

        fetchAndSaveArtsCenterPerformances();
    }

    /*
     * 기존 호출부 호환용
     */
    public void fetchAndScopeSync() {

        System.out.println(
                "[호환 메서드 호출] fetchAndScopeSync"
        );

        fetchAndSaveArtsCenterPerformances();
    }
}