package com.pathaccessibility.service;

import com.pathaccessibility.dto.RouteDtos.RouteRequest;
import com.pathaccessibility.dto.RouteDtos.SegmentScoreBreakdown;
import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.SurfaceQuality;
import com.pathaccessibility.enums.VerificationStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes configurable accessibility costs and warnings per pathway segment:
 * Segment Cost = Distance Cost + Accessibility Penalties + Uncertainty Penalty.
 * Missing or unverified conditions remain explicitly marked as UNKNOWN.
 */
@Service
public class AccessibilityScoringService {

    @Value("${app.vision.confidence-threshold:0.55}")
    private double confidenceThreshold;

    public EffectivePreferences resolvePreferences(RouteRequest req) {
        MobilityProfileType profile = req.getProfileType() != null
                ? req.getProfileType()
                : MobilityProfileType.WHEELCHAIR;

        boolean defaultAvoidStairs = profile == MobilityProfileType.WHEELCHAIR
                || profile == MobilityProfileType.STEP_FREE
                || profile == MobilityProfileType.ELDERLY_CAREFUL;
        boolean defaultPreferRamps = profile == MobilityProfileType.WHEELCHAIR
                || profile == MobilityProfileType.STEP_FREE;
        boolean defaultAvoidUneven = profile != MobilityProfileType.GENERAL_PEDESTRIAN;
        boolean defaultAvoidUnknown = profile == MobilityProfileType.WHEELCHAIR
                || profile == MobilityProfileType.VISUAL_IMPAIRMENT;

        return new EffectivePreferences(
                profile,
                req.getAvoidStairs() != null ? req.getAvoidStairs() : defaultAvoidStairs,
                req.getPreferRamps() != null ? req.getPreferRamps() : defaultPreferRamps,
                req.getAvoidUnevenSurface() != null ? req.getAvoidUnevenSurface() : defaultAvoidUneven,
                req.getAvoidUnknownSegments() != null ? req.getAvoidUnknownSegments() : defaultAvoidUnknown
        );
    }

