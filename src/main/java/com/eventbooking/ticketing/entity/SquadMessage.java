package com.eventbooking.ticketing.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "squad_messages", indexes = {@Index(name = "idx_squad_time", columnList = "squad_id, sent_at")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SquadMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "squad_id", nullable = false)
    private Squad squad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    private LocalDateTime sentAt;
    @PrePersist void onCreate() { this.sentAt = LocalDateTime.now(); }
}
