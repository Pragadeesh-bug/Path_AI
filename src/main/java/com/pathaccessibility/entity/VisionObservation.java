package com.pathaccessibility.entity;

import com.pathaccessibility.enums.DetectedFeatureType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "vision_observations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VisionObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "segment_id")
    private PathSegment segment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submitted_by_id")
    private AppUser submittedBy;

    @Column(nullable = false, length = 255)
    private String imageFilename;

    @Column(length = 300)
    private String imageUrl;

    private Double latitude;
    private Double longitude;

    @Column(nullable = false, length = 60)
    private String modelEngine;

    private long inferenceMs;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DetectedFeatureType primaryFeature;

    @Column(nullable = false)
    private double confidenceScore;

    @Column(nullable = false)
    private boolean lowConfidenceFlag;

    @Column(columnDefinition = "TEXT")
    private String detectedFeaturesJson;

    @Column(length = 600)
    private String summaryText;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (primaryFeature == null) {
            primaryFeature = DetectedFeatureType.UNKNOWN;
        }
    }
}
