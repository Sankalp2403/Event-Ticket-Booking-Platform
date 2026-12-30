package com.eventbooking.ticketing.entity;

import com.eventbooking.ticketing.enums.Role;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER; // Change from Role.ROLE_USER to Role.USER

    @Builder.Default
    @Column(nullable = false)
    private boolean verified = false;

    @Builder.Default
    @Column(name = "trusted_organizer", nullable = false)
    private boolean trustedOrganizer = false;

    // ---- profile (filled in on the Profile page; nullable so accounts created before it existed still load)
    @Column(length = 20)
    private String phone;

    private Integer age;

    /** "About me": shown to the people in your squads. */
    @Column(length = 500)
    private String bio;

    @Column(length = 100)
    private String city;

    /** Comma separated event categories, e.g. "CONCERT,COMEDY". Upper case, same values as Event.category. */
    @Column(length = 255)
    private String interests;

    @Column(name = "emergency_contact_name", length = 100)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 20)
    private String emergencyContactPhone;
}