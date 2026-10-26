package kr.co.ticketon.admin.service;

import kr.co.ticketon.admin.dto.AdminCountRow;
import kr.co.ticketon.admin.dto.AdminSalesRow;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.PerformanceRank;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.ShareItem;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.Summary;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.TrendItem;
import kr.co.ticketon.admin.constant.AdminStatsUnit;
import kr.co.ticketon.admin.repository.AdminBookingRepository;
import kr.co.ticketon.admin.repository.AdminBookingSeatRepository;
import kr.co.ticketon.admin.repository.AdminPaymentRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import kr.co.ticketon.payment.entity.PaymentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminSalesStatsService {

    private static final int DEFAULT_DAYS = 7;       // 기간을 안 고르면 최근 7일
    private static final int MAX_DAY_RANGE = 366;
    private static final int MAX_MONTH_RANGE = 36;
    private static final int MAX_TOP = 20;
    private static final String NO_GENRE = "미분류";
    private static final String NO_METHOD = "UNKNOWN";

    /* 매출에 포함할 결제: 결제 완료 + 결제 후 환불된 건 (대시보드와 같은 기준) */
    private static final List<PaymentStatus> PAID_STATUSES =
            List.of(PaymentStatus.PAID, PaymentStatus.REFUNDED);

    private final AdminPaymentRepository paymentRepository;
    private final AdminBookingRepository bookingRepository;
    private final AdminBookingSeatRepository bookingSeatRepository;

    public AdminSalesStatsResponse getSalesStats(LocalDate from, LocalDate to, AdminStatsUnit unit, int top) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1);
        AdminStatsUnit statsUnit = unit != null ? unit : AdminStatsUnit.DAY;
        validate(start, end, statsUnit);
        int limit = Math.min(Math.max(top, 1), MAX_TOP);

        LocalDateTime fromTime = start.atStartOfDay();
        LocalDateTime toTime = end.plusDays(1).atStartOfDay(); // end 날짜 하루 전체 포함

        // 쿼리 3번: 결제 목록 / 확정 예매 좌석 수 / 취소 건수
        List<AdminSalesRow> rows = paymentRepository.findSalesRowsBetween(PAID_STATUSES, fromTime, toTime);
        Map<Long, Long> seatCounts = confirmedSeatCounts(rows);
        long cancelled = bookingRepository.countCancelledBetween(BookingStatus.CANCELLED, fromTime, toTime);

        Summary summary = summary(rows, seatCounts, cancelled);

        return new AdminSalesStatsResponse(
                start, end, statsUnit,
                summary,
                trend(rows, start, end, statsUnit),
                topPerformances(rows, seatCounts, limit),
                shares(rows, r -> hasText(r.genre()) ? r.genre() : NO_GENRE, summary.netAmount()),
                shares(rows, r -> hasText(r.paymentMethod()) ? r.paymentMethod() : NO_METHOD, summary.netAmount())
        );
    }

    // ===================== 검증 =====================

    private void validate(LocalDate start, LocalDate end, AdminStatsUnit unit) {
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (unit == AdminStatsUnit.DAY && ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAY_RANGE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (unit == AdminStatsUnit.MONTH
                && ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(end)) + 1 > MAX_MONTH_RANGE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    // ===================== 좌석 수 =====================

    /* 확정(CONFIRMED) 예매의 예매별 좌석 수. 판매 좌석 = 지금 확정 상태인 예매의 좌석 */
    private Map<Long, Long> confirmedSeatCounts(List<AdminSalesRow> rows) {
        List<Long> confirmedIds = rows.stream()
                .filter(r -> r.bookingStatus() == BookingStatus.CONFIRMED)
                .map(AdminSalesRow::bookingId)
                .distinct()
                .toList();
        if (confirmedIds.isEmpty()) {
            return Map.of(); // 빈 목록으로 in 쿼리를 보내지 않도록
        }
        return bookingSeatRepository.countByBookingIds(confirmedIds).stream()
                .collect(Collectors.toMap(AdminCountRow::id, AdminCountRow::count));
    }

    /* 예매 id 목록의 좌석 수 합계 (같은 예매가 여러 번 나와도 한 번만 셈) */
    private long seatSum(List<AdminSalesRow> rows, Map<Long, Long> seatCounts) {
        return rows.stream()
                .map(AdminSalesRow::bookingId)
                .distinct()
                .mapToLong(id -> seatCounts.getOrDefault(id, 0L))
                .sum();
    }

    private long distinctBookings(List<AdminSalesRow> rows) {
        return rows.stream().map(AdminSalesRow::bookingId).distinct().count();
    }

    private long netSum(List<AdminSalesRow> rows) {
        return rows.stream().mapToLong(AdminSalesRow::net).sum();
    }

    // ===================== 요약 =====================

    private Summary summary(List<AdminSalesRow> rows, Map<Long, Long> seatCounts, long cancelled) {
        long gross = rows.stream().mapToLong(AdminSalesRow::gross).sum();
        long refund = rows.stream().mapToLong(AdminSalesRow::refund).sum();
        long refundPending = rows.stream()
                .filter(AdminSalesRow::refundPending)
                .mapToLong(AdminSalesRow::gross)
                .sum();
        long paidBookings = distinctBookings(rows);

        return new Summary(
                gross, refund, gross - refund, refundPending, paidBookings,
                seatSum(rows, seatCounts),
                cancelled,
                paidBookings == 0 ? 0 : gross / paidBookings);
    }

    // ===================== 추이 =====================

    /* 일별(2026-10-26) 또는 월별(2026-10)로 묶고, 매출 없는 날(월)도 0으로 채운다 → 차트 x축이 끊기지 않음 */
    private List<TrendItem> trend(List<AdminSalesRow> rows, LocalDate start, LocalDate end, AdminStatsUnit unit) {
        Function<AdminSalesRow, String> labelOf = unit == AdminStatsUnit.MONTH
                ? r -> YearMonth.from(r.paidAt()).toString()
                : r -> r.paidAt().toLocalDate().toString();
        Map<String, List<AdminSalesRow>> byLabel = rows.stream().collect(Collectors.groupingBy(labelOf));

        List<String> labels = new ArrayList<>();
        if (unit == AdminStatsUnit.MONTH) {
            for (YearMonth ym = YearMonth.from(start); !ym.isAfter(YearMonth.from(end)); ym = ym.plusMonths(1)) {
                labels.add(ym.toString());
            }
        } else {
            for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
                labels.add(d.toString());
            }
        }

        List<TrendItem> result = new ArrayList<>();
        for (String label : labels) {
            List<AdminSalesRow> list = byLabel.getOrDefault(label, List.of());
            long gross = list.stream().mapToLong(AdminSalesRow::gross).sum();
            long refund = list.stream().mapToLong(AdminSalesRow::refund).sum();
            result.add(new TrendItem(label, gross, refund, gross - refund, distinctBookings(list)));
        }
        return result;
    }

    // ===================== 공연 순위 =====================

    private List<PerformanceRank> topPerformances(List<AdminSalesRow> rows, Map<Long, Long> seatCounts, int limit) {
        Map<String, List<AdminSalesRow>> byPerformance = rows.stream()
                .collect(Collectors.groupingBy(AdminSalesRow::performanceId, LinkedHashMap::new, Collectors.toList()));

        // 순매출 많은 순 → 같으면 예매 건수 많은 순
        List<List<AdminSalesRow>> sorted = byPerformance.values().stream()
                .sorted(Comparator.comparingLong((List<AdminSalesRow> list) -> netSum(list)).reversed()
                        .thenComparing(Comparator.comparingLong((List<AdminSalesRow> list) -> distinctBookings(list)).reversed()))
                .limit(limit)
                .toList();

        List<PerformanceRank> result = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            List<AdminSalesRow> list = sorted.get(i);
            AdminSalesRow first = list.get(0);
            result.add(new PerformanceRank(
                    i + 1,
                    first.performanceId(),
                    first.performanceName(),
                    first.genre(),
                    netSum(list),
                    distinctBookings(list),
                    seatSum(list, seatCounts)));
        }
        return result;
    }

    // ===================== 비율 (장르별 / 결제수단별) =====================

    private List<ShareItem> shares(List<AdminSalesRow> rows, Function<AdminSalesRow, String> keyOf, long totalNet) {
        Map<String, List<AdminSalesRow>> grouped = rows.stream()
                .collect(Collectors.groupingBy(keyOf, LinkedHashMap::new, Collectors.toList()));

        return grouped.entrySet().stream()
                .map(e -> {
                    long net = netSum(e.getValue());
                    double ratio = totalNet == 0 ? 0 : Math.round(net * 1000.0 / totalNet) / 10.0; // 소수 첫째 자리
                    return new ShareItem(e.getKey(), net, distinctBookings(e.getValue()), ratio);
                })
                .sorted(Comparator.comparingLong(ShareItem::netAmount).reversed())
                .toList();
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}