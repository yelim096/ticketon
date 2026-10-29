package kr.co.ticketon.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import kr.co.ticketon.payment.dto.PaymentConfirmRequest;
import kr.co.ticketon.payment.dto.PaymentResponse;
import kr.co.ticketon.payment.entity.Payment;
import kr.co.ticketon.payment.entity.PaymentStatus;
import kr.co.ticketon.payment.repository.PaymentRepository;
import kr.co.ticketon.ticket.service.TicketService;
import kr.co.ticketon.ticket.entity.Ticket;
import kr.co.ticketon.ticket.entity.TicketStatus;
import kr.co.ticketon.ticket.repository.TicketRepository;
import kr.co.ticketon.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceFlowTest {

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
        payment = Payment.ready(100L, new BigDecimal("2500"), "ORDER-DUMMY-100", "", "CARD");
        when(ticketRepository.existsByBookingSeatId(501L)).thenReturn(false);
        doAnswer(invocation -> {
            issuedTicket = invocation.getArgument(0);
            return issuedTicket;
        }).when(ticketRepository).save(org.mockito.ArgumentMatchers.any(Ticket.class));
        when(ticketRepository.findByBookingSeatIdIn(List.of(501L))).thenAnswer(invocation ->
                issuedTicket == null ? List.of() : List.of(issuedTicket));
        when(ticketRepository.findByQrToken(org.mockito.ArgumentMatchers.anyString())).thenAnswer(invocation ->
                Optional.ofNullable(issuedTicket));
    }

    @Test
    void confirmsDummyBookingRefundsPaymentAndInvalidatesItsTicketQr() {
        when(paymentRepository.findByIdWithLock(1L)).thenReturn(Optional.of(payment));
        when(paymentRepository.findFirstByBookingIdOrderByIdDesc(100L)).thenReturn(Optional.of(payment));
        when(bookingPort.isOwner(100L, 7L)).thenReturn(true);
        when(bookingPort.getBookingSeatIds(100L)).thenReturn(List.of(501L));
        when(portOneClient.getPayment("imp_dummy_100")).thenReturn(
                new PortOneV1Client.PaymentSnapshot("imp_dummy_100", "ORDER-DUMMY-100", "paid", new BigDecimal("2500")));

        PaymentResponse paid = service.confirm(7L, 1L,
                new PaymentConfirmRequest("imp_dummy_100", new BigDecimal("2500")));
        assertEquals(PaymentStatus.PAID.name(), paid.status());
        verify(bookingPort).markPaid(100L);
        assertEquals(TicketStatus.ISSUED, issuedTicket.getStatus());

        service.refund(100L, BigDecimal.ZERO, "테스트 예매 취소");

        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        assertEquals(new BigDecimal("2500"), payment.getRefundAmount());
        verify(portOneClient).cancelPayment("imp_dummy_100", new BigDecimal("2500"), "테스트 예매 취소");
        assertEquals(TicketStatus.CANCELLED, issuedTicket.getStatus());
        assertThrows(BusinessException.class, () -> new TicketService(ticketRepository, bookingPort)
                .verifyAndUseByQr(issuedTicket.getQrToken()));
    }
}
