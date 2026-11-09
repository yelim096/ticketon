package kr.co.ticketon.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.payment.dto.PaymentConfirmRequest;
import kr.co.ticketon.payment.dto.PaymentResponse;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.repository.PaymentRepository;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.repository.TicketRepository;
import kr.co.ticketon.ticket.service.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceFlowTest {

    private static final BigDecimal AMOUNT = new BigDecimal("2500");

    @Mock PaymentRepository paymentRepository;
    @Mock BookingPort bookingPort;
    @Mock TicketRepository ticketRepository;
    @Mock PortOneV1Client portOneClient;

    private PaymentService service;
    private Payment payment;
    private Ticket issuedTicket;

    @BeforeEach
    void setUp() {
        TicketService ticketService = new TicketService(ticketRepository, bookingPort);
        service = new PaymentService(paymentRepository, bookingPort, ticketService, portOneClient);
        payment = Payment.ready(100L, AMOUNT, "ORDER-DUMMY-100", "", "CARD");

        lenient().when(paymentRepository.findByIdWithLock(1L)).thenReturn(Optional.of(payment));
        lenient().when(bookingPort.isOwner(100L, 7L)).thenReturn(true);
        lenient().when(bookingPort.getBookingSeatIds(100L)).thenReturn(List.of(501L));
        lenient().when(ticketRepository.existsByBookingSeatId(501L)).thenReturn(false);
        lenient().doAnswer(invocation -> {
            issuedTicket = invocation.getArgument(0);
            return issuedTicket;
        }).when(ticketRepository).save(any(Ticket.class));
        lenient().when(ticketRepository.findByBookingSeatIdInForUpdate(any())).thenAnswer(invocation ->
                issuedTicket == null ? List.of() : List.of(issuedTicket));
        lenient().when(ticketRepository.findByQrToken(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(issuedTicket));
    }

    private void pgReturns(String impUid, String merchantUid, String status, BigDecimal amount) {
        when(portOneClient.getPayment(impUid))
                .thenReturn(new PortOneV1Client.PaymentSnapshot(impUid, merchantUid, status, amount));
    }

    @Test
    void confirmsBookingRefundsPaymentAndInvalidatesItsTicketQr() {
        when(paymentRepository.findFirstByBookingIdOrderByIdDesc(100L)).thenReturn(Optional.of(payment));
        when(bookingPort.markPaid(100L)).thenReturn(true);
        pgReturns("imp_dummy_100", "ORDER-DUMMY-100", "paid", AMOUNT);

        PaymentResponse paid = service.confirm(7L, 1L, new PaymentConfirmRequest("imp_dummy_100", AMOUNT));

        assertEquals(PaymentStatus.PAID.name(), paid.status());
        assertNotNull(issuedTicket);
        assertEquals(TicketStatus.ISSUED, issuedTicket.getStatus());

        service.refund(100L, BigDecimal.ZERO, "테스트 예매 취소");

        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        assertEquals(AMOUNT, payment.getRefundAmount());
        verify(portOneClient).cancelPayment("imp_dummy_100", AMOUNT, AMOUNT, "테스트 예매 취소");
        assertEquals(TicketStatus.CANCELLED, issuedTicket.getStatus());
        assertThrows(BusinessException.class, () ->
                new TicketService(ticketRepository, bookingPort).verifyAndUseByQr(issuedTicket.getQrToken()));
    }

    @Test
    void amountMismatchCancelsThePgPaymentWithTheChargedAmount() {
        pgReturns("imp_x", "ORDER-DUMMY-100", "paid", new BigDecimal("1000"));

        PaymentResponse result = service.confirm(7L, 1L, new PaymentConfirmRequest("imp_x", AMOUNT));

        assertEquals(PaymentStatus.FAILED.name(), result.status());
        verify(portOneClient).cancelPayment(org.mockito.ArgumentMatchers.eq("imp_x"),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("1000")), anyString());
        verify(bookingPort, never()).markPaid(any());
    }

    @Test
    void foreignOrderIsFailedButNeverCancelledAtPg() {
        pgReturns("imp_other", "ORDER-SOMEONE-ELSE", "paid", AMOUNT);

        PaymentResponse result = service.confirm(7L, 1L, new PaymentConfirmRequest("imp_other", AMOUNT));

        assertEquals(PaymentStatus.FAILED.name(), result.status());
        verify(portOneClient, never()).cancelPayment(anyString(), any(), anyString());
    }

    @Test
    void expiredBookingCancelsThePgPaymentAndDoesNotConfirm() {
        pgReturns("imp_late", "ORDER-DUMMY-100", "paid", AMOUNT);
        when(bookingPort.isPaymentExpired(100L)).thenReturn(true);

        PaymentResponse result = service.confirm(7L, 1L, new PaymentConfirmRequest("imp_late", AMOUNT));

        assertEquals(PaymentStatus.FAILED.name(), result.status());
        verify(portOneClient).cancelPayment(org.mockito.ArgumentMatchers.eq("imp_late"),
                org.mockito.ArgumentMatchers.eq(AMOUNT), anyString());
        verify(bookingPort, never()).markPaid(any());
    }

    @Test
    void sameKeyConfirmedTwiceCallsThePgOnlyOnce() {
        when(bookingPort.markPaid(100L)).thenReturn(true);
        pgReturns("imp_twice", "ORDER-DUMMY-100", "paid", AMOUNT);
        PaymentConfirmRequest request = new PaymentConfirmRequest("imp_twice", AMOUNT);

        service.confirm(7L, 1L, request);
        PaymentResponse second = service.confirm(7L, 1L, request);

        assertEquals(PaymentStatus.PAID.name(), second.status());
        verify(portOneClient, times(1)).getPayment("imp_twice");
        verify(bookingPort, times(1)).markPaid(100L);
    }
}
