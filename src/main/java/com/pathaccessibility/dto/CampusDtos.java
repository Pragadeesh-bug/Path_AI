package com.pathaccessibility.dto;

import com.pathaccessibility.enums.NodeCategory;
import com.pathaccessibility.enums.SurfaceQuality;
import com.pathaccessibility.enums.VerificationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class CampusDtos {

    @Data
    @Builder
    public static class CampusNodeDto {
        private Long id;
        private String code;
        private String name;
        private NodeCategory category;
        private double latitude;
        private double longitude;
        private String description;
        private String campusName;
        private Boolean accessibleEntrance;
    }

    @Data
    public static class CreateNodeRequest {
        @NotBlank
        private String name;
        @NotNull
        private NodeCategory category;
        private double latitude;
        private double longitude;
        private String description;
        private String campusName;
        private Boolean accessibleEntrance;
    }

    @Data
    @Builder
    public static class PathSegmentDto {
        private Long id;
        private String name;
        private Long startNodeId;
        private String startNodeName;
        private double startLat;
        private double startLng;
        private Long endNodeId;
        private String endNodeName;
        private double endLat;
        private double endLng;
        private boolean bidirectional;
        private double distanceMeters;
        private Boolean hasStairs;
        private Boolean hasRamp;
        private Boolean hasCrossing;
        private Boolean hasObstacle;
        private Boolean isBlocked;
        private Boolean slopeVerified;
        private Boolean widthVerified;
        private SurfaceQuality surfaceQuality;
        private VerificationStatus verificationStatus;
        private double confidenceScore;
        private Instant lastObservedAt;
        private List<double[]> pathPoints;
        private String notes;
    }

    @Data
    public static class CreateSegmentRequest {
        @NotBlank
        private String name;
        @NotNull
        private Long startNodeId;
        @NotNull
        private Long endNodeId;
        private boolean bidirectional = true;
        @Positive
        private double distanceMeters;
        private Boolean hasStairs;
        private Boolean hasRamp;
        private Boolean hasCrossing;
        private Boolean hasObstacle;
        private Boolean isBlocked;
        private SurfaceQuality surfaceQuality = SurfaceQuality.UNKNOWN;
        private VerificationStatus verificationStatus = VerificationStatus.UNKNOWN;
        private double confidenceScore = 0.0;
        private String notes;
    }

    @Data
    public static class UpdateSegmentRequest {
        private Boolean hasStairs;
        private Boolean hasRamp;
        private Boolean hasCrossing;
        private Boolean hasObstacle;
        private Boolean isBlocked;
        private Boolean slopeVerified;
        private Boolean widthVerified;
        private SurfaceQuality surfaceQuality;
        private VerificationStatus verificationStatus;
        private Double confidenceScore;
        private String notes;
    }

    @Data
    public static class OsmImportRequest {
        private String collegeQuery;
        private Double latitude;
        private Double longitude;
        private Integer radiusMeters = 450;
        private boolean replaceExisting = false;
    }

    @Data
    @Builder
    public static class OsmImportResponse {
        private String campusName;
        private double centerLatitude;
        private double centerLongitude;
        private int importedNodes;
        private int importedSegments;
        private String message;
    }

    @Data
    @Builder
    public static class CampusGraphDto {
        private String campusName;
        private String mapMode; // "IMAGE" or "GEO"
        private String mapImageUrl;
        private Integer imageWidth;
        private Integer imageHeight;
        private List<CampusNodeDto> nodes;
        private List<PathSegmentDto> segments;
    }
}
