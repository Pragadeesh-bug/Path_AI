package com.pathaccessibility.dto;

import com.pathaccessibility.enums.DetectedFeatureType;
import com.pathaccessibility.enums.ReportStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public class ReportDtos {

    @Data
    public static class CreateReportRequest {
        @NotNull
        private Long segmentId;
        private String reporterName;
        @NotNull
        private DetectedFeatureType featureType;
        private String severity = "MEDIUM";
        @NotBlank
        private String description;
        private String imageUrl;
    }

    @Data
    @Builder
    public static class ReportDto {
        private Long id;
        private Long segmentId;
        private String segmentName;
        private String reporterName;
        private DetectedFeatureType featureType;
        private String severity;
        private String description;
        private String imageUrl;
        private ReportStatus status;
        private Instant createdAt;
    }

    @Data
    public static class UpdateReportStatusRequest {
        @NotNull
        private ReportStatus status;
        private Boolean applyToSegment = true;
    }

    @Data
    @Builder
    public static class EvaluationDashboardDto {
        private long totalNodes;
        private long totalSegments;
        private long verifiedSegments;
        private long partialSegments;
        private long unknownSegments;
        private long totalObservations;
        private long lowConfidenceObservations;
        private long totalReports;
        private long pendingReports;
        private long totalRoutesEvaluated;
        private Double averageUserRating;
        private double averageConfidenceScore;
        private String visionEngineStatus;
        private Map<String, Long> featureDistribution;
        private List<RouteLogSummary> recentEvaluations;
    }

    @Data
    @Builder
    public static class RouteLogSummary {
        private Long id;
        private String algorithm;
        private String profileType;
        private double totalDistanceMeters;
        private double totalCost;
        private int unknownSegmentsCount;
        private int warningsCount;
        private Integer userRating;
        private Instant createdAt;
    }
}
