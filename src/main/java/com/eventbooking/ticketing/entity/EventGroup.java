package com.eventbooking.ticketing.entity;

import com.eventbooking.ticketing.enums.GroupStatus;
import com.eventbooking.ticketing.enums.VibeTag;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "event_groups", indexes = {
    @Index(name = "idx_groups_show_status", columnList = "show_id, status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "show_id", nullable = false)
    private Show show;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creator_user_id", nullable = false)
    private User creator;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "max_members", nullable = false)
    private Integer maxMembers;

    @Builder.Default
    @Column(name = "member_count", nullable = false)
    private Integer memberCount = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "vibe_tag", nullable = false, length = 30)
    private VibeTag vibeTag;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GroupStatus status = GroupStatus.OPEN;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}