    public SegmentScoreBreakdown scoreSegment(PathSegment seg, EffectivePreferences prefs) {
        double distanceCost = Math.max(1.0, seg.getDistanceMeters());
        double accessibilityPenalty = 0.0;
        double uncertaintyPenalty = 0.0;
        List<String> warnings = new ArrayList<>();
        boolean unsuitable = false;

        // 1. Blocked path check
        if (Boolean.TRUE.equals(seg.getIsBlocked())) {
            accessibilityPenalty += 5000.0;
            unsuitable = true;
            warnings.add("Pathway reported as blocked or under obstruction");
        }

        // 2. Stairs check (null = UNKNOWN)
        if (Boolean.TRUE.equals(seg.getHasStairs())) {
            if (prefs.avoidStairs()) {
                double stairPenalty = prefs.profile() == MobilityProfileType.WHEELCHAIR ? 4000.0 : 1800.0;
                accessibilityPenalty += stairPenalty;
                unsuitable = true;
                warnings.add("Contains stairs (conflicts with step-free requirement)");
            } else {
                accessibilityPenalty += 35.0;
                warnings.add("Contains stairs");
            }
        } else if (seg.getHasStairs() == null) {
            uncertaintyPenalty += prefs.avoidUnknown() ? 140.0 : 50.0;
            warnings.add("Step presence is UNKNOWN (unverified)");
        }

        // 3. Ramp availability check (curb ramps at crossings; flat level roads do not need a ramp)
        if (prefs.preferRamps()) {
            if (Boolean.TRUE.equals(seg.getHasCrossing()) && Boolean.FALSE.equals(seg.getHasRamp())) {
                accessibilityPenalty += 180.0;
                warnings.add("Crossing lacks a confirmed curb ramp");
            } else if (seg.getHasRamp() == null) {
                uncertaintyPenalty += prefs.avoidUnknown() ? 70.0 : 25.0;
                warnings.add("Ramp availability is UNKNOWN");
            }
        }

        // 4. Obstacle check
        if (Boolean.TRUE.equals(seg.getHasObstacle())) {
            accessibilityPenalty += prefs.profile() == MobilityProfileType.VISUAL_IMPAIRMENT ? 650.0 : 420.0;
            warnings.add("Visible obstacle detected on walkway");
        } else if (seg.getHasObstacle() == null) {
            uncertaintyPenalty += 30.0;
        }

        // 5. Crossing check
        if (Boolean.TRUE.equals(seg.getHasCrossing())
                && (prefs.profile() == MobilityProfileType.VISUAL_IMPAIRMENT
                || prefs.profile() == MobilityProfileType.ELDERLY_CAREFUL)) {
            accessibilityPenalty += 90.0;
            warnings.add("Road/vehicle crossing present — exercise caution");
        }

        // 6. Surface quality check
        SurfaceQuality surface = seg.getSurfaceQuality() != null ? seg.getSurfaceQuality() : SurfaceQuality.UNKNOWN;
        switch (surface) {
            case SMOOTH -> { /* optimal */ }
            case MODERATE -> {
                if (prefs.avoidUneven()) accessibilityPenalty += 45.0;
            }
            case UNEVEN -> {
                if (prefs.avoidUneven()) {
                    accessibilityPenalty += prefs.profile() == MobilityProfileType.WHEELCHAIR ? 520.0 : 260.0;
                    warnings.add("Uneven pavement surface");
                }
            }
            case POTHOLED -> {
                if (prefs.avoidUneven()) {
                    accessibilityPenalty += 900.0;
                    unsuitable = true;
                    warnings.add("Potholes / damaged surface detected");
                } else {
                    accessibilityPenalty += 120.0;
                    warnings.add("Potholes present");
                }
            }
            case UNKNOWN -> {
                uncertaintyPenalty += prefs.avoidUnknown() ? 160.0 : 60.0;
                warnings.add("Surface condition is UNKNOWN");
            }
        }

        // 7. Verification status & single-image measurement limits (slope/width)
        VerificationStatus status = seg.getVerificationStatus() != null
                ? seg.getVerificationStatus()
                : VerificationStatus.UNKNOWN;

        if (status == VerificationStatus.UNKNOWN) {
            uncertaintyPenalty += prefs.avoidUnknown() ? 180.0 : 75.0;
            warnings.add("Segment accessibility has not been verified (UNKNOWN)");
        } else if (status == VerificationStatus.PARTIAL || seg.getConfidenceScore() < confidenceThreshold) {
            uncertaintyPenalty += prefs.avoidUnknown() ? 95.0 : 40.0;
            warnings.add(String.format("Partial/low confidence observation (%.0f%%)", seg.getConfidenceScore() * 100));
        }

        if (!Boolean.TRUE.equals(seg.getSlopeVerified()) || !Boolean.TRUE.equals(seg.getWidthVerified())) {
            uncertaintyPenalty += 15.0;
        }

        double totalCost = distanceCost + accessibilityPenalty + uncertaintyPenalty;

        String suitability;
        if (unsuitable) {
            suitability = "UNSUITABLE";
        } else if (status == VerificationStatus.UNKNOWN || surface == SurfaceQuality.UNKNOWN) {
            suitability = "UNVERIFIED";
        } else if (accessibilityPenalty > 80.0 || !warnings.isEmpty()) {
            suitability = "CAUTION";
        } else {
            suitability = "SUITABLE";
        }

        return SegmentScoreBreakdown.builder()
                .segmentId(seg.getId())
                .segmentName(seg.getName())
                .distanceCost(round2(distanceCost))
                .accessibilityPenalty(round2(accessibilityPenalty))
                .uncertaintyPenalty(round2(uncertaintyPenalty))
                .totalCost(round2(totalCost))
                .suitability(suitability)
                .warnings(warnings)
                .build();
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public record EffectivePreferences(
            MobilityProfileType profile,
            boolean avoidStairs,
            boolean preferRamps,
            boolean avoidUneven,
            boolean avoidUnknown
    ) {}
}
