package kr.co.ticketon.ticket.entity;

import kr.co.ticketon.global.exception.BusinessException;
import kr.co.ticketon.global.exception.ErrorCode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ticket")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ticket_id")
    private Long id;

    @Column(name = "booking_seat_id", nullable = false, unique = true)
    private Long bookingSeatId;

    @Column(name = "ticket_number", nullable = false, unique = true, length = 50)
    private String ticketNumber;

    @Column(name = "qr_token", nullable = false, unique = true, length = 200)
    private String qrToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.ISSUED;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt = LocalDateTime.now();

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = LocalDateTime.now(); }

    public static Ticket issue(Long bookingSeatId) {
        Ticket t = new Ticket();
        t.bookingSeatId = bookingSeatId;
        // 날짜 + UUID 8자리. 밀리초+난수 4자리 방식은 동시 발급 시 충돌 가능성이 있었다.
        t.ticketNumber = "T" + java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        t.qrToken = UUID.randomUUID().toString().replace("-", ""); // 추측 불가능한 값
        return t;
    }

    public void use() {
        if (status != TicketStatus.ISSUED) throw new BusinessException(ErrorCode.TICKET_NOT_USABLE);
        this.status = TicketStatus.USED;
        this.usedAt = LocalDateTime.now();
    }

    public void cancel() {
        if (status == TicketStatus.USED) throw new BusinessException(ErrorCode.TICKET_ALREADY_USED);
        this.status = TicketStatus.CANCELLED;
    }
}
