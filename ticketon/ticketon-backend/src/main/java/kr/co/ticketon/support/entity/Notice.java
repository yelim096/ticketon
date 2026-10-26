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

/*
 * 공지사항 (전체 공개 게시글). 관리자만 작성·수정·숨김.
 */
@Entity
@Table(name = "notice")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notice_id")
    private Long id;

    // 작성 관리자
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    // 상단 고정 (DB tinyint(1) ↔ boolean)
    @Column(name = "is_pinned", nullable = false)
    private boolean pinned;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private NoticeStatus status;

    // 조회수는 NoticeRepository.increaseViewCount() 로만 올린다.
    // updatable = false → 관리자가 공지를 수정할 때 예전 조회수로 덮어쓰지 않게
    @Column(name = "view_count", nullable = false, updatable = false)
    private int viewCount;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Notice(Member member, String title, String content, boolean pinned) {
        this.member = member;
        this.title = title;
        this.content = content;
        this.pinned = pinned;
        this.status = NoticeStatus.ACTIVE;   // 처음엔 무조건 노출
        this.viewCount = 0;
    }

    public void update(String title, String content, boolean pinned) {
        this.title = title;
        this.content = content;
        this.pinned = pinned;
    }

    public void hide() {
        this.status = NoticeStatus.HIDDEN;
    }

    public void show() {
        this.status = NoticeStatus.ACTIVE;
    }
}