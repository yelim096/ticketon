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
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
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
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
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
    private static final String STATE_SCHEDULED = "01";
    private static final String STATE_RUNNING = "02";
    private static final String STATE_NAME_SCHEDULED = "공연예정";
    private static final String STATE_NAME_RUNNING = "공연중";
    private static final String STATE_NAME_COMPLETED = "공연완료";
    private static final Set<String> ALLOWED_STATE_CODES = Set.of(STATE_SCHEDULED, STATE_RUNNING);
    private static final String TARGET_PLACE_CODE_PREFIX = TARGET_MT10ID + "-";

    private static final int ROWS = 100;
    private static final int MAX_RETRY_PER_RUN = 20;
    // 한 번의 동기화에서 INTRO 보완을 위한 추가 상세 조회 최대 건수
    private static final int MAX_INTRO_RECHECKS_PER_RUN = 10;
    private static final int MAX_PLACE_CODE_REPAIRS_PER_RUN = 20;
    private static final int MAX_FAILURE_RETRIES = 8;
    private static final long REQUEST_DELAY_MILLIS = 1000L;
    private static final DateTimeFormatter API_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter PERFORMANCE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    /* 한 번의 적재 실행에서 공유하여 Request Blocked 발생 후 추가 요청을 막는다. */
    private static volatile boolean requestBlocked;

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
        int targetPlaceCount;
        int placeCodeRepairs;
        int placeCodeRepairFailures;
        int blockedDetails;
        int blockedPlaceCodeRepairs;
        int introSaved;
        int detailSkipped;
        int introRetryRequests;

        void print() {
            System.out.println("\n==================================================");
            System.out.println("              KOPIS 적재 최종 통계");
            System.out.println("==================================================");
            System.out.println("대상 시설 ID             : " + TARGET_MT10ID);
            System.out.println("허용 상태 코드           : " + ALLOWED_STATE_CODES);
            System.out.println("대상 세부 공연장 코드 수 : " + targetPlaceCount);
            System.out.println("공연 목록 API 요청       : " + listRequests);
            System.out.println("공연 목록 응답 레코드    : " + listRecords);
            System.out.println("상세 API 요청(공연/복구) : " + detailRequests);
            System.out.println("상세 처리 성공           : " + detailSuccess);
            System.out.println("상태로 제외              : " + filteredByState);
            System.out.println("시설로 제외              : " + filteredByVenue);
            System.out.println("전체 필터링 제외         : " + filteredPerformances);
            System.out.println("상세 처리 실패           : " + detailFailures);
            System.out.println("상세 조회 차단            : " + blockedDetails);
            System.out.println("공연 신규 등록           : " + performanceInserted);
            System.out.println("공연 기존 데이터 갱신    : " + performanceUpdated);
            System.out.println("포스터 저장/갱신         : " + posterSaved);
            System.out.println("시설 저장/갱신           : " + venueSaved);
            System.out.println("세부 공연장 저장/갱신    : " + venuePlaceSaved);
            System.out.println("기존 장소 코드 복구      : " + placeCodeRepairs);
            System.out.println("장소 코드 복구 실패      : " + placeCodeRepairFailures);
            System.out.println("장소 코드 복구 요청 차단 : " + blockedPlaceCodeRepairs);
            System.out.println("실패 공연 재시도         : " + retryAttempted);
            System.out.println("실패 공연 재시도 성공    : " + retrySuccess);
            System.out.println("예상하지 못한 오류       : " + unexpectedErrors);
            System.out.println("요청 차단 상태           : " + requestBlocked);
            System.out.println("INTRO 이미지 저장       : " + introSaved);
            System.out.println("상세 API 호출 생략       : " + detailSkipped);
            System.out.println("INTRO 누락 재조회         : " + introRetryRequests);
            System.out.println("==================================================\n");
        }
    }

    private enum DetailResult {
        SUCCESS, FILTERED, FILTERED_BY_STATE, FILTERED_BY_VENUE, FAILED, BLOCKED
    }

    private String safeUrl(URI uri) {
        if (uri == null) return "(URL 없음)";
        return uri.toString().replaceAll("(?i)(service=)[^&]*", "$1****");
    }

    private void logException(String stage, String id, Exception e) {
        System.err.println("\n[오류] 단계=" + stage + ", 대상=" + id
                + ", 시각=" + LocalDateTime.now()
                + ", 종류=" + e.getClass().getName()
                + ", 내용=" + e.getMessage());
        e.printStackTrace(System.err);
    }

    private void logHttpError(String stage, String id, RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        if (body != null && body.length() > 2000) body = body.substring(0, 2000) + "...";
        System.err.println("[HTTP 오류] 단계=" + stage + ", 대상=" + id
                + ", 상태=" + e.getStatusCode() + ", 응답=" + body);
    }

    private boolean isBlockedResponse(RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        String message = e.getMessage();
        String combined = ((body == null ? "" : body) + " " + (message == null ? "" : message))
                .toLowerCase();
        return e.getStatusCode().value() == 400 && combined.contains("request blocked");
    }

    private void markBlocked(RestClientResponseException e, String stage, String id) {
        if (isBlockedResponse(e)) {
            requestBlocked = true;
            logHttpError(stage, id, e);
            System.err.println("[KOPIS 요청 중단] HTTP 400 Request Blocked가 발생했습니다. "
                    + "이번 적재 실행의 추가 KOPIS 요청을 중단합니다.");
        }
    }

    private String getCleanBaseUrl() {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("app.kopis.api.base-url 설정이 비어 있습니다.");
        }
        String clean = baseUrl.trim().replaceAll("/+$", "");
        clean = clean.replaceFirst("(?i)^(https?://)www\\.(kopis\\.or\\.kr)", "$1$2");
        if (clean.startsWith("http://kopis.or.kr")) {
            clean = clean.replaceFirst("(?i)^http://", "https://");
        }
        return clean;
    }

    private URI buildUri(String endpoint, Map<String, String> params) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(getCleanBaseUrl() + endpoint);
        builder.queryParam("service", apiKey);
        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.queryParam(entry.getKey(), entry.getValue());
        }
        return builder.build().encode().toUri();
    }

    private String requestXml(URI uri, String stage, String id) {
        if (requestBlocked) throw new IllegalStateException("KOPIS 요청 차단 상태이므로 추가 요청을 중단했습니다.");
        System.out.println("[KOPIS 요청] 단계=" + stage + ", 대상=" + id + ", URL=" + safeUrl(uri));
        try {
            ResponseEntity<byte[]> responseEntity = restTemplate.getForEntity(uri, byte[].class);
            byte[] responseBytes = responseEntity.getBody();
            if (responseBytes == null || responseBytes.length == 0) {
                throw new IllegalStateException("KOPIS 응답 바이트가 비어 있습니다.");
            }
            String xml = new String(responseBytes, StandardCharsets.UTF_8);
            System.out.println("[KOPIS 응답] 단계=" + stage + ", HTTP=" + responseEntity.getStatusCode()
                    + ", bytes=" + responseBytes.length);
            if (xml.contains("�")) System.err.println("[인코딩 경고] UTF-8 대체 문자가 포함되어 있습니다.");
            return xml;
        } catch (RestClientResponseException e) {
            markBlocked(e, stage, id);
            throw e;
        } finally {
            if (!requestBlocked) sleepBetweenRequests();
        }
    }

    private Document parseXml(String xml) throws Exception {
        if (xml == null || xml.isBlank()) throw new IllegalArgumentException("XML 문자열이 비어 있습니다.");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document document = builder.parse(new InputSource(new StringReader(xml)));
        document.getDocumentElement().normalize();
        return document;
    }

    private String getTagValue(String tag, Element element) {
        if (element == null) return "";
        NodeList nodes = element.getElementsByTagName(tag);
        if (nodes.getLength() == 0 || nodes.item(0) == null) return "";
        return nodes.item(0).getTextContent().trim();
    }

    // KOPIS 상세 XML에서 INTRO 이미지 URL을 추출한다.
    // 중복과 빈 URL을 제외하고 최대 4개까지 원래 응답 순서를 유지한다.
    private List<String> getIntroImageUrls(Element detail) {
        if (detail == null) return List.of();

        NodeList nodes = detail.getElementsByTagName("styurl");
        Set<String> uniqueUrls = new LinkedHashSet<>();

        for (int i = 0; i < nodes.getLength(); i++) {
            String url = nodes.item(i).getTextContent();

            if (url == null || url.isBlank()) continue;

            String cleanUrl = url.trim();

            if (!cleanUrl.isBlank()) {
                uniqueUrls.add(cleanUrl);
            }

            if (uniqueUrls.size() >= 4) break;
        }

        return new ArrayList<>(uniqueUrls);
    }

    private void logElementTags(String stage, Element element) {
        if (element == null) return;
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child) {
                String value = child.getTextContent().trim();
                if (value.length() > 200) value = value.substring(0, 200) + "...";
                System.out.println("[" + stage + "] <" + child.getTagName() + ">" + value);
            }
        }
    }

    private LocalDate parseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        String value = dateStr.trim();
        try {
            if (value.matches("\\d{4}\\.\\d{2}\\.\\d{2}")) return LocalDate.parse(value, PERFORMANCE_DATE_FORMAT);
            if (value.matches("\\d{8}")) return LocalDate.parse(value, API_DATE_FORMAT);
        } catch (Exception e) {
            logException("날짜 변환", value, e);
        }
        return null;
    }

    private String convertPerformanceState(String apiState) {
        if (apiState == null || apiState.isBlank()) return "";
        String state = apiState.trim();
        if ("01".equals(state) || "02".equals(state) || "03".equals(state)) return state;
        if (state.contains("공연예정")) return STATE_SCHEDULED;
        if (state.contains("공연중")) return STATE_RUNNING;
        if (state.contains("공연완료")) return "03";
        return "";
    }

    private String convertPerformanceStateName(String stateCode) {
        if (STATE_SCHEDULED.equals(stateCode)) return STATE_NAME_SCHEDULED;
        if (STATE_RUNNING.equals(stateCode)) return STATE_NAME_RUNNING;
        return "";
    }


    private void sleepBetweenRequests() {
        long startTime = System.currentTimeMillis();

        System.out.println("[KOPIS 속도 제한] 대기 시작: 설정값="
                + REQUEST_DELAY_MILLIS + "ms");

        try {
            Thread.sleep(REQUEST_DELAY_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "KOPIS 요청 대기 중 인터럽트가 발생했습니다.", e
            );
        } finally {
            long elapsed = System.currentTimeMillis() - startTime;

            System.out.println("[KOPIS 속도 제한] 대기 종료: 실제 경과="
                    + elapsed + "ms");
        }
    }


    public synchronized int fetchAndSaveArtsCenterPerformances() {
        requestBlocked = false;

        RunStats stats = new RunStats();
        Map<String, String> targetPlaceNames = new LinkedHashMap<>();

        System.out.println("[KOPIS 적재 시작] " + LocalDateTime.now()
                + ", 대상 시설=" + TARGET_MT10ID
                + ", 하위 공연장 코드는 API 응답에서 동적으로 확인합니다.");

        String cleanBaseUrl = getCleanBaseUrl();
        Map<String, String> targetVenues;

        try {
            targetVenues = fetchTargetVenues(cleanBaseUrl, targetPlaceNames);

            if (!targetVenues.containsKey(TARGET_MT10ID)) {
                System.err.println("[중단] 대상 시설 정보를 확인하지 못했습니다.");
                return 0;
            }

            if (targetPlaceNames.isEmpty()) {
                throw new IllegalStateException(
                        "시설 XML에서 유효한 하위 공연장 코드를 찾지 못했습니다. "
                                + "잘못된 응답으로 판단하여 공연 목록 적재를 중단합니다."
                );
            }

            stats.venueSaved++;
            stats.venuePlaceSaved = targetPlaceNames.size();
            stats.targetPlaceCount = targetPlaceNames.size();

            System.out.println("[시설/하위 공연장 조회 완료] API 조회 1회, 하위 공연장 "
                    + targetPlaceNames.size() + "건: " + targetPlaceNames);

        } catch (Exception e) {
            stats.unexpectedErrors++;
            logException("공연시설 준비", TARGET_MT10ID, e);
            stats.print();
            return 0;
        }

        if (requestBlocked) {
            stats.print();
            return 0;
        }

        // 목록에서 이미 확인한 공연 ID 중복 방지용
        Set<String> processedIds = new HashSet<>();

        // 실제 상세 API를 호출한 공연 ID 관리용
        Set<String> detailRequestedIds = new HashSet<>();

        System.out.println("[실패 이력 재시도 시작]");

        Set<String> allowedPlaceCodes = new HashSet<>(targetPlaceNames.keySet());

        retryFailedDetails(
                cleanBaseUrl,
                targetVenues,
                allowedPlaceCodes,
                stats,
                processedIds,
                detailRequestedIds
        );

        if (requestBlocked) {
            stats.print();
            return stats.detailSuccess;
        }

        // 기존 공연 중 장소 코드가 비어 있는 KOPIS 공연만 별도로 복구한다.
        // 공연 상태나 공연 상세 필드는 변경하지 않고 prfplccd만 검증 후 업데이트한다.
        repairMissingPlaceCodes(
                cleanBaseUrl,
                allowedPlaceCodes,
                stats
        );

        if (requestBlocked) {
            stats.print();
            return stats.detailSuccess;
        }

        // 일반 공연 목록 동기화
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        LocalDate endDate = today.plusMonths(2);
        LocalDate chunkStart = today;

        while (!chunkStart.isAfter(endDate) && !requestBlocked) {
            LocalDate chunkEnd = chunkStart.plusDays(29);

            if (chunkEnd.isAfter(endDate)) {
                chunkEnd = endDate;
            }

            String stdate = chunkStart.format(API_DATE_FORMAT);
            String eddate = chunkEnd.format(API_DATE_FORMAT);

            System.out.println("[기간 조회] " + stdate + " ~ " + eddate);

            for (String placeCode : allowedPlaceCodes) {
                if (requestBlocked) break;

                for (String stateCode : List.of(STATE_SCHEDULED, STATE_RUNNING)) {
                    if (requestBlocked) break;

                    fetchListForPlaceAndDate(
                            cleanBaseUrl,
                            placeCode,
                            stdate,
                            eddate,
                            stateCode,
                            targetVenues,
                            allowedPlaceCodes,
                            processedIds,
                            detailRequestedIds,
                            stats
                    );
                }
            }

            chunkStart = chunkEnd.plusDays(1);
        }

        // 일반 공연 목록 동기화가 차단 없이 끝난 경우에만 INTRO 누락 보완을 실행한다.
        if (!requestBlocked) {
            System.out.println("[INTRO 누락 보완 시작]");

            retryMissingIntroDetails(
                    cleanBaseUrl,
                    allowedPlaceCodes,
                    stats,
                    detailRequestedIds
            );

        } else {
            System.out.println(
                    "[INTRO 누락 보완 생략] 일반 공연 목록 동기화 중 KOPIS 요청 차단이 발생했습니다."
            );
        }

        System.out.println(requestBlocked
                ? "[적재 조기 종료] KOPIS 요청 차단으로 나머지 요청을 수행하지 않았습니다."
                : "[일반 적재 완료]");

        stats.print();

        System.out.println("[KOPIS 적재 종료] " + LocalDateTime.now());

        return stats.detailSuccess;
    }


    private Map<String, String> fetchTargetVenues(
            String base,
            Map<String, String> targetPlaceNames
    ) throws Exception {
        Map<String, String> targetVenues = new LinkedHashMap<>();
        URI uri = UriComponentsBuilder.fromUriString(base + "/prfplc/" + TARGET_MT10ID)
                .queryParam("service", apiKey).build().encode().toUri();
        String response = requestXml(uri, "공연시설 조회", TARGET_MT10ID);
        Document document = parseXml(response);
        NodeList nodes = document.getElementsByTagName("db");
        if (nodes.getLength() == 0) nodes = document.getElementsByTagName("prfplc");
        Element facility = nodes.getLength() > 0 && nodes.item(0) instanceof Element
                ? (Element) nodes.item(0) : null;
        if (facility == null) {
            Element root = document.getDocumentElement();
            if (root != null && TARGET_MT10ID.equals(getTagValue("mt10id", root))) facility = root;
        }
        if (facility == null) throw new IllegalStateException("시설 응답에서 시설 정보를 찾지 못했습니다.");
        logElementTags("시설 API", facility);
        String mt10id = getTagValue("mt10id", facility);
        String fcltynm = getTagValue("fcltynm", facility);
        String area = resolveArea(getTagValue("sidonm", facility), getTagValue("area", facility),
                getTagValue("adres", facility));
        if (!TARGET_MT10ID.equals(mt10id)) throw new IllegalStateException("대상 시설 ID 불일치: " + mt10id);
        if (fcltynm.isBlank()) throw new IllegalStateException("시설명 fcltynm이 비어 있습니다.");
        saveOrUpdateVenue(mt10id, fcltynm, area);
        targetVenues.put(mt10id, area);

        // 같은 시설 XML 응답에 포함된 mt13 목록을 재사용한다.
        NodeList placeNodes = document.getElementsByTagName("mt13");
        Set<String> processedCodes = new HashSet<>();
        int savedPlaces = 0;

        for (int i = 0; i < placeNodes.getLength(); i++) {
            if (!(placeNodes.item(i) instanceof Element placeElement)) continue;

            String mt13id = getTagValue("mt13id", placeElement).trim();
            String prfplcnm = getTagValue("prfplcnm", placeElement).trim();

            if (!isValidTargetPlaceCode(mt13id) || prfplcnm.isBlank()) {
                System.err.println("[하위 공연장 제외] 코드 형식 또는 공연장명이 올바르지 않습니다. "
                        + "mt13id=" + mt13id + ", 이름=" + prfplcnm);
                continue;
            }
            if (!processedCodes.add(mt13id)) {
                System.out.println("[하위 공연장 중복 제외] " + mt13id);
                continue;
            }

            saveOrUpdateVenuePlace(mt13id, TARGET_MT10ID, prfplcnm);
            targetPlaceNames.put(mt13id, prfplcnm);
            savedPlaces++;
        }

        System.out.println("[동일 XML에서 하위 공연장 처리 완료] " + savedPlaces + "건");
        System.out.println("[실제 응답 기반 하위 공연장 코드] " + targetPlaceNames.keySet());
        return targetVenues;
    }

    /**
     * 장소 코드가 누락된 기존 KOPIS 공연을 상세 API로 확인해 prfplccd만 복구한다.
     * 완료 공연도 대상이므로 processDetail의 공연 상태 필터는 사용하지 않는다.
     */
    private void repairMissingPlaceCodes(String base, Set<String> allowedPlaceCodes, RunStats stats) {
        List<String> missingIds;
        try {
            missingIds = jdbcTemplate.queryForList(
                    "SELECT mt20id FROM performance " +
                            "WHERE mt10id = ? " +
                            "AND (prfplccd IS NULL OR TRIM(prfplccd) = '') " +
                            "AND mt20id LIKE 'PF%' " +
                            "ORDER BY mt20id LIMIT " + MAX_PLACE_CODE_REPAIRS_PER_RUN,
                    String.class, TARGET_MT10ID);
        } catch (Exception e) {
            stats.unexpectedErrors++;
            logException("장소 코드 복구 대상 조회", TARGET_MT10ID, e);
            return;
        }

        System.out.println("[장소 코드 복구 시작] 대상=" + missingIds.size()
                + "건, 테스트 ID(TO...)는 제외합니다.");
        for (String mt20id : missingIds) {
            if (requestBlocked) break;
            stats.detailRequests++;
            try {
                URI uri = UriComponentsBuilder.fromUriString(base + "/pblprfr/" + mt20id)
                        .queryParam("service", apiKey).build().encode().toUri();
                String response = requestXml(uri, "장소 코드 복구 상세 조회", mt20id);
                Document document = parseXml(response);
                Element detail = document.getDocumentElement();
                NodeList dbNodes = document.getElementsByTagName("db");
                if (dbNodes.getLength() > 0 && dbNodes.item(0) instanceof Element) {
                    detail = (Element) dbNodes.item(0);
                }

                String actualMt20id = firstNonBlank(getTagValue("mt20id", detail), mt20id);
                String mt10id = getTagValue("mt10id", detail).trim();
                String mt13id = getTagValue("mt13id", detail).trim();
                String prfplccd = getTagValue("prfplccd", detail).trim();

                if (!mt20id.equals(actualMt20id)) {
                    throw new IllegalStateException("요청 ID와 응답 ID가 다릅니다: " + actualMt20id);
                }
                if (!TARGET_MT10ID.equals(mt10id)) {
                    throw new IllegalStateException("공연시설 ID가 대상 시설과 다릅니다: " + mt10id);
                }
                if (mt13id.isBlank()) {
                    throw new IllegalStateException("상세 응답에 mt13id가 없습니다.");
                }
                String resolvedPlaceCode = prfplccd.isBlank() ? mt13id : prfplccd;
                if (!resolvedPlaceCode.equals(mt13id)) {
                    throw new IllegalStateException("prfplccd와 mt13id가 일치하지 않습니다: "
                            + resolvedPlaceCode + " / " + mt13id);
                }
                if (!isValidTargetPlaceCode(resolvedPlaceCode)
                        || !allowedPlaceCodes.contains(resolvedPlaceCode)) {
                    throw new IllegalStateException("응답 장소 코드가 실제 하위 공연장 목록에 없습니다: "
                            + resolvedPlaceCode);
                }

                int updated = jdbcTemplate.update(
                        "UPDATE performance SET prfplccd = ? " +
                                "WHERE mt20id = ? AND mt10id = ? " +
                                "AND (prfplccd IS NULL OR TRIM(prfplccd) = '')",
                        resolvedPlaceCode, mt20id, TARGET_MT10ID);

                if (updated == 1) {
                    stats.placeCodeRepairs++;
                    clearFailure(mt20id);
                    System.out.println("[장소 코드 복구 성공] " + mt20id + " -> " + resolvedPlaceCode);
                } else {
                    String currentCode = jdbcTemplate.query(
                            "SELECT prfplccd FROM performance WHERE mt20id = ? AND mt10id = ?",
                            rs -> rs.next() ? rs.getString(1) : null,
                            mt20id, TARGET_MT10ID);
                    if (resolvedPlaceCode.equals(currentCode)) {
                        System.out.println("[장소 코드 복구 생략] 다른 작업에서 이미 보완됨: " + mt20id);
                    } else {
                        throw new IllegalStateException("장소 코드 업데이트 대상이 1건이 아닙니다: " + updated);
                    }
                }
            } catch (RestClientResponseException e) {
                if (requestBlocked) {
                    stats.blockedPlaceCodeRepairs++;
                    System.err.println("[장소 코드 복구 보류] KOPIS 요청 차단으로 개별 실패 이력을 변경하지 않습니다. 대상=" + mt20id);
                    break;
                }
                stats.placeCodeRepairFailures++;
                logHttpError("장소 코드 복구 상세 조회", mt20id, e);
                recordFailure(mt20id, e.getMessage());
            } catch (Exception e) {
                if (requestBlocked) {
                    stats.blockedPlaceCodeRepairs++;
                    System.err.println("[장소 코드 복구 보류] KOPIS 요청 차단으로 복구를 중단합니다. 대상=" + mt20id);
                    break;
                }
                stats.placeCodeRepairFailures++;
                logException("장소 코드 복구", mt20id, e);
                recordFailure(mt20id, e.getMessage());
            }
        }
        System.out.println("[장소 코드 복구 종료] 성공=" + stats.placeCodeRepairs
                + ", 실패=" + stats.placeCodeRepairFailures);
    }

    /**
     * DB에서 INTRO 이미지가 없는 기존 공연을 직접 찾아 INTRO만 보완한다.
     *
     * - 대상 시설 및 실제 하위 공연장만 조회
     * - 공연예정 / 공연중 공연만 조회
     * - 공연 종료일이 지나지 않은 공연만 조회
     * - INTRO 이미지가 없는 공연만 조회
     * - 재조회 이력이 없거나 재조회 예정 시각이 지난 공연만 조회
     * - 기존 실패 이력이 있는 공연은 기존 실패 재시도 로직에 맡긴다.
     * - 이미 이번 실행에서 처리한 공연은 SQL 조회 단계에서 제외한다.
     * - 실행당 INTRO 추가 상세 요청은 최대 10건이다.
     */
    private void retryMissingIntroDetails(
            String base,
            Set<String> allowedPlaceCodes,
            RunStats stats,
            Set<String> detailRequestedIds
    ) {
        int remaining = MAX_INTRO_RECHECKS_PER_RUN - stats.introRetryRequests;

        if (remaining <= 0) {
            System.out.println("[INTRO 누락 보완] 이번 실행의 재조회 한도에 도달했습니다.");
            return;
        }

        if (allowedPlaceCodes == null || allowedPlaceCodes.isEmpty()) {
            System.out.println("[INTRO 누락 보완] 대상 공연장 코드가 없습니다.");
            return;
        }

        List<String> placeCodes = allowedPlaceCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .sorted()
                .toList();

        if (placeCodes.isEmpty()) {
            System.out.println("[INTRO 누락 보완] 유효한 공연장 코드가 없습니다.");
            return;
        }

        List<String> alreadyRequestedIds = detailRequestedIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .sorted()
                .toList();

        List<String> missingIds;

        try {
            String placePlaceholders = String.join(
                    ",",
                    Collections.nCopies(placeCodes.size(), "?")
            );

            StringBuilder sql = new StringBuilder("""
                SELECT p.mt20id
                FROM performance p

                LEFT JOIN performance_image pi
                    ON pi.mt20id COLLATE utf8mb4_general_ci
                       = p.mt20id COLLATE utf8mb4_general_ci
                    AND UPPER(pi.image_type) = 'INTRO'

                LEFT JOIN kopis_intro_sync_status s
                    ON s.mt20id COLLATE utf8mb4_general_ci
                       = p.mt20id COLLATE utf8mb4_general_ci

                LEFT JOIN kopis_ingest_failure f
                    ON f.mt20id COLLATE utf8mb4_general_ci
                       = p.mt20id COLLATE utf8mb4_general_ci

                WHERE p.mt10id = ?
                  AND p.mt20id LIKE 'PF%'
                  AND p.prfplccd IN (
                """);

            sql.append(placePlaceholders).append("""
                )
                  AND p.prfstate IN (?, ?)
                  AND p.prfpdto >= ?
                  AND pi.mt20id IS NULL
                  AND f.mt20id IS NULL
                  AND (
                        s.mt20id IS NULL
                        OR s.next_check_at IS NULL
                        OR s.next_check_at <= NOW()
                  )
                """);

            List<Object> params = new ArrayList<>();

            params.add(TARGET_MT10ID);
            params.addAll(placeCodes);
            params.add(STATE_NAME_SCHEDULED);
            params.add(STATE_NAME_RUNNING);
            params.add(java.sql.Date.valueOf(
                    LocalDate.now(ZoneId.of("Asia/Seoul"))
            ));

            // 이번 실행에서 실제 상세 API를 호출한 공연만 제외한다.
            if (!alreadyRequestedIds.isEmpty()) {
                String requestedPlaceholders = String.join(
                        ",",
                        Collections.nCopies(alreadyRequestedIds.size(), "?")
                );

                sql.append("""
                    AND p.mt20id NOT IN (
                    """)
                        .append(requestedPlaceholders)
                        .append(") ");

                params.addAll(alreadyRequestedIds);
            }

            sql.append("""
                ORDER BY
                    CASE WHEN s.mt20id IS NULL THEN 0 ELSE 1 END,
                    s.next_check_at ASC,
                    p.prfpdfrom ASC,
                    p.mt20id ASC
                LIMIT ?
                """);

            params.add(remaining);

            missingIds = jdbcTemplate.queryForList(
                    sql.toString(),
                    String.class,
                    params.toArray()
            );

        } catch (Exception e) {
            stats.unexpectedErrors++;
            logException("INTRO 누락 공연 대상 조회", TARGET_MT10ID, e);
            return;
        }

        System.out.println(
                "[INTRO 누락 보완 대상] 조회=" + missingIds.size()
                        + "건, 이번 실행 남은 한도=" + remaining
        );

        if (missingIds.isEmpty()) {
            System.out.println("[INTRO 누락 보완] 재조회할 공연이 없습니다.");
            return;
        }

        for (String mt20id : missingIds) {

            if (requestBlocked) {
                System.out.println("[INTRO 누락 보완 중단] KOPIS 요청 차단 상태입니다.");
                break;
            }

            // 실제 상세 API 호출 대상에 추가해 중복 요청을 방지한다.
            if (!detailRequestedIds.add(mt20id)) {
                continue;
            }

            stats.introRetryRequests++;
            stats.detailRequests++;

            System.out.println(
                    "[INTRO DB 누락 재조회] 공연=" + mt20id
                            + ", 재조회 요청=" + stats.introRetryRequests
                            + "/" + MAX_INTRO_RECHECKS_PER_RUN
            );

            DetailResult result = processIntroDetail(
                    base,
                    mt20id,
                    allowedPlaceCodes,
                    stats
            );

            updateStatsForDetail(stats, result, false);

            if (requestBlocked) {
                System.out.println(
                        "[INTRO 누락 보완 중단] KOPIS 요청 차단으로 나머지 대상을 보류합니다."
                );
                break;
            }
        }

        System.out.println(
                "[INTRO 누락 보완 종료] 재조회 요청="
                        + stats.introRetryRequests
                        + "/" + MAX_INTRO_RECHECKS_PER_RUN
        );
    }


    /**
     * 기존 공연의 INTRO 이미지만 조회하고 저장한다.
     *
     * 공연 정보, 포스터, 회차 정보는 변경하지 않는다.
     */
    private DetailResult processIntroDetail(
            String base,
            String mt20id,
            Set<String> allowedPlaceCodes,
            RunStats stats
    ) {
        if (requestBlocked) {
            return DetailResult.BLOCKED;
        }

        try {
            // 이미 INTRO 이미지가 있으면 재조회 결과로 덮어쓰지 않는다.
            boolean existingIntro = performanceImageRepository
                    .findFirstByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                            mt20id,
                            "INTRO"
                    )
                    .isPresent();

            if (existingIntro) {
                clearIntroCheckStatus(mt20id);

                System.out.println(
                        "[INTRO 재조회 생략] 이미 INTRO 이미지가 존재합니다. 공연="
                                + mt20id
                );

                return DetailResult.SUCCESS;
            }

            // 기존 processDetail()과 동일한 KOPIS 상세 API 요청 방식
            URI uri = UriComponentsBuilder
                    .fromUriString(base + "/pblprfr/" + mt20id)
                    .queryParam("service", apiKey)
                    .build()
                    .encode()
                    .toUri();

            String response;

            try {
                response = requestXml(uri, "INTRO 상세 재조회", mt20id);

            } catch (RestClientResponseException e) {
                if (requestBlocked) {
                    System.err.println(
                            "[INTRO 재조회 보류] KOPIS 요청 차단. 공연=" + mt20id
                    );
                    return DetailResult.BLOCKED;
                }

                logException("INTRO 상세 API 요청", mt20id, e);
                recordIntroMissing(mt20id);

                return DetailResult.FAILED;

            } catch (Exception e) {
                if (requestBlocked) {
                    return DetailResult.BLOCKED;
                }

                logException("INTRO 상세 API 요청", mt20id, e);
                recordIntroMissing(mt20id);

                return DetailResult.FAILED;
            }

            if (requestBlocked) {
                return DetailResult.BLOCKED;
            }

            if (response == null || response.isBlank()) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 재조회 실패] 상세 API 응답이 비어 있습니다. 공연="
                                + mt20id
                );

                return DetailResult.FAILED;
            }

            Document document = parseXml(response);

            if (document == null) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 재조회 실패] XML 파싱 결과가 없습니다. 공연="
                                + mt20id
                );

                return DetailResult.FAILED;
            }

            Element detail = document.getDocumentElement();

            NodeList dbNodes = document.getElementsByTagName("db");

            if (dbNodes.getLength() > 0
                    && dbNodes.item(0) instanceof Element) {
                detail = (Element) dbNodes.item(0);
            }

            // 공연 ID 검증
            String actualMt20id = firstNonBlank(
                    getTagValue("mt20id", detail),
                    mt20id
            );

            if (!mt20id.equals(actualMt20id)) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 재조회 실패] 요청 ID와 응답 ID가 다릅니다."
                                + " 요청=" + mt20id
                                + ", 응답=" + actualMt20id
                );

                return DetailResult.FAILED;
            }

            // 대상 시설 검증
            String mt10id = getTagValue("mt10id", detail).trim();

            if (!TARGET_MT10ID.equals(mt10id)) {
                System.out.println(
                        "[INTRO 재조회 제외] 대상 시설이 아닙니다."
                                + " 공연=" + mt20id
                                + ", 시설=" + mt10id
                );

                clearIntroCheckStatus(mt20id);

                return DetailResult.FILTERED_BY_VENUE;
            }

            // 세부 공연장 코드 검증
            String mt13id = getTagValue("mt13id", detail).trim();

            if (mt13id.isBlank()) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 재조회 실패] 상세 응답에 mt13id가 없습니다."
                                + " 공연=" + mt20id
                );

                return DetailResult.FAILED;
            }

            if (!isAllowedPlaceCode(mt13id, allowedPlaceCodes)) {
                System.out.println(
                        "[INTRO 재조회 제외] 대상 공연장이 아닙니다."
                                + " 공연=" + mt20id
                                + ", 공연장=" + mt13id
                );

                clearIntroCheckStatus(mt20id);

                return DetailResult.FILTERED;
            }

            // INTRO 이미지 URL 추출
            List<String> introImageUrls = getIntroImageUrls(detail);

            if (introImageUrls == null || introImageUrls.isEmpty()) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 이미지 없음] KOPIS 상세 XML에 styurl이 없습니다."
                                + " 공연=" + mt20id
                );

                // 정상 응답이지만 이미지가 없는 경우는 상세 처리 성공으로 집계
                return DetailResult.SUCCESS;
            }

            // 공백 URL 및 중복 URL만 제거한다.
            // 기존 processDetail()처럼 전체 URL을 저장한다.
            List<String> validIntroUrls = introImageUrls.stream()
                    .filter(url -> url != null && !url.isBlank())
                    .map(String::trim)
                    .distinct()
                    .toList();

            if (validIntroUrls.isEmpty()) {
                recordIntroMissing(mt20id);

                System.out.println(
                        "[INTRO 이미지 없음] 유효한 이미지 URL이 없습니다."
                                + " 공연=" + mt20id
                );

                return DetailResult.SUCCESS;
            }

            // 저장 직전 다시 확인하여 중복 저장 방지
            existingIntro = performanceImageRepository
                    .findFirstByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                            mt20id,
                            "INTRO"
                    )
                    .isPresent();

            if (existingIntro) {
                clearIntroCheckStatus(mt20id);

                System.out.println(
                        "[INTRO 저장 생략] 이미 다른 경로에서 이미지가 저장되었습니다."
                                + " 공연=" + mt20id
                );

                return DetailResult.SUCCESS;
            }

            // INTRO 이미지만 저장한다.
            // 공연 상세정보, POSTER, 회차, 공연장 코드는 수정하지 않는다.
            List<PerformanceImage> introImages = new ArrayList<>();

            for (int i = 0; i < validIntroUrls.size(); i++) {
                PerformanceImage introImage = PerformanceImage.builder()
                        .performanceId(mt20id)
                        .imageType("INTRO")
                        .imageUrl(validIntroUrls.get(i))
                        .displayOrder(i + 1)
                        .build();

                introImages.add(introImage);
            }

            performanceImageRepository.saveAllAndFlush(introImages);

            // INTRO 저장 성공 시 재조회 상태 제거
            clearIntroCheckStatus(mt20id);

            stats.introSaved += introImages.size();

            System.out.println(
                    "[INTRO 저장 성공] 공연=" + mt20id
                            + ", 저장 개수=" + introImages.size()
            );

            return DetailResult.SUCCESS;

        } catch (Exception e) {

            if (requestBlocked) {
                return DetailResult.BLOCKED;
            }

            logException("INTRO 상세 파싱/이미지 저장", mt20id, e);

            try {
                recordIntroMissing(mt20id);
            } catch (Exception statusException) {
                logException(
                        "INTRO 재조회 상태 기록",
                        mt20id,
                        statusException
                );
            }

            stats.unexpectedErrors++;

            return DetailResult.FAILED;
        }
    }



    private String resolveArea(String sidoName, String areaName, String address) {
        String candidate = firstNonBlank(sidoName, areaName, address);
        if (candidate.isBlank()) return "";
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
        return value;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value.trim();
        return "";
    }

    public void saveOrUpdateVenue(String mt10id, String fcltynm, String area) {
        Venue venue = venueRepository.findById(mt10id).orElse(null);
        if (area == null || area.isBlank()) {
            if (venue != null && venue.getArea() != null && !venue.getArea().isBlank()) area = venue.getArea();
            else throw new IllegalStateException("시설 지역을 확인할 수 없습니다: " + mt10id);
        }
        if (venue == null) {
            venue = Venue.builder().venueId(mt10id).fcltynm(fcltynm).area(area).build();
        } else {
            venue.updateVenue(fcltynm, area);
        }
        venueRepository.saveAndFlush(venue);
    }

    private boolean isValidTargetPlaceCode(String mt13id) {
        return mt13id != null
                && mt13id.startsWith(TARGET_PLACE_CODE_PREFIX)
                && mt13id.substring(TARGET_PLACE_CODE_PREFIX.length()).matches("\\d+");
    }

    private boolean isAllowedPlaceCode(String mt13id, Set<String> allowedPlaceCodes) {
        if (allowedPlaceCodes == null) {
            // 기존 호환 메서드에서 호출되는 경우에는 대상 시설 코드 형식만 검증한다.
            return isValidTargetPlaceCode(mt13id);
        }
        return allowedPlaceCodes.contains(mt13id);
    }

    public void saveOrUpdateVenuePlace(String mt13id, String mt10id, String prfplcnm) {
        if (!TARGET_MT10ID.equals(mt10id) || !isValidTargetPlaceCode(mt13id)) {
            throw new IllegalArgumentException("대상 시설의 유효한 공연장 코드가 아닙니다: "
                    + mt10id + " / " + mt13id);
        }
        Venue venue = venueRepository.findById(mt10id).orElseThrow(
                () -> new IllegalStateException("세부 공연장에 연결할 시설이 없습니다: " + mt10id));
        VenuePlace place = venuePlaceRepository.findById(mt13id).orElse(null);
        if (place == null) {
            place = VenuePlace.builder().mt13id(mt13id).venue(venue).prfplcnm(prfplcnm).build();
        } else {
            place.updateVenuePlace(venue, prfplcnm);
        }
        venuePlaceRepository.saveAndFlush(place);
    }


    private void fetchListForPlaceAndDate(
            String base,
            String placeCode,
            String stdDate,
            String edDate,
            String stateCode,
            Map<String, String> targetVenues,
            Set<String> allowedPlaceCodes,
            Set<String> processedIds,
            Set<String> detailRequestedIds,
            RunStats stats
    ) {
        int page = 1;

        while (!requestBlocked) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("stdate", stdDate);
            params.put("eddate", edDate);
            params.put("cpage", String.valueOf(page));
            params.put("rows", String.valueOf(ROWS));
            params.put("prfplccd", placeCode);
            params.put("prfstate", stateCode);

            URI uri = buildUri("/pblprfr", params);
            String response;

            try {
                stats.listRequests++;

                response = requestXml(
                        uri,
                        "공연 목록 조회",
                        placeCode + " / page=" + page
                );

            } catch (RestClientResponseException e) {
                if (requestBlocked) {
                    System.err.println(
                            "[목록 조회 중단] KOPIS 요청 차단으로 목록 조회를 중단합니다. 대상="
                                    + placeCode + " / page=" + page
                    );
                } else {
                    stats.unexpectedErrors++;
                    logHttpError(
                            "공연 목록 조회",
                            placeCode + " / page=" + page,
                            e
                    );
                }

                break;

            } catch (Exception e) {
                if (!requestBlocked) {
                    stats.unexpectedErrors++;
                    logException(
                            "공연 목록 조회",
                            placeCode + " / page=" + page,
                            e
                    );
                }

                break;
            }

            if (response == null || response.isBlank()) {
                break;
            }

            try {
                Document document = parseXml(response);
                NodeList records = document.getElementsByTagName("db");

                int recordCount = records.getLength();
                stats.listRecords += recordCount;

                if (recordCount == 0) {
                    break;
                }

                for (int i = 0; i < recordCount && !requestBlocked; i++) {
                    if (!(records.item(i) instanceof Element item)) {
                        continue;
                    }

                    String mt20id = getTagValue("mt20id", item);
                    String listPlaceCode = getTagValue("prfplccd", item);
                    String listVenueId = getTagValue("mt10id", item);

                    if ("PF303659".equals(mt20id)) {
                        System.out.println(
                                "[PF303659 목록 확인]"
                                        + " 요청 공연장=" + placeCode
                                        + ", 요청 상태=" + stateCode
                                        + ", 응답 공연장=" + listPlaceCode
                                        + ", 응답 시설=" + listVenueId
                                        + ", 공연명=" + getTagValue("prfnm", item)
                        );
                    }

                    if (mt20id.isBlank()) {
                        continue;
                    }

                    if (!listVenueId.isBlank()
                            && !TARGET_MT10ID.equals(listVenueId)) {
                        continue;
                    }

                    if (!listPlaceCode.isBlank()
                            && !placeCode.equals(listPlaceCode)) {
                        continue;
                    }

                    // 다른 조회 구간이나 재시도 과정에서 이미 확인한 공연이면 생략
                    if (!processedIds.add(mt20id)) {
                        continue;
                    }

                    // 목록 API에서 제공하는 기본 정보
                    String listName = getTagValue("prfnm", item);
                    String listStartDate = getTagValue("prfpdfrom", item);
                    String listEndDate = getTagValue("prfpdto", item);

                    // DB에 저장된 공연명과 공연 기간을 비교한다.
                    boolean performanceChanged = isPerformanceChanged(
                            mt20id,
                            listName,
                            listStartDate,
                            listEndDate
                    );

                    // 공연 정보가 변경되지 않았다면 일반 상세 API 호출 생략
                    if (!performanceChanged) {
                        stats.detailSkipped++;

                        System.out.println(
                                "[상세 API 호출 생략] 변경 사항 없음: " + mt20id
                        );

                        continue;
                    }

                    // 실제 상세 API 호출 대상만 기록
                    detailRequestedIds.add(mt20id);

                    stats.detailRequests++;

                    DetailResult result = processDetail(
                            base,
                            mt20id,
                            placeCode,
                            targetVenues,
                            allowedPlaceCodes,
                            stats
                    );

                    updateStatsForDetail(stats, result, false);
                }

                if (recordCount < ROWS) {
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


    private void updateStatsForDetail(RunStats stats, DetailResult result, boolean retry) {
        switch (result) {
            case SUCCESS -> {
                stats.detailSuccess++;
                if (retry) stats.retrySuccess++;
            }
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
            case BLOCKED -> stats.blockedDetails++;
        }
    }

    private DetailResult processDetail(String base, String mt20id, String requestedPlaceCode,
                                       Map<String, String> targetVenues,
                                       Set<String> allowedPlaceCodes, RunStats stats) {
        if (requestBlocked) return DetailResult.BLOCKED;
        URI uri = UriComponentsBuilder.fromUriString(base + "/pblprfr/" + mt20id)
                .queryParam("service", apiKey).build().encode().toUri();
        String response;
        try {
            response = requestXml(uri, "공연 상세 조회", mt20id);
        } catch (RestClientResponseException e) {
            if (requestBlocked) {
                System.err.println("[상세 처리 보류] KOPIS 요청 차단으로 개별 실패 이력을 변경하지 않습니다. 대상=" + mt20id);
                return DetailResult.BLOCKED;
            }
            recordFailure(mt20id, e.getMessage());
            return DetailResult.FAILED;
        } catch (Exception e) {
            if (requestBlocked) {
                System.err.println("[상세 처리 보류] KOPIS 요청 차단으로 개별 실패 이력을 변경하지 않습니다. 대상=" + mt20id);
                return DetailResult.BLOCKED;
            }
            logException("공연 상세 조회", mt20id, e);
            recordFailure(mt20id, e.getMessage());
            return DetailResult.FAILED;
        }
        if (response == null || response.isBlank()) {
            recordFailure(mt20id, "공연 상세 API 응답이 비어 있습니다.");
            return DetailResult.FAILED;
        }
        try {
            Document document = parseXml(response);
            Element detail = document.getDocumentElement();
            NodeList dbNodes = document.getElementsByTagName("db");
            if (dbNodes.getLength() > 0 && dbNodes.item(0) instanceof Element) detail = (Element) dbNodes.item(0);
            logElementTags("공연 상세 XML", detail);

            String actualMt20id = firstNonBlank(getTagValue("mt20id", detail), mt20id);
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
            List<String> introImageUrls = getIntroImageUrls(detail);
            String prfplccd = getTagValue("prfplccd", detail).trim();
            String mt13id = getTagValue("mt13id", detail).trim();
            String stateCode = convertPerformanceState(prfstate);

            if (!mt20id.equals(actualMt20id)) {
                recordFailure(mt20id, "요청 ID와 응답 ID가 다릅니다: " + actualMt20id);
                return DetailResult.FAILED;
            }
            if (!targetVenues.containsKey(mt10id)) {
                clearFailure(mt20id);
                return DetailResult.FILTERED_BY_VENUE;
            }
            if (!ALLOWED_STATE_CODES.contains(stateCode)) {
                clearFailure(mt20id);
                return DetailResult.FILTERED_BY_STATE;
            }
            String stateName = convertPerformanceStateName(stateCode);
            if (stateName.isBlank() || prfnm.isBlank()) {
                recordFailure(mt20id, stateName.isBlank() ? "공연 상태 변환 실패: " + stateCode : "공연명이 비어 있습니다.");
                return DetailResult.FAILED;
            }
            if (mt13id.isBlank()) {
                recordFailure(mt20id, "상세 응답에 mt13id가 없습니다.");
                return DetailResult.FAILED;
            }
            if (!isAllowedPlaceCode(mt13id, allowedPlaceCodes)) {
                clearFailure(mt20id);
                return DetailResult.FILTERED;
            }
            String resolvedPlaceCode = prfplccd.isBlank() ? mt13id : prfplccd;
            if (!isAllowedPlaceCode(resolvedPlaceCode, allowedPlaceCodes)
                    || !resolvedPlaceCode.equals(mt13id)) {
                recordFailure(mt20id, "prfplccd/mt13id 코드 검증 실패: prfplccd="
                        + resolvedPlaceCode + ", mt13id=" + mt13id);
                return DetailResult.FAILED;
            }
            if (!requestedPlaceCode.isBlank() && !requestedPlaceCode.equals(mt13id)) {
                System.out.println("[참고] 목록 요청 코드와 상세 mt13id가 다르므로 상세 응답의 검증된 코드를 사용합니다. 요청="
                        + requestedPlaceCode + ", 실제=" + mt13id);
            }

            Venue venue = venueRepository.findById(mt10id).orElse(null);
            if (venue == null) {
                recordFailure(mt20id, "공연에 연결할 시설이 DB에 없습니다: " + mt10id);
                return DetailResult.FAILED;
            }
            LocalDate startDate = parseDate(prfpdfrom);
            LocalDate endDate = parseDate(prfpdto);
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

            String stateNameForSave;

            if (startDate != null && endDate != null) {
                if (endDate.isBefore(today)) {
                    stateNameForSave = STATE_NAME_COMPLETED;
                } else if (startDate.isAfter(today)) {
                    stateNameForSave = STATE_NAME_SCHEDULED;
                } else {
                    stateNameForSave = STATE_NAME_RUNNING;
                }
            } else {
                // 날짜 정보가 충분하지 않으면 KOPIS 상태를 사용한다.
                stateNameForSave = stateName;
            }

            Performance existing = performanceRepository
                    .findById(actualMt20id)
                    .orElse(null);

            boolean wasExisting = existing != null;
            if (existing == null) {
                Performance performance = Performance.builder()
                        .performanceId(actualMt20id).prfnm(prfnm).venue(venue)
                        .prfpdfrom(startDate).prfpdto(endDate).genrenm(genrenm)
                        .prfState(stateNameForSave).prfcast(prfcast).prfcrew(prfcrew)
                        .prfruntime(prfruntime).prfage(prfage).entrpsnmP(entrpsnmP)
                        .pcseguidance(pcseguidance).dtguidance(dtguidance).build();
                performanceRepository.saveAndFlush(performance);
            } else {
                existing.updatePerformance(prfnm, venue, startDate, endDate, genrenm,
                        stateNameForSave, prfcast, prfcrew, prfruntime, prfage,
                        entrpsnmP, pcseguidance, dtguidance);
                performanceRepository.saveAndFlush(existing);
            }

            int updated = jdbcTemplate.update(
                    "UPDATE performance SET prfplccd = ? WHERE mt20id = ? AND mt10id = ?",
                    resolvedPlaceCode, actualMt20id, TARGET_MT10ID);
            if (updated != 1) throw new IllegalStateException("prfplccd 저장 실패: 공연="
                    + actualMt20id + ", 변경 건수=" + updated);
            String savedPlaceCode = jdbcTemplate.query(
                    "SELECT prfplccd FROM performance WHERE mt20id = ? AND mt10id = ?",
                    rs -> rs.next() ? rs.getString(1) : null,
                    actualMt20id, TARGET_MT10ID);
            if (!resolvedPlaceCode.equals(savedPlaceCode)) {
                throw new IllegalStateException("prfplccd 재조회 검증 실패: 기대="
                        + resolvedPlaceCode + ", 실제=" + savedPlaceCode);
            }

// POSTER는 INTRO와 분리해서 조회 및 저장한다.
            if (!posterUrl.isBlank()) {
                PerformanceImage posterImage = performanceImageRepository
                        .findFirstByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                                actualMt20id,
                                "POSTER"
                        )
                        .orElse(null);

                if (posterImage == null) {
                    posterImage = PerformanceImage.builder()
                            .performanceId(actualMt20id)
                            .imageType("POSTER")
                            .imageUrl(posterUrl)
                            .displayOrder(1)
                            .build();
                } else {
                    posterImage.updateImageUrl(posterUrl);
                }

                performanceImageRepository.saveAndFlush(posterImage);
            }

            // 유효한 INTRO URL이 하나 이상 있을 때만 기존 INTRO 이미지를 교체한다.
            // KOPIS 응답에 styurl이 없으면 기존 INTRO 이미지는 그대로 유지한다.

// INTRO 이미지 저장 및 재조회 이력 관리
            if (!introImageUrls.isEmpty()) {

                // 기존 INTRO 이미지만 삭제하고 새 URL로 교체한다.
                // POSTER에는 영향을 주지 않는다.
                performanceImageRepository.deleteByPerformanceIdAndImageTypeIgnoreCase(
                        actualMt20id,
                        "INTRO"
                );

                List<PerformanceImage> introImages = new ArrayList<>();

                for (int i = 0; i < introImageUrls.size(); i++) {
                    PerformanceImage introImage = PerformanceImage.builder()
                            .performanceId(actualMt20id)
                            .imageType("INTRO")
                            .imageUrl(introImageUrls.get(i))
                            .displayOrder(i + 1)
                            .build();

                    introImages.add(introImage);
                }

                performanceImageRepository.saveAllAndFlush(introImages);

                if (stats != null) {
                    stats.introSaved += introImages.size();
                }

                // INTRO가 확인되었으므로 재조회 이력 제거
                clearIntroCheckStatus(actualMt20id);

                System.out.println(
                        "[INTRO 저장 성공] 공연=" + actualMt20id
                                + ", 저장 개수=" + introImages.size()
                );

            } else {

                // KOPIS 응답에 INTRO가 없더라도 기존 DB INTRO는 유지한다.
                boolean existingIntro = performanceImageRepository
                        .findFirstByPerformanceIdAndImageTypeIgnoreCaseOrderByDisplayOrderAscImageIdAsc(
                                actualMt20id,
                                "INTRO"
                        )
                        .isPresent();

                if (existingIntro) {

                    // 이미 DB에 INTRO가 있으므로 재조회 이력 제거
                    clearIntroCheckStatus(actualMt20id);

                    System.out.println(
                            "[INTRO 유지] 기존 이미지 유지: " + actualMt20id
                    );

                } else {

                    // 상세 API는 정상 응답했지만 INTRO URL이 없었던 경우
                    recordIntroMissing(actualMt20id);

                    System.out.println(
                            "[INTRO 없음] 재조회 일정 등록: " + actualMt20id
                    );
                }
            }


            Performance savedPerformance = performanceRepository.findById(actualMt20id).orElse(null);
            if (savedPerformance != null && startDate != null && endDate != null) {
                saveSchedulesFromGuidance(savedPerformance, venue, startDate, endDate, dtguidance, prfruntime);
            }
            clearFailure(actualMt20id);
            if (stats != null) {
                if (wasExisting) {
                    stats.performanceUpdated++;
                } else {
                    stats.performanceInserted++;
                }
                if (!posterUrl.isBlank()) stats.posterSaved++;
            }
            System.out.println("[공연 상세 처리 성공] " + actualMt20id + " / 상태=" + stateNameForSave
                    + " / prfplccd=" + savedPlaceCode + " / 기존=" + wasExisting);
            return DetailResult.SUCCESS;
        } catch (Exception e) {
            logException("공연 상세 파싱/DB 저장", mt20id, e);
            recordFailure(mt20id, e.getMessage());
            return DetailResult.FAILED;
        }
    }

    public synchronized boolean fetchAndSaveDetail(String cleanBaseUrl, String mt20id, String targetStateCode) {
        Map<String, String> targetVenues = new LinkedHashMap<>();
        targetVenues.put(TARGET_MT10ID, TARGET_AREA);
        requestBlocked = false;
        return processDetail(cleanBaseUrl, mt20id, "", targetVenues, null, null) == DetailResult.SUCCESS;
    }

    public synchronized boolean fetchAndSaveDetail(String cleanBaseUrl, String mt20id, String targetStateCode,
                                                    Map<String, String> targetVenues) {
        requestBlocked = false;
        return processDetail(cleanBaseUrl, mt20id, "", targetVenues, null, null) == DetailResult.SUCCESS;
    }

    private int saveSchedulesFromGuidance(Performance performance, Venue venue, LocalDate startDate,
                                          LocalDate endDate, String dtguidance, String runtimeText) {
        if (dtguidance == null || dtguidance.isBlank() || startDate.isAfter(endDate)) return 0;
        Integer runtimeMinutes = parseRuntimeMinutes(runtimeText);
        if (runtimeMinutes == null || runtimeMinutes <= 0) return 0;
        Map<DayOfWeek, List<LocalTime>> weeklyTimes = parseGuidanceTimes(dtguidance);
        if (weeklyTimes.isEmpty()) return 0;
        List<PerformanceSchedule> existingSchedules = scheduleRepository
                .findByPerformance_PerformanceIdAndStartAtBetween(performance.getPerformanceId(),
                        startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay().minusNanos(1));
        Set<LocalDateTime> existingStarts = new HashSet<>();
        for (PerformanceSchedule item : existingSchedules) existingStarts.add(item.getStartAt());
        int saved = 0;
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            List<LocalTime> times = weeklyTimes.get(date.getDayOfWeek());
            if (times == null) continue;
            for (LocalTime time : times) {
                LocalDateTime startAt = date.atTime(time);
                if (existingStarts.contains(startAt)) continue;
                PerformanceSchedule schedule = PerformanceSchedule.builder()
                        .performance(performance).venue(venue).startAt(startAt)
                        .endAt(startAt.plusMinutes(runtimeMinutes)).status("SCHEDULED").build();
                scheduleRepository.save(schedule);
                existingStarts.add(startAt);
                saved++;
            }
        }
        if (saved > 0) scheduleRepository.flush();
        System.out.println("[회차 저장 완료] 공연=" + performance.getPerformanceId() + ", 신규=" + saved);
        return saved;
    }

    private Map<DayOfWeek, List<LocalTime>> parseGuidanceTimes(String guidance) {
        Map<DayOfWeek, List<LocalTime>> result = new HashMap<>();
        String normalized = guidance.replace('（', '(').replace('）', ')')
                .replace('，', ',').replace('：', ':').replaceAll("\\s+", " ").trim();
        Matcher matcher = Pattern.compile("([^,;]+?)\\s*\\(([^()]*)\\)").matcher(normalized);
        while (matcher.find()) {
            Set<DayOfWeek> days = parseDays(matcher.group(1));
            List<LocalTime> times = parseTimes(matcher.group(2));
            if (days.isEmpty() || times.isEmpty()) continue;
            for (DayOfWeek day : days) {
                List<LocalTime> values = result.computeIfAbsent(day, key -> new ArrayList<>());
                for (LocalTime time : times) if (!values.contains(time)) values.add(time);
                values.sort(Comparator.naturalOrder());
            }
        }
        return result;
    }

    private Set<DayOfWeek> parseDays(String text) {
        Set<DayOfWeek> days = new HashSet<>();
        Map<String, DayOfWeek> map = Map.of("월", DayOfWeek.MONDAY, "화", DayOfWeek.TUESDAY,
                "수", DayOfWeek.WEDNESDAY, "목", DayOfWeek.THURSDAY, "금", DayOfWeek.FRIDAY,
                "토", DayOfWeek.SATURDAY, "일", DayOfWeek.SUNDAY);
        String compact = text.replaceAll("\\s+", "");
        if (compact.contains("매일")) {
            days.addAll(map.values());
            return days;
        }
        if (compact.contains("평일")) {
            days.addAll(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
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
        while (individual.find()) days.add(map.get(individual.group(1)));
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

    private void recordFailure(String mt20id, String errorMessage) {
        try {
            String error = errorMessage == null ? "원인을 확인할 수 없는 오류" : errorMessage;
            if (error.length() > 60000) error = error.substring(0, 60000);
            String sql = "INSERT INTO kopis_ingest_failure "
                    + "(mt20id, retry_count, last_error, last_failed_at, next_retry_at) "
                    + "VALUES (?, 1, ?, NOW(), DATE_ADD(NOW(), INTERVAL 10 MINUTE)) "
                    + "ON DUPLICATE KEY UPDATE "
                    + "retry_count = retry_count + 1, last_error = VALUES(last_error), "
                    + "last_failed_at = NOW(), "
                    + "next_retry_at = CASE WHEN retry_count >= " + MAX_FAILURE_RETRIES
                    + " THEN NULL ELSE DATE_ADD(NOW(), INTERVAL 10 MINUTE) END";
            jdbcTemplate.update(sql, mt20id, error);
            System.err.println("[실패 이력 저장] " + mt20id);
        } catch (Exception e) {
            logException("실패 이력 저장", mt20id, e);
        }
    }

    private void clearFailure(String mt20id) {
        try {
            jdbcTemplate.update("DELETE FROM kopis_ingest_failure WHERE mt20id = ?", mt20id);
        } catch (Exception e) {
            logException("실패 이력 삭제", mt20id, e);
        }
    }

    private void retryFailedDetails(
            String base,
            Map<String, String> targetVenues,
            Set<String> allowedPlaceCodes,
            RunStats stats,
            Set<String> processedIds,
            Set<String> detailRequestedIds
    ) {
        List<String> failedIds;

        try {
            String sql = "SELECT mt20id FROM kopis_ingest_failure "
                    + "WHERE (next_retry_at IS NULL OR next_retry_at <= NOW()) "
                    + "AND retry_count < " + MAX_FAILURE_RETRIES + " "
                    + "ORDER BY last_failed_at ASC LIMIT " + MAX_RETRY_PER_RUN;

            failedIds = jdbcTemplate.queryForList(sql, String.class);

        } catch (Exception e) {
            stats.unexpectedErrors++;
            logException("실패 공연 목록 조회", "kopis_ingest_failure", e);
            return;
        }

        System.out.println("[실패 공연 재시도 대상] " + failedIds.size());

        for (String mt20id : failedIds) {
            if (requestBlocked) break;

            // 실패 이력 재시도와 일반 목록 조회 간 중복 방지
            if (!processedIds.add(mt20id)) {
                continue;
            }

            // 실제 상세 API 호출 대상 기록
            detailRequestedIds.add(mt20id);

            stats.retryAttempted++;
            stats.detailRequests++;

            DetailResult result = processDetail(
                    base,
                    mt20id,
                    "",
                    targetVenues,
                    allowedPlaceCodes,
                    stats
            );

            updateStatsForDetail(stats, result, true);

            if (requestBlocked) break;
        }
    }

    public void fetchAndSaveByStateOnly(String targetStateCode, int targetCount) {
        System.out.println("[호환 메서드] fetchAndSaveByStateOnly; 전달 상태=" + targetStateCode
                + ", 목표 건수=" + targetCount);
        fetchAndSaveArtsCenterPerformances();
    }

    public int updateCompletedPerformances() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

        try {
            int updated = jdbcTemplate.update("""
                UPDATE performance
                SET prfstate = CASE
                    WHEN prfpdto < ? THEN ?
                    WHEN prfpdfrom > ? THEN ?
                    ELSE ?
                END
                WHERE mt10id = ?
                  AND prfpdfrom IS NOT NULL
                  AND prfpdto IS NOT NULL
                  AND (
                      prfstate IS NULL
                      OR prfstate <> CASE
                          WHEN prfpdto < ? THEN ?
                          WHEN prfpdfrom > ? THEN ?
                          ELSE ?
                      END
                  )
                """,
                    java.sql.Date.valueOf(today),
                    STATE_NAME_COMPLETED,
                    java.sql.Date.valueOf(today),
                    STATE_NAME_SCHEDULED,
                    STATE_NAME_RUNNING,
                    TARGET_MT10ID,

                    java.sql.Date.valueOf(today),
                    STATE_NAME_COMPLETED,
                    java.sql.Date.valueOf(today),
                    STATE_NAME_SCHEDULED,
                    STATE_NAME_RUNNING
            );

            System.out.println(
                    "[공연 상태 갱신] 기준일=" + today
                            + ", 변경 건수=" + updated
            );

            return updated;

        } catch (Exception e) {
            logException("공연 상태 갱신", TARGET_MT10ID, e);
            return 0;
        }
    }

    public void fetchAndScopeSync() {
        System.out.println("[호환 메서드 호출] fetchAndScopeSync");
        fetchAndSaveArtsCenterPerformances();
    }

    private boolean isPerformanceChanged(
            String mt20id,
            String listName,
            String listStartDate,
            String listEndDate
    ) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    """
                    SELECT prfnm, prfpdfrom, prfpdto
                    FROM performance
                    WHERE mt20id = ?
                      AND mt10id = ?
                    """,
                    mt20id,
                    TARGET_MT10ID
            );

            // DB에 없는 공연은 신규 공연이다.
            if (rows.isEmpty()) {
                return true;
            }

            Map<String, Object> row = rows.get(0);

            String dbName = Objects.toString(row.get("prfnm"), "").trim();
            LocalDate dbStartDate = toLocalDate(row.get("prfpdfrom"));
            LocalDate dbEndDate = toLocalDate(row.get("prfpdto"));

            LocalDate apiStartDate = parseDate(listStartDate);
            LocalDate apiEndDate = parseDate(listEndDate);

            // 목록 응답의 핵심 값이 누락되면 변경 여부를 확정할 수 없다.
            // 안전하게 상세 API를 호출한다.
            if (listName == null || listName.isBlank()
                    || apiStartDate == null || apiEndDate == null) {
                return true;
            }

            return !dbName.equals(listName.trim())
                    || !Objects.equals(dbStartDate, apiStartDate)
                    || !Objects.equals(dbEndDate, apiEndDate);

        } catch (Exception e) {
            logException("기존 공연 변경 여부 확인", mt20id, e);

            // DB 비교에 실패하면 상세 조회를 생략하지 않는다.
            return true;
        }
    }

    /**
     * INTRO 누락 공연의 재조회 가능 여부를 확인한다.
     *
     * 이력이 없으면 최초 조회 대상으로 판단한다.
     * 이력이 있으면 next_check_at이 지난 경우에만 재조회한다.
     */
    private boolean isIntroRetryDue(String mt20id) {
        Integer waitingCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM kopis_intro_sync_status
                WHERE mt20id = ?
                  AND next_check_at > NOW()
                """,
                Integer.class,
                mt20id
        );

        return waitingCount == null || waitingCount == 0;
    }

    /**
     * 상세 API를 정상 호출했지만 INTRO URL이 없었던 경우 기록한다.
     *
     * 최초 확인: 7일 후
     * 두 번째 확인: 30일 후
     * 세 번째 이후: 90일 후
     */
    private void recordIntroMissing(String mt20id) {
        jdbcTemplate.update(
                """
                INSERT INTO kopis_intro_sync_status (
                    mt20id,
                    attempt_count,
                    last_checked_at,
                    next_check_at,
                    last_result
                )
                VALUES (
                    ?,
                    1,
                    NOW(),
                    DATE_ADD(NOW(), INTERVAL 7 DAY),
                    'NO_INTRO'
                )
                ON DUPLICATE KEY UPDATE
                    next_check_at = CASE
                        WHEN attempt_count = 1
                            THEN DATE_ADD(NOW(), INTERVAL 30 DAY)
                        ELSE DATE_ADD(NOW(), INTERVAL 90 DAY)
                    END,
                    attempt_count = attempt_count + 1,
                    last_checked_at = NOW(),
                    last_result = 'NO_INTRO'
                """,
                mt20id
        );

        System.out.println(
                "[INTRO 재조회 대기 등록] 공연=" + mt20id
        );
    }

    /**
     * INTRO를 발견했거나 더 이상 재조회가 필요하지 않을 때 이력을 삭제한다.
     */
    private void clearIntroCheckStatus(String mt20id) {
        jdbcTemplate.update(
                "DELETE FROM kopis_intro_sync_status WHERE mt20id = ?",
                mt20id
        );
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }

        if (value instanceof LocalDate date) {
            return date;
        }

        return LocalDate.parse(value.toString());
    }
}
