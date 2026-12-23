package kr.co.ticketon.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import kr.co.ticketon.member.service.MemberPointService;

/** 결제 확정·환불이 포인트 이력(point_history) 저장으로 이어지는지 확인한다. */
class JdbcBookingAdapterPointHistoryTest {

    private static final long MEMBER_ID = 7L;
    private static final long BOOKING_ID = 100L;

    private static final String DEDUCT_POINTS = "UPDATE member\n";
    private static final String CONFIRM_BOOKING = "UPDATE booking SET status = 'CONFIRMED'";

    private JdbcTemplate jdbcTemplate;
    private MemberPointService memberPointService;
    private JdbcBookingAdapter adapter;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        memberPointService = mock(MemberPointService.class);
        adapter = new JdbcBookingAdapter(jdbcTemplate, memberPointService);
    }

    @Test
    @DisplayName("포인트를 쓴 예매를 확정하면 확정한 뒤에 사용 이력을 한 번 남긴다")
    void markPaid_recordsUse_whenPointsUsed() throws Exception {
        givenBooking(3000);
        givenUpdateResult(DEDUCT_POINTS, 1);
        givenUpdateResult(CONFIRM_BOOKING, 1);

        assertThat(adapter.markPaid(BOOKING_ID)).isTrue();

        InOrder order = inOrder(jdbcTemplate, memberPointService);
        order.verify(jdbcTemplate).update(startsWith(CONFIRM_BOOKING), any(Object[].class));
        order.verify(memberPointService, times(1))
                .recordUse(eq(MEMBER_ID), eq(BOOKING_ID), eq(3000L), anyString());
        // 잔액은 markPaid 가 직접 차감했다. use() 까지 부르면 두 번 차감된다
        verify(memberPointService, never()).use(any(), any(), anyLong(), any());
    }

    @Test
    @DisplayName("포인트를 쓰지 않은 예매는 사용 이력을 남기지 않는다")
    void markPaid_skipsHistory_whenNoPointsUsed() throws Exception {
        givenBooking(0);
        givenUpdateResult(CONFIRM_BOOKING, 1);

        assertThat(adapter.markPaid(BOOKING_ID)).isTrue();

        verifyNoUseRecorded();
    }

    @Test
    @DisplayName("잔액이 모자라 차감하지 못하면 false 를 돌려주고 이력을 남기지 않는다")
    void markPaid_skipsHistory_whenDeductionFails() throws Exception {
        givenBooking(3000);
        givenUpdateResult(DEDUCT_POINTS, 0);

        assertThat(adapter.markPaid(BOOKING_ID)).isFalse();

        verifyNoUseRecorded();
    }

    @Test
    @DisplayName("예매를 확정하지 못하면 false 를 돌려주고 이력을 남기지 않는다")
    void markPaid_skipsHistory_whenConfirmFails() throws Exception {
        givenBooking(3000);
        givenUpdateResult(DEDUCT_POINTS, 1);
        givenUpdateResult(CONFIRM_BOOKING, 0);

        assertThat(adapter.markPaid(BOOKING_ID)).isFalse();

        verifyNoUseRecorded();
    }

    @Test
    @DisplayName("포인트를 쓴 확정 예매를 환불하면 복구를 한 번 요청한다")
    void restoreUsedPoints_restores_whenPointsUsed() throws Exception {
        givenBooking(3000);

        adapter.restoreUsedPoints(BOOKING_ID);

        verify(jdbcTemplate).query(contains("status = 'CONFIRMED' AND point_used > 0"),
                any(RowMapper.class), any(Object[].class));
        verify(memberPointService, times(1))
                .restore(eq(MEMBER_ID), eq(BOOKING_ID), eq(3000L), anyString());
        // 잔액은 restore() 만 바꾼다. 여기서 직접 더하면 두 번 복구된다
        verify(jdbcTemplate, never()).update(startsWith("UPDATE member "), any(Object[].class));
        verify(jdbcTemplate, never()).update(startsWith(DEDUCT_POINTS), any(Object[].class));
    }

    @Test
    @DisplayName("복구할 포인트가 없으면(미사용·이미 취소) 쿠폰만 돌려준다")
    void restoreUsedPoints_returnsCouponOnly_whenNothingToRestore() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        adapter.restoreUsedPoints(BOOKING_ID);

        verify(memberPointService, never()).restore(any(), any(), anyLong(), any());
        verify(jdbcTemplate, times(1)).update(startsWith("UPDATE member_coupon"), any(Object[].class));
    }

    /** 예매 조회 결과 한 줄. 실제 RowMapper 를 거치게 해서 컬럼 이름·타입 변환까지 확인한다 */
    private void givenBooking(long pointUsed) throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getLong("member_id")).thenReturn(MEMBER_ID);
        when(row.getBigDecimal("point_used")).thenReturn(BigDecimal.valueOf(pointUsed));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(call -> List.of(call.<RowMapper<?>>getArgument(1).mapRow(row, 0)));
    }

    private void givenUpdateResult(String sqlPrefix, int updatedRows) {
        when(jdbcTemplate.update(startsWith(sqlPrefix), any(Object[].class))).thenReturn(updatedRows);
    }

    private void verifyNoUseRecorded() {
        verify(memberPointService, never()).recordUse(any(), any(), anyLong(), any());
    }
}
