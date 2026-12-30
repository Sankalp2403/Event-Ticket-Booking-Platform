package com.eventbooking.ticketing.entity;

import com.eventbooking.ticketing.enums.SquadMemberStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "squad_members", uniqueConstraints = {@UniqueConstraint(columnNames = {"squad_id", "user_id"})})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SquadMember {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "squad_id", nullable = false)
    private Squad squad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private SquadMemberStatus status = SquadMemberStatus.PENDING; // PENDING, ACCEPTED, REJECTED

    private LocalDateTime joinedAt;
    @PrePersist void onCreate() { this.joinedAt = LocalDateTime.now(); }
}