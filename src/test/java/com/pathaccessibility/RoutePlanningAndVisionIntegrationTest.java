package com.pathaccessibility;

import com.pathaccessibility.dto.RouteDtos.RouteComparisonResponse;
import com.pathaccessibility.dto.RouteDtos.RouteRequest;
import com.pathaccessibility.entity.CampusNode;
import com.pathaccessibility.enums.MobilityProfileType;
import com.pathaccessibility.enums.RoutingAlgorithm;
import com.pathaccessibility.repository.CampusNodeRepository;
import com.pathaccessibility.service.RoutePlanningService;
import com.pathaccessibility.service.VisionAnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RoutePlanningAndVisionIntegrationTest {

    @Autowired
    private CampusNodeRepository nodeRepository;

    @Autowired
    private com.pathaccessibility.service.CampusService campusService;

    @Autowired
    private RoutePlanningService routePlanningService;

    @Autowired
    private VisionAnalysisService visionAnalysisService;

    @Test
    void wheelchairAStarAvoidsStairsShortcutAndFindsRampRoute() {
        CampusNode ece = nodeRepository.findByCode("ECE_13").orElseThrow();
        CampusNode som = nodeRepository.findByCode("SOM_16").orElseThrow();

        RouteRequest req = new RouteRequest();
        req.setStartNodeId(ece.getId());
        req.setEndNodeId(som.getId());
        req.setAlgorithm(RoutingAlgorithm.ASTAR);
        req.setProfileType(MobilityProfileType.WHEELCHAIR);

        RouteComparisonResponse res = routePlanningService.findAndCompareRoutes(req);

        assertThat(res.getAccessibleRoute().isFound()).isTrue();
        assertThat(res.getShortestBaselineRoute().isFound()).isTrue();
        // Shortest baseline takes "ECE (13) Amphitheater Steps to SOM (16)";
        // Accessible route avoids stairs via Workshop (10) -> First Year (15) -> SOM (16).
        assertThat(res.getAccessibleRoute().getSteps())
                .noneMatch(s -> Boolean.TRUE.equals(s.getHasStairs()));
        assertThat(res.getAccessibleRoute().getSteps())
                .allSatisfy(s -> assertThat(s.getPathPoints()).hasSizeGreaterThanOrEqualTo(2));
        assertThat(res.getShortestBaselineRoute().getTotalAccessibilityPenalty())
                .isGreaterThan(res.getAccessibleRoute().getTotalAccessibilityPenalty());
    }

    @Test
    void dijkstraAlsoFindsAccessiblePath() {
        CampusNode gate = nodeRepository.findByCode("MAIN_GATE").orElseThrow();
        CampusNode portal = nodeRepository.findByCode("PORTAL_6").orElseThrow();

        RouteRequest req = new RouteRequest();
        req.setStartNodeId(gate.getId());
        req.setEndNodeId(portal.getId());
        req.setAlgorithm(RoutingAlgorithm.DIJKSTRA);
        req.setProfileType(MobilityProfileType.STEP_FREE);

        RouteComparisonResponse res = routePlanningService.findAndCompareRoutes(req);

        assertThat(res.getAccessibleRoute().isFound()).isTrue();
        assertThat(res.getAccessibleRoute().getSteps())
                .noneMatch(s -> Boolean.TRUE.equals(s.getHasStairs()));
        assertThat(res.getAccessibleRoute().getSteps())
                .allSatisfy(s -> assertThat(s.getInstruction()).contains("meters"));
        assertThat(res.getAccessibleRoute().getSimpleVoiceDirections())
                .isNotEmpty()
                .anyMatch(line -> line.startsWith("Start at Main Gate"))
                .anyMatch(line -> line.startsWith("You reached "));
        assertThat(res.getAccessibleRoute().getSteps())
                .anyMatch(s -> s.getTurnDirection().contains("LEFT") || s.getTurnDirection().contains("RIGHT"));
    }

    @Test
    void campusPlacesAreNaturallyOrdered() {
        var graph = campusService.getCampusGraph();
        var placeNames = graph.getNodes().stream()
                .filter(n -> n.getCategory() != com.pathaccessibility.enums.NodeCategory.JUNCTION)
                .map(n -> n.getName())
                .toList();

        assertThat(placeNames.get(0)).isEqualTo("Main Gate");
        assertThat(placeNames).contains(
                "1. Silver Jubilee Block",
                "Central Monument Plaza",
                "23. Medical Block",
                "26. Boys Hostel 1",
                "20S. Girls Hostel South Wing",
                "Central Lawn & OAT"
        );
        assertThat(placeNames.indexOf("1. Silver Jubilee Block"))
                .isLessThan(placeNames.indexOf("3. Central Classrooms Wing"));
        assertThat(placeNames.indexOf("3. Central Classrooms Wing"))
                .isLessThan(placeNames.indexOf("19. Civil Engineering Block"));
        assertThat(placeNames.indexOf("6. Portal / Admin Block"))
                .isLessThan(placeNames.indexOf("20. Girls Hostel"));
    }

    @Test
    void routeDirectionsSupportTamilAndHindiLanguages() {
        CampusNode gate = nodeRepository.findByCode("MAIN_GATE").orElseThrow();
        CampusNode som = nodeRepository.findByCode("SOM_16").orElseThrow();

        RouteRequest taReq = new RouteRequest();
        taReq.setStartNodeId(gate.getId());
        taReq.setEndNodeId(som.getId());
        taReq.setLanguage("TA");
        var taRes = routePlanningService.findAndCompareRoutes(taReq);
        assertThat(taRes.getAccessibleRoute().getLanguage()).isEqualTo("TA");
        assertThat(taRes.getAccessibleRoute().getSimpleVoiceDirections())
                .anyMatch(s -> s.contains("மீட்டர்"))
                .anyMatch(s -> s.contains("தொடங்குங்கள்"));

        RouteRequest hiReq = new RouteRequest();
        hiReq.setStartNodeId(gate.getId());
        hiReq.setEndNodeId(som.getId());
        hiReq.setLanguage("HI");
        var hiRes = routePlanningService.findAndCompareRoutes(hiReq);
        assertThat(hiRes.getAccessibleRoute().getLanguage()).isEqualTo("HI");
        assertThat(hiRes.getAccessibleRoute().getSimpleVoiceDirections())
                .anyMatch(s -> s.contains("मीटर"))
                .anyMatch(s -> s.contains("शुरू करें"));

        RouteRequest knReq = new RouteRequest();
        knReq.setStartNodeId(gate.getId());
        knReq.setEndNodeId(som.getId());
        knReq.setLanguage("KN");
        var knRes = routePlanningService.findAndCompareRoutes(knReq);
        assertThat(knRes.getAccessibleRoute().getLanguage()).isEqualTo("KN");
        assertThat(knRes.getAccessibleRoute().getSimpleVoiceDirections())
                .anyMatch(s -> s.contains("ಮೀಟರ್"))
                .anyMatch(s -> s.contains("ಪ್ರಾರಂಭಿಸಿ"));
    }

    @Test
    void javaVisionAnalyzerProcessesUploadedImage() throws Exception {
        BufferedImage img = new BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.LIGHT_GRAY);
        g.fillRect(0, 0, 120, 120);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);

        MockMultipartFile file = new MockMultipartFile(
                "image", "campus_ramp_test.png", "image/png", baos.toByteArray()
        );

        var result = visionAnalysisService.analyzeImage(file, null, 12.972, 77.595, false);

        assertThat(result.getObservationId()).isNotNull();
        assertThat(result.getDetections()).isNotEmpty();
        assertThat(result.getUncertaintyNotice()).contains("UNKNOWN");
    }
}
