package com.pathaccessibility.entity;

import com.pathaccessibility.enums.SurfaceQuality;
import com.pathaccessibility.enums.VerificationStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "path_segments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PathSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String name;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "start_node_id", nullable = false)
    private CampusNode startNode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "end_node_id", nullable = false)
    private CampusNode endNode;

    @Builder.Default
    @Column(nullable = false)
    private boolean bidirectional = true;

    @Column(nullable = false)
    private double distanceMeters;

    /**
     * Nullable booleans: null explicitly denotes UNKNOWN (never assumed accessible).
     */
    private Boolean hasStairs;
    private Boolean hasRamp;
    private Boolean hasCrossing;
    private Boolean hasObstacle;
    private Boolean isBlocked;

    /**
     * Exact slope and width cannot be reliably confirmed from a single image;
     * false/null indicates unverified field measurement.
     */
    private Boolean slopeVerified;
    private Boolean widthVerified;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SurfaceQuality surfaceQuality;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VerificationStatus verificationStatus;

    /**
     * Confidence score [0.0, 1.0] from AI detection / survey.
     */
    @Column(nullable = false)
    private double confidenceScore;

    private Instant lastObservedAt;

    @Column(columnDefinition = "TEXT")
    private String waypointsJson;

    @Column(length = 500)
    private String notes;

    @PrePersist
    void onCreate() {
        if (surfaceQuality == null) {
            surfaceQuality = SurfaceQuality.UNKNOWN;
        }
        if (verificationStatus == null) {
            verificationStatus = VerificationStatus.UNKNOWN;
        }
    }
}
