package kr.co.ticketon.admin.service;

import kr.co.ticketon.admin.dto.AdminDailyStat;
import kr.co.ticketon.admin.dto.AdminGenreStat;
import kr.co.ticketon.admin.dto.AdminPaymentRow;
import kr.co.ticketon.admin.dto.AdminRecentBookingResponse;
import kr.co.ticketon.admin.dto.DashboardResponse;
import kr.co.ticketon.admin.repository.AdminBookingRepository;
import kr.co.ticketon.admin.repository.AdminPaymentRepository;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.member.entity.MemberStatus;
import kr.co.ticketon.member.repository.MemberRepository;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.support.dto.AdminInquiryResponse;
import kr.co.ticketon.support.entity.InquiryStatus;
import kr.co.ticketon.support.repository.InquiryRepository;
import kr.co.ticketon.admin.dto.AdminBadgeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final int RECENT_SIZE = 5;
    private static final int CHART_DAYS = 7;      // 차트 기간: 6일 전 ~ 오늘
    private static final int TOP_GENRES = 5;      // 장르 차트: 상위 5개 + 기타
    private static final String OTHER_GENRE = "기타";

    /*
     * 매출에 포함할 상태: 결제 완료 + 결제 후 환불된 건.
     * 금액은 순매출(결제금액 - 환불금액)로 계산 → 전액 환불된 건은 0원, 부분 환불은 수수료만 남는다
     * (매출 통계 화면의 순매출과 같은 기준)
     */
    private static final List<PaymentStatus> PAID_STATUSES =
            List.of(PaymentStatus.PAID, PaymentStatus.REFUNDED);

    private final MemberRepository memberRepository;
    private final InquiryRepository inquiryRepository;
    private final AdminBookingRepository bookingRepository;
    private final AdminPaymentRepository paymentRepository;

    public DashboardResponse getDashboard() {
        LocalDate today = LocalDate.now();
        LocalDateTime startOfToday = today.atStartOfDay();                  // 오늘 0시
        LocalDateTime startOfTomorrow = today.plusDays(1).atStartOfDay();   // 내일 0시
        LocalDateTime startOfYesterday = today.minusDays(1).atStartOfDay(); // 어제 0시

        // ===== 예매 =====
        long todayBookings = bookingRepository.countCreatedBetween(
                BookingStatus.CONFIRMED, startOfToday, startOfTomorrow);
        long yesterdayBookings = bookingRepository.countCreatedBetween(
                BookingStatus.CONFIRMED, startOfYesterday, startOfToday);

        // ===== 결제 =====
        long todayPayment = paymentRepository
                .sumPaidAmountBetween(PAID_STATUSES, startOfToday, startOfTomorrow).longValue();
        long yesterdayPayment = paymentRepository
                .sumPaidAmountBetween(PAID_STATUSES, startOfYesterday, startOfToday).longValue();

        // ===== 취소·환불 =====
        long todayCancelled = bookingRepository.countCancelledBetween(
                BookingStatus.CANCELLED, startOfToday, startOfTomorrow);
        long refundPending = bookingRepository.countRefundPending(
                BookingStatus.CANCELLED, PaymentStatus.PAID);

        // ===== 최근 목록 =====
        List<AdminInquiryResponse> recentInquiries = inquiryRepository
                .findAllByOrderByIdDesc(PageRequest.of(0, RECENT_SIZE))
                .map(AdminInquiryResponse::from)
                .getContent();

        List<AdminRecentBookingResponse> recentBookings = bookingRepository
                .findAllByOrderByBookingIdDesc(PageRequest.of(0, RECENT_SIZE))
                .map(AdminRecentBookingResponse::from)
                .getContent();

        // ===== 차트 (최근 7일) =====
        LocalDate chartStart = today.minusDays(CHART_DAYS - 1);
        LocalDateTime chartFrom = chartStart.atStartOfDay();

        return new DashboardResponse(
                todayBookings, changeRate(todayBookings, yesterdayBookings),
                todayPayment, changeRate(todayPayment, yesterdayPayment),
                todayCancelled, refundPending,

                // 회원
                memberRepository.countByCreatedAtGreaterThanEqual(startOfToday),
                memberRepository.countByStatusNot(MemberStatus.WITHDRAWN),

                // 1:1 문의
                inquiryRepository.countByStatus(InquiryStatus.WAITING),
                recentInquiries,

                // 최근 예매
                recentBookings,

                // 차트
                dailyStats(chartStart, chartFrom, startOfTomorrow),
                genreStats(chartFrom, startOfTomorrow)
        );
    }

    /*
     * 사이드바 알림 숫자 (쿼리 2번). 화면이 1분마다·메뉴 이동 때마다 불러서 대시보드 전체 대신 따로 둔다
     */
    public AdminBadgeResponse getBadges() {
        return new AdminBadgeResponse(
                inquiryRepository.countByStatus(InquiryStatus.WAITING),
                bookingRepository.countRefundPending(BookingStatus.CANCELLED, PaymentStatus.PAID));
    }

    /*
     * 일별 예매 확정 건수 + 결제 금액.
     * 데이터가 없는 날도 0으로 채워서 항상 7개를 돌려준다 (차트 막대 개수가 매일 같도록)
     */
    private List<AdminDailyStat> dailyStats(LocalDate chartStart, LocalDateTime from, LocalDateTime to) {
        Map<LocalDate, Long> bookingsByDay = bookingRepository
                .findCreatedAtBetween(BookingStatus.CONFIRMED, from, to)
                .stream()
                .collect(Collectors.groupingBy(LocalDateTime::toLocalDate, Collectors.counting()));

        Map<LocalDate, BigDecimal> paymentsByDay = paymentRepository
                .findPaidBetween(PAID_STATUSES, from, to)
                .stream()
                .collect(Collectors.groupingBy(
                        row -> row.paidAt().toLocalDate(),
                        Collectors.reducing(BigDecimal.ZERO, AdminPaymentRow::amount, BigDecimal::add)));

        List<AdminDailyStat> stats = new ArrayList<>();
        for (int i = 0; i < CHART_DAYS; i++) {
            LocalDate day = chartStart.plusDays(i);
            stats.add(new AdminDailyStat(
                    day,
                    bookingsByDay.getOrDefault(day, 0L),
                    paymentsByDay.getOrDefault(day, BigDecimal.ZERO).longValue()));
        }
        return stats;
    }

    /*
     * 장르별 예매 확정 건수: 많은 순으로 상위 5개 + 나머지는 '기타'로 묶어 맨 뒤에.
     * 장르가 비어 있는(null) 공연도 '기타'에 포함
     */
    private List<AdminGenreStat> genreStats(LocalDateTime from, LocalDateTime to) {
        List<AdminGenreStat> rows = bookingRepository.countByGenre(BookingStatus.CONFIRMED, from, to);

        List<AdminGenreStat> result = new ArrayList<>();
        long otherCount = 0;
        for (AdminGenreStat row : rows) {   // 쿼리에서 이미 건수 많은 순
            boolean named = row.genre() != null && !row.genre().isBlank() && !OTHER_GENRE.equals(row.genre());
            if (named && result.size() < TOP_GENRES) {
                result.add(row);
            } else {
                otherCount += row.bookingCount();
            }
        }
        if (otherCount > 0) {
            result.add(new AdminGenreStat(OTHER_GENRE, otherCount));
        }
        return result;
    }

    /*
     * 전일 대비 증감률(%) — 소수점 첫째 자리까지.
     * 어제가 0이면 나눌 수 없으므로 null (화면에서는 '-'로 표시)
     */
    private Double changeRate(long today, long yesterday) {
        if (yesterday == 0) {
            return null;
        }
        double rate = (today - yesterday) * 100.0 / yesterday;
        return Math.round(rate * 10) / 10.0;
    }
}