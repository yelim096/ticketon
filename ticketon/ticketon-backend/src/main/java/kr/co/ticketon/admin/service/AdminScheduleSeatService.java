package kr.co.ticketon.admin.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import kr.co.ticketon.admin.dto.AdminScheduleGradePrice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.dto.AdminSeatGradeCount;
import kr.co.ticketon.admin.dto.AdminSeatPriceResponse;
import kr.co.ticketon.admin.repository.AdminScheduleSeatRepository;
import kr.co.ticketon.admin.repository.AdminVenueSeatRepository;
import kr.co.ticketon.admin.util.SeatPriceParser;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.performance.entity.Performance;
import kr.co.ticketon.seat.entity.ScheduleSeatStatus;
import kr.co.ticketon.admin.constant.ScheduleStatusConst;
import kr.co.ticketon.schedule.entity.PerformanceSchedule;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 회차 좌석(schedule_seat) 생성·판매 중지.
 *
 * 회차를 등록하면 그 공연의 세부 공연장 좌석(venue_seat) 중 사용 중인 좌석을 전부 회차 좌석으로 만든다.
 *   1) 어느 세부 공연장인가 : 공연의 장소 코드(performance.prfplccd = mt13id) → 없으면 공연시설 안에서 좌석 있는 홀이 하나뿐일 때 그 홀
 *   2) 등급별 가격         : 관리자가 화면에서 입력한 값 > 공연 가격 안내(pcseguidance)에서 읽은 값 > "전석" 가격
 *                            → 그래도 가격이 없는 등급이 있으면 등록을 막는다 (0원 좌석이 만들어지는 것 방지)
 *
 * 좌석 데이터(venue_seat·schedule_seat 엔티티)는 박지민 님 담당 → 엔티티는 수정하지 않고,
 * 생성은 INSERT ... SELECT 로 한다.
 *   예술의전당 오페라극장은 좌석이 2천 석이 넘어서, 엔티티를 하나씩 save 하면 회차 1개에 INSERT 2천 번 + 일괄 등록이면 수만 번이 된다.
 *   INSERT ... SELECT 는 "회차 × 등급" 마다 1번 (회차 1개, 등급 4개 → 4번) 이라 훨씬 빠르다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminScheduleSeatService {

    /* 한 등급 가격의 최대값 (입력 실수 방지 — 0 하나 더 붙이는 경우) */
    public static final long MAX_PRICE = 10_000_000L;

    // 등급 하나의 좌석을 회차 좌석으로 복사. 컬럼 순서·기본값은 ScheduleSeat 엔티티 생성자와 같게 (AVAILABLE, version 0)
    private static final String INSERT_SEATS_SQL = """
            INSERT INTO schedule_seat (schedule_id, venue_seat_id, seat_grade, price, status, created_at, updated_at, version)
            SELECT ?, vs.venue_seat_id, vs.seat_grade, ?, 'AVAILABLE', NOW(3), NOW(6), 0
            FROM venue_seat vs
            WHERE vs.venue_id = ? AND vs.is_active = b'1' AND vs.seat_grade = ?
            """;

    private final AdminVenueSeatRepository venueSeatRepository;
    private final AdminScheduleSeatRepository scheduleSeatRepository;
    private final JdbcTemplate jdbcTemplate;

    /*
     * 좌석 만들 준비 결과.
     * placeId == null 이면 좌석 정보가 없는 공연장 → 좌석 없이 회차만 등록 (기존 동작과 같음)
     * prices 의 키는 venue_seat.seat_grade 원래 값 (예: "VIP")
     */
    public record SeatPlan(String placeId, Map<String, Long> prices) {

        static final SeatPlan NONE = new SeatPlan(null, Map.of());

        public boolean hasSeats() {
            return placeId != null && !prices.isEmpty();
        }
    }

    // ===================== 회차 등록 화면용 미리보기 =====================

    public AdminSeatPriceResponse preview(Performance performance) {
        String guidance = performance.getPcseguidance();
        String placeId = resolvePlaceId(performance);
        if (placeId == null) {
            return AdminSeatPriceResponse.noSeats(guidance);
        }

        Map<String, Long> parsed = SeatPriceParser.parse(guidance);
        List<AdminSeatGradeCount> counts = venueSeatRepository.countActiveByGrade(placeId);

        List<AdminSeatPriceResponse.Grade> grades = counts.stream()
                .map(c -> new AdminSeatPriceResponse.Grade(c.grade(), c.seatCount(), autoPrice(parsed, c.grade())))
                .toList();
        long total = counts.stream().mapToLong(AdminSeatGradeCount::seatCount).sum();
        String placeName = venueSeatRepository.findPlaceName(placeId).orElse(placeId);

        return new AdminSeatPriceResponse(placeId, placeName, guidance, total, grades);
    }

    // ===================== 회차 저장 전: 홀·가격 확정 =====================

    /*
     * requestedPrices: 화면에서 관리자가 입력한 { 등급 : 가격 } (없으면 null). 등급 이름은 "VIP석"·"vip" 처럼 와도 된다
     * 가격이 정해지지 않은 등급이 있으면 SEAT_PRICE_REQUIRED (어느 등급인지 메시지에 담음)
     */
    public SeatPlan plan(Performance performance, Map<String, Long> requestedPrices) {
        String placeId = resolvePlaceId(performance);
        if (placeId == null) {
            return SeatPlan.NONE;
        }

        Map<String, Long> requested = new HashMap<>();
        if (requestedPrices != null) {
            requestedPrices.forEach((grade, price) -> {
                if (price != null) {
                    requested.put(SeatPriceParser.normalize(grade), price);
                }
            });
        }
        Map<String, Long> parsed = SeatPriceParser.parse(performance.getPcseguidance());

        Map<String, Long> prices = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (AdminSeatGradeCount count : venueSeatRepository.countActiveByGrade(placeId)) {
            String grade = count.grade();
            Long price = requested.get(SeatPriceParser.normalize(grade));
            if (price == null) {
                price = autoPrice(parsed, grade);
            }
            if (price == null) {
                missing.add(grade);
            } else if (price < 0 || price > MAX_PRICE) {
                throw BusinessException.withArgs(ErrorCode.SEAT_PRICE_INVALID, grade, MAX_PRICE);
            } else {
                prices.put(grade, price);
            }
        }
        if (!missing.isEmpty()) {
            throw BusinessException.withArgs(ErrorCode.SEAT_PRICE_REQUIRED, String.join(", ", missing));
        }
        return new SeatPlan(placeId, prices);
    }

    // ===================== 회차 저장 후: 좌석 만들기 =====================

    /*
     * 회차마다, 등급마다 INSERT ... SELECT 1번.
     * 호출하는 쪽 트랜잭션 안에서 실행된다 → 좌석 생성이 실패하면 회차 저장도 같이 취소됨
     * (JPA 로 저장한 회차가 DB 에 먼저 들어가 있어야 하므로, 부르기 전에 flush 할 것)
     *
     * batchUpdate 를 쓰지 않는 이유:
     *   MariaDB 드라이버(3.x)는 batchUpdate 를 bulk 프로토콜로 보내는데, 이 프로토콜은 INSERT ... SELECT 를 지원하지 않는다
     *   ("This command is not supported in the prepared statement protocol yet" → 500)
     *   문장 수가 "회차 × 등급" (회차 1개·등급 4개면 4번)이라 한 번씩 보내도 충분히 빠르다
     *   (좌석 2천 개를 한 문장으로 넣는 건 그대로라, 좌석마다 INSERT 하는 것보다 훨씬 적다)
     */
    @Transactional
    public void createSeats(List<Long> scheduleIds, SeatPlan plan) {
        if (!plan.hasSeats() || scheduleIds.isEmpty()) {
            return;
        }
        for (Long scheduleId : scheduleIds) {
            plan.prices().forEach((grade, price) ->
                    jdbcTemplate.update(INSERT_SEATS_SQL, scheduleId, price, plan.placeId(), grade));
        }
    }

    // ===================== 회차 취소: 좌석 판매 중지 =====================

    /*
     * 취소한 회차의 판매 가능·(만료된) 선점 좌석을 BLOCKED 로.
     * 회차 취소는 예매·유효한 선점이 없을 때만 되므로 BOOKED 좌석은 없다.
     * 박지민 님 선점 로직은 AVAILABLE(또는 만료된 HELD) 좌석만 선점하므로 BLOCKED 좌석은 더 이상 팔리지 않는다
     */
    @Transactional
    public int blockSeats(Long scheduleId) {
        return scheduleSeatRepository.blockSeats(
                scheduleId,
                ScheduleSeatStatus.BLOCKED,
                List.of(ScheduleSeatStatus.AVAILABLE, ScheduleSeatStatus.HELD),
                LocalDateTime.now());
    }

    // ===================== 내부 메서드 =====================

    /*
     * 좌석을 만들 세부 공연장.
     *  - 공연 장소 코드(prfplccd)가 이 공연시설의 세부 공연장이면 → 그 홀 (좌석 정보가 없는 홀이면 null = 좌석 없이 등록)
     *  - 장소 코드가 없으면 → 공연시설 안에서 좌석 있는 홀이 0개면 null, 1개면 그 홀, 2개 이상이면 어느 홀인지 몰라서 등록 불가
     */
    private String resolvePlaceId(Performance performance) {
        String venueId = performance.getVenue().getVenueId();
        List<String> seated = venueSeatRepository.findSeatedPlaceIds(venueId);

        String code = performance.getPrfplccd() == null ? "" : performance.getPrfplccd().trim();
        if (!code.isEmpty() && venueSeatRepository.findPlaceIds(venueId).contains(code)) {
            return seated.contains(code) ? code : null;
        }

        if (seated.isEmpty()) {
            return null;
        }
        if (seated.size() == 1) {
            return seated.get(0);
        }
        throw new BusinessException(ErrorCode.SEAT_PLACE_UNKNOWN);
    }

    /* 가격 안내에서 읽은 등급 가격 → 없으면 "전석" 가격 → 없으면 null */
    private Long autoPrice(Map<String, Long> parsed, String grade) {
        Long price = parsed.get(SeatPriceParser.normalize(grade));
        return price != null ? price : parsed.get(SeatPriceParser.ALL);
    }
    // ===================== 같은 홀 시간 겹침 검사 =====================

    /*
     * 같은 홀(세부 공연장)에 시간이 겹치는 다른 회차가 있으면 SCHEDULE_PLACE_OVERLAP.
     * 같은 공연끼리의 겹침은 AdminScheduleRepository.existsOverlap 이 따로 검사하고,
     * 여기서는 "다른 공연이 같은 홀을 그 시간에 쓰는지"를 본다 (좌석이 있는 회차만 판단 가능)
     */
    public void validatePlaceFree(String placeId, LocalDateTime startAt, LocalDateTime endAt, Long excludeScheduleId) {
        if (placeId == null) {
            return;
        }
        if (!findOverlapInPlace(placeId, startAt, endAt, excludeScheduleId).isEmpty()) {
            String placeName = venueSeatRepository.findPlaceName(placeId).orElse(placeId);
            throw BusinessException.withArgs(ErrorCode.SCHEDULE_PLACE_OVERLAP, placeName);
        }
    }

    /* 기간 안에서 그 홀을 쓰는 회차 목록 (일괄 등록: 쿼리 1번으로 가져와서 날짜마다 메모리에서 비교) */
    public List<PerformanceSchedule> findOverlapInPlace(String placeId, LocalDateTime startAt, LocalDateTime endAt,
                                                        Long excludeScheduleId) {
        if (placeId == null) {
            return List.of();
        }
        return scheduleSeatRepository.findOverlapInPlace(
                placeId, startAt, endAt, ScheduleStatusConst.CANCELLED, excludeScheduleId);
    }

    /* 회차 수정용: 이미 만들어진 좌석으로 그 회차의 홀을 찾는다 (좌석 없는 회차면 null → 홀 검사 안 함) */
    public String placeOfSchedule(Long scheduleId) {
        List<String> placeIds = scheduleSeatRepository.findPlaceIdsOfSchedule(scheduleId);
        return placeIds.isEmpty() ? null : placeIds.get(0);
    }

    // ===================== 회차 수정: 등급별 가격 =====================

    /*
     * 회차 수정 화면: 이 회차 좌석의 등급별 좌석 수 + 지금 가격.
     * 화면의 SeatPriceFields 를 그대로 쓰도록 등록 화면과 같은 모양(AdminSeatPriceResponse)으로 준다
     *   autoPrice 자리에 "지금 가격" (등급 안에서 가격이 섞여 있으면 null → 화면에서 빈칸)
     */
    public AdminSeatPriceResponse currentPrices(Long scheduleId, String priceGuidance) {
        List<AdminScheduleGradePrice> rows = scheduleSeatRepository.findGradePrices(scheduleId);
        if (rows.isEmpty()) {
            return AdminSeatPriceResponse.noSeats(priceGuidance);
        }

        List<AdminSeatPriceResponse.Grade> grades = rows.stream()
                .map(r -> new AdminSeatPriceResponse.Grade(
                        r.grade(),
                        r.seatCount(),
                        r.minPrice().compareTo(r.maxPrice()) == 0 ? r.minPrice().longValue() : null))
                .toList();
        long total = rows.stream().mapToLong(AdminScheduleGradePrice::seatCount).sum();
        String placeId = placeOfSchedule(scheduleId);
        String placeName = venueSeatRepository.findPlaceName(placeId).orElse(placeId);

        return new AdminSeatPriceResponse(placeId, placeName, priceGuidance, total, grades);
    }

    /*
     * 회차 수정: 요청에 담긴 등급만 가격을 바꾼다 (호출하는 쪽 트랜잭션 안 → 실패하면 시간 수정도 취소).
     * 등급 이름은 등록과 같이 "VIP석"·"vip" 로 와도 된다. 이 회차에 없는 등급은 무시
     */
    @Transactional
    public void updatePrices(Long scheduleId, Map<String, Long> requestedPrices) {
        if (requestedPrices == null || requestedPrices.isEmpty()) {
            return;
        }

        // { 비교용 이름 : 실제 seat_grade 값 }
        Map<String, String> gradeByKey = new HashMap<>();
        for (AdminScheduleGradePrice row : scheduleSeatRepository.findGradePrices(scheduleId)) {
            gradeByKey.put(SeatPriceParser.normalize(row.grade()), row.grade());
        }

        // 먼저 전부 검사하고 나서 바꾼다 (중간에 막혀서 일부 등급만 UPDATE 쿼리가 나가는 일이 없게)
        Map<String, Long> changes = new LinkedHashMap<>();
        requestedPrices.forEach((requestedGrade, price) -> {
            String grade = gradeByKey.get(SeatPriceParser.normalize(requestedGrade));
            if (grade == null || price == null) {
                return;
            }
            if (price < 0 || price > MAX_PRICE) {
                throw BusinessException.withArgs(ErrorCode.SEAT_PRICE_INVALID, grade, MAX_PRICE);
            }
            changes.put(grade, price);
        });

        LocalDateTime now = LocalDateTime.now();
        changes.forEach((grade, price) -> scheduleSeatRepository.updatePrice(
                scheduleId, grade, BigDecimal.valueOf(price), ScheduleSeatStatus.BOOKED, now));
    }
}