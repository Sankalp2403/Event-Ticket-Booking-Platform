package com.eventbooking.ticketing.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "events", indexes = @Index(name = "idx_events_category", columnList = "category"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 50)
    private String category;

    @Column(length = 50)
    private String language;

    @Column(name = "duration_min")
    private Integer durationMin;
}