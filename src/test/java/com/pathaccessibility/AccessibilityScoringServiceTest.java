package com.pathaccessibility;

import com.pathaccessibility.dto.RouteDtos.RouteRequest;
import com.pathaccessibility.dto.RouteDtos.SegmentScoreBreakdown;
import com.pathaccessibility.entity.CampusNode;
import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.NodeCategory;
import com.pathaccessibility.enums.SurfaceQuality;
import com.pathaccessibility.enums.VerificationStatus;
import com.pathaccessibility.service.AccessibilityScoringService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccessibilityScoringServiceTest {

    private final AccessibilityScoringService scoringService = new AccessibilityScoringService();

    @Test
    void wheelchairProfileHeavilyPenalizesStairsAndMarksUnsuitable() {
        CampusNode a = CampusNode.builder().id(1L).code("A").name("A").category(NodeCategory.GATE).latitude(12.97).longitude(77.59).build();
        CampusNode b = CampusNode.builder().id(2L).code("B").name("B").category(NodeCategory.ADMIN).latitude(12.971).longitude(77.591).build();

        PathSegment stairsSeg = PathSegment.builder()
                .id(10L)
                .name("Admin Steps")
                .startNode(a)
                .endNode(b)
                .distanceMeters(50)
                .hasStairs(true)
                .hasRamp(false)
                .surfaceQuality(SurfaceQuality.SMOOTH)
                .verificationStatus(VerificationStatus.VERIFIED)
                .confidenceScore(0.95)
                .build();

        RouteRequest req = new RouteRequest();
        req.setProfileType(MobilityProfileType.WHEELCHAIR);

        SegmentScoreBreakdown score = scoringService.scoreSegment(stairsSeg, scoringService.resolvePreferences(req));

        assertThat(score.getSuitability()).isEqualTo("UNSUITABLE");
        assertThat(score.getAccessibilityPenalty()).isGreaterThanOrEqualTo(4000.0);
        assertThat(score.getWarnings()).anyMatch(w -> w.contains("stairs"));
    }

    @Test
    void missingDataRemainsUnknownAndIncursUncertaintyPenalty() {
        CampusNode a = CampusNode.builder().id(1L).code("A").name("A").category(NodeCategory.GATE).latitude(12.97).longitude(77.59).build();
        CampusNode b = CampusNode.builder().id(2L).code("B").name("B").category(NodeCategory.LIBRARY).latitude(12.971).longitude(77.591).build();

        PathSegment unknownSeg = PathSegment.builder()
                .id(11L)
                .name("Unverified Alley")
                .startNode(a)
                .endNode(b)
                .distanceMeters(60)
                .hasStairs(null)
                .hasRamp(null)
                .surfaceQuality(SurfaceQuality.UNKNOWN)
                .verificationStatus(VerificationStatus.UNKNOWN)
                .confidenceScore(0.0)
                .build();

        RouteRequest req = new RouteRequest();
        req.setProfileType(MobilityProfileType.WHEELCHAIR);

        SegmentScoreBreakdown score = scoringService.scoreSegment(unknownSeg, scoringService.resolvePreferences(req));

        assertThat(score.getSuitability()).isEqualTo("UNVERIFIED");
        assertThat(score.getUncertaintyPenalty()).isGreaterThan(300.0);
        assertThat(score.getWarnings()).anyMatch(w -> w.contains("UNKNOWN"));
    }
}
