package com.pathaccessibility.entity;

import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.RoutingAlgorithm;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "route_evaluation_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteEvaluationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    @Column(nullable = false)
    private Long startNodeId;

    @Column(nullable = false)
    private Long endNodeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoutingAlgorithm algorithm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MobilityProfileType profileType;

    @Column(nullable = false)
    private double totalDistanceMeters;

    @Column(nullable = false)
    private double totalCost;

    @Column(nullable = false)
    private int unknownSegmentsCount;

    @Column(nullable = false)
    private int warningsCount;

    private Integer userRating;

    @Column(length = 500)
    private String feedbackComment;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
