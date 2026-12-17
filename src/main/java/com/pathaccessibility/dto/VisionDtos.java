package com.pathaccessibility.dto;

import com.pathaccessibility.enums.DetectedFeatureType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class VisionDtos {

    @Data
    @Builder
    public static class DetectedFeatureItem {
        private DetectedFeatureType feature;
        private double confidence;
        private String boundingBoxNote;
        private boolean confirmed;
    }

    @Data
    @Builder
    public static class VisionAnalysisResponse {
        private Long observationId;
        private Long segmentId;
        private String segmentName;
        private String imageFilename;
        private String imageUrl;
        private String modelEngine;
        private long inferenceMs;
        private DetectedFeatureType primaryFeature;
        private double confidenceScore;
        private boolean lowConfidenceFlag;
        private boolean segmentUpdated;
        private List<DetectedFeatureItem> detections;
        private String summaryText;
        private String uncertaintyNotice;
        private Instant createdAt;
    }
}
