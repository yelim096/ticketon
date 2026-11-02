
package kr.co.ticketon.wishlist.entity;

import lombok.AccessLevel;

import kr.co.ticketon.member.entity.Member;
import kr.co.ticketon.performance.entity.Performance;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "wishlist",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_wishlist_member_performance",
                        columnNames = {"member_id", "mt20id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_wishlist_performance",
                        columnList = "mt20id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wishlist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "wishlist_id")
    private Long wishlistId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mt20id", nullable = false)
    private Performance performance;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Wishlist(Member member, Performance performance) {
        this.member = member;
        this.performance = performance;
    }
}
