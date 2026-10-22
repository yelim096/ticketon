package kr.co.ticketon.support.entity;

import jakarta.persistence.*;
import kr.co.ticketon.member.entity.Member;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name ="inquiry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inquiry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "inquiry_id")
    private Long id;

    //문의한 회원 (여러 문의 -> 회원 한 명)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private InquiryStatus status;

    @Column(columnDefinition = "TEXT") // 답변 전에는 null 처리
    private String answer;

    @Column(name = "answered_at") // 답변 전에는 null 처리
    private LocalDateTime answeredAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Inquiry(Member member, String title, String content) {
        this.member = member;
        this.title = title;
        this.content = content;
        this.status = InquiryStatus.WAITING;   // 처음엔 무조건 답변 대기
    }

    // 관리자 답변 등록·수정
    public void answer(String answer) {
        this.answer = answer;
        this.answeredAt = LocalDateTime.now();
        this.status = InquiryStatus.ANSWERED;
    }

    // 본인 문의인지 확인
    public boolean isWrittenBy(Long memberId) {
        return this.member.getId().equals(memberId);
    }
}
