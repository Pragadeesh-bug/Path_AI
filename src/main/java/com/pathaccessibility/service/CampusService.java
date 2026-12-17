package com.pathaccessibility.service;

import com.pathaccessibility.dto.CampusDtos.*;
import com.pathaccessibility.dto.ReportDtos.*;
import com.pathaccessibility.entity.CampusNode;
import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.entity.PathwayReport;
import com.pathaccessibility.entity.RouteEvaluationLog;
import com.pathaccessibility.enums.*;
import com.pathaccessibility.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CampusService {

    private final CampusNodeRepository nodeRepository;
    private final PathSegmentRepository segmentRepository;
    private final PathwayReportRepository reportRepository;
    private final VisionObservationRepository observationRepository;
    private final RouteEvaluationLogRepository evaluationLogRepository;
    private final VisionAnalysisService visionAnalysisService;
    private final ObjectMapper objectMapper;

    @Value("${app.campus.name:College Campus Pilot}")
    private String defaultCampusName;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public CampusGraphDto getCampusGraph() {
        List<CampusNode> nodes = new ArrayList<>(nodeRepository.findAll());
        nodes.sort(NATURAL_NODE_COMPARATOR);
        List<PathSegment> segments = segmentRepository.findAll();

        String campusTitle = nodes.stream()
                .map(CampusNode::getCampusName)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(defaultCampusName);

        boolean imageMode = RoutePlanningService.isImageCoordinateSpace(nodes);

        return CampusGraphDto.builder()
                .campusName(campusTitle)
                .mapMode(imageMode ? "IMAGE" : "GEO")
                .mapImageUrl(imageMode ? "/images/college-campus-map.jpg" : null)
                .imageWidth(imageMode ? 1248 : null)
                .imageHeight(imageMode ? 832 : null)
                .nodes(nodes.stream().map(CampusService::toNodeDto).toList())
                .segments(segments.stream().map(CampusService::toSegmentDto).toList())
                .build();
    }

    private static final Comparator<CampusNode> NATURAL_NODE_COMPARATOR = (a, b) -> {
        int catPriA = categoryOrder(a.getCategory());
        int catPriB = categoryOrder(b.getCategory());
        if (catPriA != catPriB) {
            return Integer.compare(catPriA, catPriB);
        }
        return compareNaturalNames(a.getName(), b.getName());
    };

    private static int categoryOrder(NodeCategory cat) {
        if (cat == null) return 5;
        return switch (cat) {
            case GATE -> 0;
            case PARKING -> 1;
            case SPORTS -> 2;
            case JUNCTION -> 9;
            default -> 3;
        };
    }

    private static int compareNaturalNames(String s1, String s2) {
        if (s1 == null) return s2 == null ? 0 : -1;
        if (s2 == null) return 1;
        String[] p1 = s1.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        String[] p2 = s2.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        int len = Math.min(p1.length, p2.length);
        for (int i = 0; i < len; i++) {
            boolean d1 = !p1[i].isEmpty() && Character.isDigit(p1[i].charAt(0));
            boolean d2 = !p2[i].isEmpty() && Character.isDigit(p2[i].charAt(0));
            if (d1 && d2) {
                int cmp = Integer.compare(Integer.parseInt(p1[i]), Integer.parseInt(p2[i]));
                if (cmp != 0) return cmp;
            } else {
                int cmp = p1[i].compareToIgnoreCase(p2[i]);
                if (cmp != 0) return cmp;
            }
        }
        return Integer.compare(p1.length, p2.length);
    }

    @Transactional
    public CampusNodeDto createNode(CreateNodeRequest req) {
        String code = "NODE_" + System.currentTimeMillis();
        CampusNode node = nodeRepository.save(CampusNode.builder()
                .code(code)
                .name(req.getName().trim())
                .category(req.getCategory())
                .latitude(req.getLatitude())
                .longitude(req.getLongitude())
                .description(req.getDescription())
                .campusName(req.getCampusName() != null ? req.getCampusName() : defaultCampusName)
                .accessibleEntrance(req.getAccessibleEntrance())
                .build());
        return toNodeDto(node);
    }

    @Transactional
    public PathSegmentDto createSegment(CreateSegmentRequest req) {
        CampusNode start = nodeRepository.findById(req.getStartNodeId())
                .orElseThrow(() -> new IllegalArgumentException("Start node not found"));
        CampusNode end = nodeRepository.findById(req.getEndNodeId())
                .orElseThrow(() -> new IllegalArgumentException("End node not found"));

        boolean imageMode = RoutePlanningService.isImageCoordinateSpace(List.of(start, end));
        double distance = req.getDistanceMeters() > 0
                ? req.getDistanceMeters()
                : Math.max(5.0, RoutePlanningService.distanceMeters(start, end, imageMode));

        PathSegment seg = segmentRepository.save(PathSegment.builder()
                .name(req.getName().trim())
                .startNode(start)
                .endNode(end)
                .bidirectional(req.isBidirectional())
                .distanceMeters(Math.round(distance * 10.0) / 10.0)
                .hasStairs(req.getHasStairs())
                .hasRamp(req.getHasRamp())
                .hasCrossing(req.getHasCrossing())
                .hasObstacle(req.getHasObstacle())
                .isBlocked(req.getIsBlocked())
                .slopeVerified(false)
                .widthVerified(false)
                .surfaceQuality(req.getSurfaceQuality() != null ? req.getSurfaceQuality() : SurfaceQuality.UNKNOWN)
                .verificationStatus(req.getVerificationStatus() != null ? req.getVerificationStatus() : VerificationStatus.UNKNOWN)
                .confidenceScore(req.getConfidenceScore())
                .notes(req.getNotes())
                .build());
        return toSegmentDto(seg);
    }

    @Transactional
    public PathSegmentDto updateSegment(Long segmentId, UpdateSegmentRequest req) {
        PathSegment seg = segmentRepository.findById(segmentId)
                .orElseThrow(() -> new IllegalArgumentException("Segment not found"));

        if (req.getHasStairs() != null) seg.setHasStairs(req.getHasStairs());
        if (req.getHasRamp() != null) seg.setHasRamp(req.getHasRamp());
        if (req.getHasCrossing() != null) seg.setHasCrossing(req.getHasCrossing());
        if (req.getHasObstacle() != null) seg.setHasObstacle(req.getHasObstacle());
        if (req.getIsBlocked() != null) seg.setIsBlocked(req.getIsBlocked());
        if (req.getSlopeVerified() != null) seg.setSlopeVerified(req.getSlopeVerified());
        if (req.getWidthVerified() != null) seg.setWidthVerified(req.getWidthVerified());
        if (req.getSurfaceQuality() != null) seg.setSurfaceQuality(req.getSurfaceQuality());
        if (req.getVerificationStatus() != null) seg.setVerificationStatus(req.getVerificationStatus());
        if (req.getConfidenceScore() != null) seg.setConfidenceScore(req.getConfidenceScore());
        if (req.getNotes() != null) seg.setNotes(req.getNotes());
        seg.setLastObservedAt(Instant.now());

        return toSegmentDto(segmentRepository.save(seg));
    }

    @Transactional
    public ReportDto createReport(CreateReportRequest req) {
        PathSegment seg = segmentRepository.findById(req.getSegmentId())
                .orElseThrow(() -> new IllegalArgumentException("Segment not found"));

        PathwayReport report = reportRepository.save(PathwayReport.builder()
                .segment(seg)
                .reporterName(req.getReporterName() != null && !req.getReporterName().isBlank()
                        ? req.getReporterName().trim() : "Campus User")
                .featureType(req.getFeatureType())
                .severity(req.getSeverity() != null ? req.getSeverity().toUpperCase(Locale.ROOT) : "MEDIUM")
                .description(req.getDescription().trim())
                .imageUrl(req.getImageUrl())
                .status(ReportStatus.PENDING)
                .build());

        return toReportDto(report);
    }

    public List<ReportDto> getReports() {
        return reportRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(CampusService::toReportDto)
                .toList();
    }

    @Transactional
    public ReportDto updateReportStatus(Long reportId, UpdateReportStatusRequest req) {
        PathwayReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Report not found"));

        report.setStatus(req.getStatus());
        report = reportRepository.save(report);

        if (Boolean.TRUE.equals(req.getApplyToSegment())
                && (req.getStatus() == ReportStatus.VERIFIED || req.getStatus() == ReportStatus.RESOLVED)) {
            PathSegment seg = report.getSegment();
            if (req.getStatus() == ReportStatus.RESOLVED) {
                seg.setIsBlocked(false);
                seg.setHasObstacle(false);
                seg.setVerificationStatus(VerificationStatus.VERIFIED);
                seg.setConfidenceScore(0.92);
            } else {
                applyReportedFeature(seg, report.getFeatureType());
            }
            seg.setLastObservedAt(Instant.now());
            segmentRepository.save(seg);
        }
        return toReportDto(report);
    }

    /**
     * Imports pedestrian footpaths and campus landmarks from OpenStreetMap Nominatim + Overpass API
     * for any college specified by name or coordinates.
     */
    @Transactional
    public OsmImportResponse importFromOpenStreetMap(OsmImportRequest req) {
        double centerLat;
        double centerLng;
        String campusName = req.getCollegeQuery() != null && !req.getCollegeQuery().isBlank()
                ? req.getCollegeQuery().trim()
                : "Imported College Campus";

        try {
            if (req.getLatitude() != null && req.getLongitude() != null) {
                centerLat = req.getLatitude();
                centerLng = req.getLongitude();
            } else if (req.getCollegeQuery() != null && !req.getCollegeQuery().isBlank()) {
                double[] coords = geocodeCollege(req.getCollegeQuery().trim());
                centerLat = coords[0];
                centerLng = coords[1];
            } else {
                throw new IllegalArgumentException("Provide either a college name or latitude/longitude.");
            }

            int radius = req.getRadiusMeters() != null
                    ? Math.max(150, Math.min(1000, req.getRadiusMeters()))
                    : 400;

            String overpassQuery = String.format(Locale.US, """
                    [out:json][timeout:20];
                    (
                      way["highway"~"footway|pedestrian|path|steps|cycleway|service"](around:%d,%.6f,%.6f);
                      node["amenity"~"university|college|library|cafe|hospital"](around:%d,%.6f,%.6f);
                    );
                    out body;
                    >;
                    out skel qt;
                    """, radius, centerLat, centerLng, radius, centerLat, centerLng);

            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://overpass-api.de/api/interpreter"))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("User-Agent", "PathAccessibilityAI-CollegeProject/1.0")
                    .POST(HttpRequest.BodyPublishers.ofString("data=" + URLEncoder.encode(overpassQuery, StandardCharsets.UTF_8)))
                    .build();

            HttpResponse<String> resp = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("Overpass API returned HTTP " + resp.statusCode());
            }

            JsonNode root = objectMapper.readTree(resp.body());
            JsonNode elements = root.path("elements");
            if (!elements.isArray() || elements.isEmpty()) {
                throw new IllegalStateException("No OpenStreetMap pedestrian ways found near that campus location.");
            }

            Map<Long, double[]> osmCoords = new HashMap<>();
            Map<Long, String> osmNodeNames = new HashMap<>();
            List<JsonNode> ways = new ArrayList<>();

            for (JsonNode el : elements) {
                String type = el.path("type").asString("");
                if ("node".equals(type)) {
                    long id = el.path("id").asLong();
                    double lat = el.path("lat").asDouble();
                    double lon = el.path("lon").asDouble();
                    osmCoords.put(id, new double[]{lat, lon});
                    JsonNode tags = el.path("tags");
                    if (tags.has("name")) {
                        osmNodeNames.put(id, tags.path("name").asString());
                    }
                } else if ("way".equals(type)) {
                    ways.add(el);
                }
            }

            if (ways.isEmpty()) {
                throw new IllegalStateException("No walkable paths found in OpenStreetMap for that area.");
            }

            if (req.isReplaceExisting()) {
                evaluationLogRepository.deleteAll();
                reportRepository.deleteAll();
                observationRepository.deleteAll();
                segmentRepository.deleteAll();
                nodeRepository.deleteAll();
            }

            Map<Long, CampusNode> savedNodesByOsmId = new HashMap<>();
            int nodesCreated = 0;
            int segmentsCreated = 0;

            int maxWays = Math.min(ways.size(), 45);
            for (int w = 0; w < maxWays; w++) {
                JsonNode way = ways.get(w);
                JsonNode wayNodes = way.path("nodes");
                if (!wayNodes.isArray() || wayNodes.size() < 2) continue;

                JsonNode tags = way.path("tags");
                String highway = tags.path("highway").asString("footway");
                String wayName = tags.path("name").asString("");
                if (wayName.isBlank()) {
                    wayName = "Campus " + highway + " #" + (w + 1);
                }

                Boolean hasStairs = "steps".equalsIgnoreCase(highway) ? Boolean.TRUE : null;
                Boolean hasRamp = tags.has("ramp") ? "yes".equalsIgnoreCase(tags.path("ramp").asString()) : null;
                String surfaceTag = tags.path("surface").asString("");
                SurfaceQuality surface = mapOsmSurface(surfaceTag);
                VerificationStatus status = (hasStairs != null || hasRamp != null || surface != SurfaceQuality.UNKNOWN)
                        ? VerificationStatus.PARTIAL
                        : VerificationStatus.UNKNOWN;

                for (int i = 0; i < wayNodes.size() - 1; i++) {
                    long n1Id = wayNodes.get(i).asLong();
                    long n2Id = wayNodes.get(i + 1).asLong();
                    if (!osmCoords.containsKey(n1Id) || !osmCoords.containsKey(n2Id)) continue;

                    CampusNode node1 = savedNodesByOsmId.computeIfAbsent(n1Id, id -> {
                        double[] c = osmCoords.get(id);
                        String nm = osmNodeNames.getOrDefault(id, "Junction " + id % 10000);
                        return nodeRepository.save(CampusNode.builder()
                                .code("OSM_" + id + "_" + System.nanoTime() % 1000)
                                .name(nm)
                                .category(osmNodeNames.containsKey(id) ? NodeCategory.ACADEMIC : NodeCategory.JUNCTION)
                                .latitude(c[0])
                                .longitude(c[1])
                                .campusName(campusName)
                                .description("Imported from OpenStreetMap")
                                .build());
                    });

                    CampusNode node2 = savedNodesByOsmId.computeIfAbsent(n2Id, id -> {
                        double[] c = osmCoords.get(id);
                        String nm = osmNodeNames.getOrDefault(id, "Junction " + id % 10000);
                        return nodeRepository.save(CampusNode.builder()
                                .code("OSM_" + id + "_" + System.nanoTime() % 1000)
                                .name(nm)
                                .category(osmNodeNames.containsKey(id) ? NodeCategory.ACADEMIC : NodeCategory.JUNCTION)
                                .latitude(c[0])
                                .longitude(c[1])
                                .campusName(campusName)
                                .description("Imported from OpenStreetMap")
                                .build());
                    });

                    double dist = Math.max(3.0, RoutePlanningService.haversineMeters(node1, node2));
                    segmentRepository.save(PathSegment.builder()
                            .name(wayName)
                            .startNode(node1)
                            .endNode(node2)
                            .bidirectional(true)
                            .distanceMeters(Math.round(dist * 10.0) / 10.0)
                            .hasStairs(hasStairs)
                            .hasRamp(hasRamp)
                            .surfaceQuality(surface)
                            .verificationStatus(status)
                            .confidenceScore(status == VerificationStatus.PARTIAL ? 0.65 : 0.0)
                            .notes("OSM highway=" + highway + (surfaceTag.isBlank() ? "" : ", surface=" + surfaceTag))
                            .build());
                    segmentsCreated++;
                }
            }
            nodesCreated = savedNodesByOsmId.size();

            return OsmImportResponse.builder()
                    .campusName(campusName)
                    .centerLatitude(centerLat)
                    .centerLongitude(centerLng)
                    .importedNodes(nodesCreated)
                    .importedSegments(segmentsCreated)
                    .message("Successfully imported OpenStreetMap pedestrian graph for " + campusName)
                    .build();
        } catch (Exception ex) {
            log.warn("OSM import failed: {}", ex.getMessage());
            throw new IllegalStateException("OSM import error: " + ex.getMessage(), ex);
        }
    }

    public EvaluationDashboardDto getEvaluationDashboard() {
        List<PathSegment> segments = segmentRepository.findAll();
        long verified = segments.stream().filter(s -> s.getVerificationStatus() == VerificationStatus.VERIFIED).count();
        long partial = segments.stream().filter(s -> s.getVerificationStatus() == VerificationStatus.PARTIAL).count();
        long unknown = segments.stream().filter(s -> s.getVerificationStatus() == VerificationStatus.UNKNOWN).count();

        double avgConf = segments.isEmpty() ? 0.0
                : segments.stream().mapToDouble(PathSegment::getConfidenceScore).average().orElse(0.0);

        var observations = observationRepository.findAll();
        long lowConfObs = observations.stream().filter(o -> o.isLowConfidenceFlag()).count();

        Map<String, Long> featureDist = new LinkedHashMap<>();
        observations.forEach(o -> featureDist.merge(o.getPrimaryFeature().name(), 1L, Long::sum));

        var reports = reportRepository.findAll();
        long pendingReports = reports.stream().filter(r -> r.getStatus() == ReportStatus.PENDING).count();

        List<RouteEvaluationLog> logs = evaluationLogRepository.findTop50ByOrderByCreatedAtDesc();
        OptionalDouble avgRating = logs.stream()
                .map(RouteEvaluationLog::getUserRating)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .average();

        List<RouteLogSummary> recentSummaries = logs.stream().limit(10).map(l -> RouteLogSummary.builder()
                .id(l.getId())
                .algorithm(l.getAlgorithm().name())
                .profileType(l.getProfileType().name())
                .totalDistanceMeters(l.getTotalDistanceMeters())
                .totalCost(l.getTotalCost())
                .unknownSegmentsCount(l.getUnknownSegmentsCount())
                .warningsCount(l.getWarningsCount())
                .userRating(l.getUserRating())
                .createdAt(l.getCreatedAt())
                .build()).toList();

        return EvaluationDashboardDto.builder()
                .totalNodes(nodeRepository.count())
                .totalSegments(segments.size())
                .verifiedSegments(verified)
                .partialSegments(partial)
                .unknownSegments(unknown)
                .totalObservations(observations.size())
                .lowConfidenceObservations(lowConfObs)
                .totalReports(reports.size())
                .pendingReports(pendingReports)
                .totalRoutesEvaluated(evaluationLogRepository.count())
                .averageUserRating(avgRating.isPresent() ? Math.round(avgRating.getAsDouble() * 100.0) / 100.0 : null)
                .averageConfidenceScore(Math.round(avgConf * 100.0) / 100.0)
                .visionEngineStatus(visionAnalysisService.getEngineStatus())
                .featureDistribution(featureDist)
                .recentEvaluations(recentSummaries)
                .build();
    }

    private double[] geocodeCollege(String query) throws Exception {
        String url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q="
                + URLEncoder.encode(query, StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "PathAccessibilityAI-CollegeProject/1.0")
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        JsonNode arr = objectMapper.readTree(resp.body());
        if (!arr.isArray() || arr.isEmpty()) {
            throw new IllegalArgumentException("Could not find college location on OpenStreetMap: " + query);
        }
        return new double[]{
                Double.parseDouble(arr.get(0).path("lat").asString()),
                Double.parseDouble(arr.get(0).path("lon").asString())
        };
    }

    private static SurfaceQuality mapOsmSurface(String surfaceTag) {
        if (surfaceTag == null || surfaceTag.isBlank()) return SurfaceQuality.UNKNOWN;
        String s = surfaceTag.toLowerCase(Locale.ROOT);
        if (s.contains("asphalt") || s.contains("paved") || s.contains("concrete")) return SurfaceQuality.SMOOTH;
        if (s.contains("paving_stones") || s.contains("brick") || s.contains("compacted")) return SurfaceQuality.MODERATE;
        if (s.contains("cobble") || s.contains("gravel") || s.contains("unpaved") || s.contains("dirt")) return SurfaceQuality.UNEVEN;
        return SurfaceQuality.UNKNOWN;
    }

    private static void applyReportedFeature(PathSegment seg, DetectedFeatureType type) {
        switch (type) {
            case STAIRS -> seg.setHasStairs(true);
            case RAMP -> {
                seg.setHasRamp(true);
                seg.setHasStairs(false);
            }
            case POTHOLE -> seg.setSurfaceQuality(SurfaceQuality.POTHOLED);
            case UNEVEN_SURFACE -> seg.setSurfaceQuality(SurfaceQuality.UNEVEN);
            case OBSTACLE -> seg.setHasObstacle(true);
            case BLOCKED_PATH -> seg.setIsBlocked(true);
            case CROSSING -> seg.setHasCrossing(true);
            case CLEAR_WALKWAY, SIDEWALK -> {
                seg.setHasObstacle(false);
                seg.setIsBlocked(false);
                seg.setSurfaceQuality(SurfaceQuality.SMOOTH);
            }
            case UNKNOWN -> { }
        }
        seg.setVerificationStatus(VerificationStatus.VERIFIED);
        seg.setConfidenceScore(0.90);
    }

    public static CampusNodeDto toNodeDto(CampusNode n) {
        return CampusNodeDto.builder()
                .id(n.getId())
                .code(n.getCode())
                .name(n.getName())
                .category(n.getCategory())
                .latitude(n.getLatitude())
                .longitude(n.getLongitude())
                .description(n.getDescription())
                .campusName(n.getCampusName())
                .accessibleEntrance(n.getAccessibleEntrance())
                .build();
    }

    public static PathSegmentDto toSegmentDto(PathSegment s) {
        return PathSegmentDto.builder()
                .id(s.getId())
                .name(s.getName())
                .startNodeId(s.getStartNode().getId())
                .startNodeName(s.getStartNode().getName())
                .startLat(s.getStartNode().getLatitude())
                .startLng(s.getStartNode().getLongitude())
                .endNodeId(s.getEndNode().getId())
                .endNodeName(s.getEndNode().getName())
                .endLat(s.getEndNode().getLatitude())
                .endLng(s.getEndNode().getLongitude())
                .bidirectional(s.isBidirectional())
                .distanceMeters(s.getDistanceMeters())
                .hasStairs(s.getHasStairs())
                .hasRamp(s.getHasRamp())
                .hasCrossing(s.getHasCrossing())
                .hasObstacle(s.getHasObstacle())
                .isBlocked(s.getIsBlocked())
                .slopeVerified(s.getSlopeVerified())
                .widthVerified(s.getWidthVerified())
                .surfaceQuality(s.getSurfaceQuality())
                .verificationStatus(s.getVerificationStatus())
                .confidenceScore(s.getConfidenceScore())
                .lastObservedAt(s.getLastObservedAt())
                .pathPoints(parsePathPoints(s))
                .notes(s.getNotes())
                .build();
    }

    public static List<double[]> parsePathPoints(PathSegment s) {
        String json = s.getWaypointsJson();
        if (json != null && !json.isBlank()) {
            try {
                List<double[]> pts = new ArrayList<>();
                String trimmed = json.trim();
                if (trimmed.startsWith("[[") && trimmed.endsWith("]]")) {
                    String inner = trimmed.substring(2, trimmed.length() - 2);
                    for (String pair : inner.split("\\],\\s*\\[")) {
                        String[] nums = pair.split(",");
                        if (nums.length >= 2) {
                            pts.add(new double[]{
                                    Double.parseDouble(nums[0].trim()),
                                    Double.parseDouble(nums[1].trim())
                            });
                        }
                    }
                }
                if (pts.size() >= 2) {
                    return pts;
                }
            } catch (Exception ignored) {
            }
        }
        return List.of(
                new double[]{s.getStartNode().getLatitude(), s.getStartNode().getLongitude()},
                new double[]{s.getEndNode().getLatitude(), s.getEndNode().getLongitude()}
        );
    }

    public static ReportDto toReportDto(PathwayReport r) {
        return ReportDto.builder()
                .id(r.getId())
                .segmentId(r.getSegment().getId())
                .segmentName(r.getSegment().getName())
                .reporterName(r.getReporterName())
                .featureType(r.getFeatureType())
                .severity(r.getSeverity())
                .description(r.getDescription())
                .imageUrl(r.getImageUrl())
                .status(r.getStatus())
                .createdAt(r.getCreatedAt())
                .build();
    }
}
