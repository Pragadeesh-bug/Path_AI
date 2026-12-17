package com.pathaccessibility.entity;

import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.UserRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "app_users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String username;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MobilityProfileType defaultProfile;

    @Column(nullable = false)
    private boolean avoidStairs;

    @Column(nullable = false)
    private boolean preferRamps;

    @Column(nullable = false)
    private boolean avoidUnevenSurface;

    @Column(nullable = false)
    private boolean avoidUnknownSegments;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (role == null) {
            role = UserRole.USER;
        }
        if (defaultProfile == null) {
            defaultProfile = MobilityProfileType.WHEELCHAIR;
        }
    }
}
