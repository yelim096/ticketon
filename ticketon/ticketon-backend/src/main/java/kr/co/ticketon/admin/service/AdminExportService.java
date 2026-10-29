package kr.co.ticketon.admin.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.co.ticketon.admin.constant.AdminStatsUnit;
import kr.co.ticketon.admin.dto.AdminBookingExportRow;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.PerformanceRank;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.ShareItem;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.Summary;
import kr.co.ticketon.admin.dto.AdminSalesStatsResponse.TrendItem;
import kr.co.ticketon.booking.entity.BookingStatus;
import kr.co.ticketon.payment.entity.PaymentStatus;
import lombok.RequiredArgsConstructor;

/*
 * 관리자 엑셀(CSV) 다운로드 — 예매 목록 / 매출 통계.
 *
 * 엑셀에서 바로 열리도록:
 *  - UTF-8 + BOM(맨 앞 EF BB BF): BOM 이 없으면 엑셀이 한글을 깨뜨려서 연다
 *  - 줄바꿈 CRLF, 쉼표·따옴표·줄바꿈이 들어간 값은 "..." 로 감싼다
 *
 * 보안 (CSV 수식 주입 방지):
 *  - 닉네임 같은 글자 값이 = + - @ 로 시작하면 엑셀이 수식으로 실행할 수 있다 (예: 닉네임 "=HYPERLINK(...)")
 *  - 그런 값은 앞에 ' 를 붙여 글자로만 보이게 한다. 금액·건수 같은 숫자 칸은 그대로 둔다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminExportService {

    private static final int SALES_TOP = 20;   // 매출 CSV 의 공연 순위 개수 (화면은 5개)
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Map<BookingStatus, String> BOOKING_STATUS = Map.of(
            BookingStatus.PENDING, "결제 대기",
            BookingStatus.CONFIRMED, "예매 확정",
            BookingStatus.CANCELLED, "취소",
            BookingStatus.EXPIRED, "기한 만료");
    private static final Map<PaymentStatus, String> PAYMENT_STATUS = Map.of(
            PaymentStatus.READY, "결제 전",
            PaymentStatus.PAID, "결제 완료",
            PaymentStatus.FAILED, "결제 실패",
            PaymentStatus.CANCELLED, "결제 취소",
            PaymentStatus.REFUNDED, "환불");
    private static final Map<String, String> PAYMENT_METHOD = Map.of(
            "CARD", "카드", "TRANSFER", "계좌이체", "EASY_PAY", "간편결제", "UNKNOWN", "미확인");
    private static final Map<String, String> CANCELLED_BY = Map.of(
            "MEMBER", "회원", "ADMIN", "관리자", "SYSTEM", "자동");

    private final AdminBookingService bookingService;
    private final AdminSalesStatsService salesStatsService;

    // ===================== 예매 =====================

    public byte[] bookingsCsv(BookingStatus status, PaymentStatus paymentStatus,
                              LocalDate from, LocalDate to, String keyword, Long memberId) {
        List<AdminBookingExportRow> rows = bookingService.getBookingsForExport(status, paymentStatus, from, to, keyword, memberId);

        List<List<String>> lines = new ArrayList<>();
        lines.add(List.of("예매번호", "예매일시", "예매 상태", "아이디", "닉네임", "이메일",
                "공연명", "회차 일시", "공연장", "좌석 수", "총액(원)", "할인(원)", "결제금액(원)",
                "결제 상태", "결제수단", "결제일시", "환불액(원)", "취소일시", "취소 주체", "취소 수수료(원)"));
        for (AdminBookingExportRow r : rows) {
            lines.add(List.of(
                    text(r.bookingNumber()),
                    dateTime(r.createdAt()),
                    text(BOOKING_STATUS.getOrDefault(r.status(), String.valueOf(r.status()))),
                    text(r.loginId()),
                    text(r.nickname()),
                    text(r.email()),
                    text(r.performanceTitle()),
                    dateTime(r.startAt()),
                    text(r.venueName()),
                    String.valueOf(r.seatCount()),
                    number(r.totalAmount()),
                    number(r.discountAmount()),
                    number(r.finalAmount()),
                    r.paymentStatus() == null ? "" : text(PAYMENT_STATUS.get(r.paymentStatus())),
                    r.paymentMethod() == null ? "" : text(PAYMENT_METHOD.getOrDefault(r.paymentMethod(), r.paymentMethod())),
                    dateTime(r.paidAt()),
                    number(r.refundAmount()),
                    dateTime(r.cancelledAt()),
                    r.cancelledBy() == null ? "" : text(CANCELLED_BY.getOrDefault(r.cancelledBy(), r.cancelledBy())),
                    r.cancelledAt() == null ? "" : number(r.cancelFee())));
        }
        return toCsv(lines);
    }

    // ===================== 매출 통계 =====================

    /* 화면과 같은 계산(AdminSalesStatsService)을 그대로 쓰고, 표 4개를 빈 줄로 나눠 한 파일에 담는다 */
    public byte[] salesCsv(LocalDate from, LocalDate to, AdminStatsUnit unit) {
        AdminSalesStatsResponse stats = salesStatsService.getSalesStats(from, to, unit, SALES_TOP);
        Summary s = stats.summary();

        List<List<String>> lines = new ArrayList<>();
        lines.add(List.of("ticketOn 매출 통계", stats.from() + " ~ " + stats.to(),
                stats.unit() == AdminStatsUnit.MONTH ? "월별" : "일별"));
        lines.add(List.of());

        lines.add(List.of("[요약]"));
        lines.add(List.of("총 결제액(원)", "환불액(원)", "순매출(원)", "환불 대기(원)",
                "결제 예매 수", "판매 좌석 수", "취소 예매 수", "객단가(원)"));
        lines.add(List.of(
                String.valueOf(s.grossAmount()), String.valueOf(s.refundAmount()), String.valueOf(s.netAmount()),
                String.valueOf(s.refundPendingAmount()), String.valueOf(s.paidBookingCount()),
                String.valueOf(s.soldSeatCount()), String.valueOf(s.cancelledBookingCount()),
                String.valueOf(s.avgOrderAmount())));
        lines.add(List.of());

        lines.add(List.of(stats.unit() == AdminStatsUnit.MONTH ? "[월별 추이]" : "[일별 추이]"));
        lines.add(List.of("기간", "총 결제액(원)", "환불액(원)", "순매출(원)", "예매 수"));
        for (TrendItem t : stats.trend()) {
            lines.add(List.of(text(t.label()), String.valueOf(t.grossAmount()), String.valueOf(t.refundAmount()),
                    String.valueOf(t.netAmount()), String.valueOf(t.bookingCount())));
        }
        lines.add(List.of());

        lines.add(List.of("[공연별 순위 (상위 " + SALES_TOP + ")]"));
        lines.add(List.of("순위", "공연 ID", "공연명", "장르", "순매출(원)", "예매 수", "판매 좌석 수"));
        for (PerformanceRank p : stats.topPerformances()) {
            lines.add(List.of(String.valueOf(p.rank()), text(p.performanceId()), text(p.performanceName()),
                    text(p.genre()), String.valueOf(p.netAmount()), String.valueOf(p.bookingCount()),
                    String.valueOf(p.soldSeatCount())));
        }
        lines.add(List.of());

        addShares(lines, "[장르별]", stats.genres(), Map.of());
        lines.add(List.of());
        addShares(lines, "[결제수단별]", stats.paymentMethods(), PAYMENT_METHOD);

        return toCsv(lines);
    }

    private void addShares(List<List<String>> lines, String title, List<ShareItem> items, Map<String, String> labels) {
        lines.add(List.of(title));
        lines.add(List.of("구분", "순매출(원)", "예매 수", "비율(%)"));
        for (ShareItem item : items) {
            lines.add(List.of(text(labels.getOrDefault(item.label(), item.label())),
                    String.valueOf(item.netAmount()), String.valueOf(item.bookingCount()),
                    String.valueOf(item.ratio())));
        }
    }

    // ===================== CSV 만들기 =====================

    private byte[] toCsv(List<List<String>> lines) {
        StringBuilder sb = new StringBuilder();
        for (List<String> line : lines) {
            sb.append(String.join(",", line.stream().map(this::escape).toList())).append("\r\n");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});   // UTF-8 BOM (엑셀 한글)
        out.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    /* 쉼표·따옴표·줄바꿈이 있으면 "..." 로 감싸고, 안의 " 는 "" 로 */
    private String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /* 글자 칸: 수식으로 실행될 수 있는 첫 글자(= + - @ 탭 CR)면 앞에 ' 를 붙인다 */
    private String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private String dateTime(LocalDateTime value) {
        return value == null ? "" : value.format(DATE_TIME);
    }
}