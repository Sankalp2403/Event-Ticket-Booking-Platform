package com.eventbooking.ticketing.entity;

import com.eventbooking.ticketing.enums.ReportStatus;
import com.eventbooking.ticketing.enums.ReportTargetType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** A user report about a community event, a squad or another user. One report per reporter and target. */
@Entity
@Table(name = "reports",
        uniqueConstraints = @UniqueConstraint(name = "uq_report_once", columnNames = {"reporter_id", "target_type", "target_id"}),
        indexes = @Index(name = "idx_reports_status", columnList = "status, created_at"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Report {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    /** SPAM, HARASSMENT, UNSAFE, FAKE or OTHER. */
    @Column(nullable = false, length = 20)
    private String reason;

    @Column(length = 500)
    private String details;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status = ReportStatus.OPEN;

    @Column(name = "admin_note", length = 500)
    private String adminNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
