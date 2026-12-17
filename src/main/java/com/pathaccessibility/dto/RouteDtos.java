package com.pathaccessibility.dto;

import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.RoutingAlgorithm;
import com.pathaccessibility.enums.SurfaceQuality;
import com.pathaccessibility.enums.VerificationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;

import java.util.List;

public class RouteDtos {

    @Data
    public static class RouteRequest {
        @NotNull
        private Long startNodeId;
        @NotNull
        private Long endNodeId;
        private RoutingAlgorithm algorithm = RoutingAlgorithm.ASTAR;
        private MobilityProfileType profileType = MobilityProfileType.WHEELCHAIR;
        private Boolean avoidStairs;
        private Boolean preferRamps;
        private Boolean avoidUnevenSurface;
        private Boolean avoidUnknownSegments;
        private String language = "EN";
    }

    @Data
    @Builder
    public static class SegmentScoreBreakdown {
        private Long segmentId;
        private String segmentName;
        private double distanceCost;
        private double accessibilityPenalty;
        private double uncertaintyPenalty;
        private double totalCost;
        private String suitability; // SUITABLE, CAUTION, UNSUITABLE, UNVERIFIED
        private List<String> warnings;
    }

    @Data
    @Builder
    public static class RouteStepDto {
        private int stepNumber;
        private Long segmentId;
        private String segmentName;
        private Long fromNodeId;
        private String fromNodeName;
        private double fromLat;
        private double fromLng;
        private Long toNodeId;
        private String toNodeName;
        private double toLat;
        private double toLng;
        private double distanceMeters;
        private double segmentCost;
        private double accessibilityPenalty;
        private double uncertaintyPenalty;
        private Boolean hasStairs;
        private Boolean hasRamp;
        private Boolean hasObstacle;
        private Boolean isBlocked;
        private SurfaceQuality surfaceQuality;
        private VerificationStatus verificationStatus;
        private double confidenceScore;
        private String suitability;
        private String turnDirection;
        private List<String> warnings;
        private List<double[]> pathPoints;
        private String instruction;
    }

    @Data
    @Builder
    public static class RouteResultDto {
        private boolean found;
        private String language;
        private String message;
        private RoutingAlgorithm algorithm;
        private MobilityProfileType profileType;
        private double totalDistanceMeters;
        private double totalCost;
        private double totalAccessibilityPenalty;
        private double totalUncertaintyPenalty;
        private double estimatedWalkMinutes;
        private int unverifiedSegmentsCount;
        private int barrierWarningsCount;
        private List<RouteStepDto> steps;
        private List<String> simpleVoiceDirections;
        private List<String> overallWarnings;
        private String disclaimer;
    }

    @Data
    @Builder
    public static class RouteComparisonResponse {
        private Long evaluationLogId;
        private RouteResultDto accessibleRoute;
        private RouteResultDto shortestBaselineRoute;
        private String comparisonSummary;
    }

    @Data
    public static class RouteFeedbackRequest {
        @NotNull
        private Long evaluationLogId;
        @NotNull @Min(1) @Max(5)
        private Integer rating;
        private String comment;
    }
}
