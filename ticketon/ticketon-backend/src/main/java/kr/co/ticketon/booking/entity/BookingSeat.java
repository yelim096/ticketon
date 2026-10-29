package kr.co.ticketon.booking.entity;

import java.math.BigDecimal;

import jakarta.persistence.*;

import kr.co.ticketon.seat.entity.ScheduleSeat;
import kr.co.ticketon.seat.pricing.TicketType;

@Entity
@Table(
        name = "booking_seat",
        indexes = {
                @Index(
                        name = "idx_booking_seat_booking",
                        columnList = "booking_id"
                ),
                @Index(
                        name = "idx_booking_seat_schedule_seat",
                        columnList = "schedule_seat_id"
                )
        }
)
public class BookingSeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "booking_seat_id")
    private Long bookingSeatId;

    // 해당 좌석이 포함된 예매
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    // 예매 대상 회차 좌석
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_seat_id", nullable = false)
    private ScheduleSeat scheduleSeat;

    // 예매 당시 좌석 등급
    @Column(name = "seat_grade", nullable = false, length = 20)
    private String seatGrade;

    // 예매 당시 좌석 가격
    @Column(name = "seat_price", nullable = false, precision = 12, scale = 0)
    private BigDecimal seatPrice;

    // 예매 당시 좌석 권종
    @Enumerated(EnumType.STRING)
    @Column(name = "ticket_type", length = 20)
    private TicketType ticketType;

    protected BookingSeat() {
        // JPA 기본 생성자
    }

    public BookingSeat(
            Booking booking,
            ScheduleSeat scheduleSeat,
            String seatGrade,
            BigDecimal seatPrice,
            TicketType ticketType
    ) {
        this.booking = booking;
        this.scheduleSeat = scheduleSeat;
        this.seatGrade = seatGrade;
        this.seatPrice = seatPrice;   // 권종 할인이 적용된 좌석 1개 가격
        this.ticketType = ticketType;
    }

    public Long getBookingSeatId() {
        return bookingSeatId;
    }

    public Booking getBooking() {
        return booking;
    }

    public ScheduleSeat getScheduleSeat() {
        return scheduleSeat;
    }

    public String getSeatGrade() {
        return seatGrade;
    }

    public BigDecimal getSeatPrice() {
        return seatPrice;
    }

    public TicketType getTicketType() { return ticketType; }
}