package com.pathaccessibility.service;

import com.pathaccessibility.dto.RouteDtos.*;
import com.pathaccessibility.entity.CampusNode;
import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.entity.RouteEvaluationLog;
import com.pathaccessibility.enums.RoutingAlgorithm;
import com.pathaccessibility.repository.CampusNodeRepository;
import com.pathaccessibility.repository.PathSegmentRepository;
import com.pathaccessibility.repository.RouteEvaluationLogRepository;
import com.pathaccessibility.service.AccessibilityScoringService.EffectivePreferences;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Graph-based pedestrian route optimization supporting Dijkstra and A* algorithms.
 * Compares accessibility-aware recommendations against traditional shortest-distance routing.
 */
@Service
@RequiredArgsConstructor
public class RoutePlanningService {

    private static final String DISCLAIMER =
            "Assistive decision-support tool only. Exact slope, curb height, and clear path width cannot be " +
            "confirmed from a single image; unverified conditions remain marked UNKNOWN.";

    private final CampusNodeRepository nodeRepository;
    private final PathSegmentRepository segmentRepository;
    private final RouteEvaluationLogRepository evaluationLogRepository;
    private final AccessibilityScoringService scoringService;

    @Transactional
    public RouteComparisonResponse findAndCompareRoutes(RouteRequest req) {
        if (Objects.equals(req.getStartNodeId(), req.getEndNodeId())) {
            throw new IllegalArgumentException("Start and destination nodes must be different");
        }

        List<CampusNode> allNodes = nodeRepository.findAll();
        List<PathSegment> allSegments = segmentRepository.findAll();

        Map<Long, CampusNode> nodeMap = new HashMap<>();
        for (CampusNode n : allNodes) {
            nodeMap.put(n.getId(), n);
        }

        CampusNode start = nodeMap.get(req.getStartNodeId());
        CampusNode goal = nodeMap.get(req.getEndNodeId());
        if (start == null || goal == null) {
            throw new IllegalArgumentException("Invalid start or destination node ID");
        }

        EffectivePreferences prefs = scoringService.resolvePreferences(req);
        RoutingAlgorithm algorithm = req.getAlgorithm() != null ? req.getAlgorithm() : RoutingAlgorithm.ASTAR;
        String lang = normalizeLang(req.getLanguage());
        boolean imageMode = isImageCoordinateSpace(allNodes);

        Map<Long, List<DirectedEdge>> graph = buildAdjacencyList(allSegments, prefs);

        RouteResultDto accessibleRoute = runSearch(start, goal, nodeMap, graph, algorithm, prefs, false, imageMode, lang);
        RouteResultDto baselineShortest = runSearch(start, goal, nodeMap, graph, RoutingAlgorithm.DIJKSTRA, prefs, true, imageMode, lang);

        Long evalLogId = null;
        if (accessibleRoute.isFound()) {
            RouteEvaluationLog log = evaluationLogRepository.save(RouteEvaluationLog.builder()
                    .startNodeId(start.getId())
                    .endNodeId(goal.getId())
                    .algorithm(algorithm)
                    .profileType(prefs.profile())
                    .totalDistanceMeters(accessibleRoute.getTotalDistanceMeters())
                    .totalCost(accessibleRoute.getTotalCost())
                    .unknownSegmentsCount(accessibleRoute.getUnverifiedSegmentsCount())
                    .warningsCount(accessibleRoute.getBarrierWarningsCount())
                    .build());
            evalLogId = log.getId();
        }

        String summary = buildComparisonSummary(accessibleRoute, baselineShortest);

        return RouteComparisonResponse.builder()
                .evaluationLogId(evalLogId)
                .accessibleRoute(accessibleRoute)
                .shortestBaselineRoute(baselineShortest)
                .comparisonSummary(summary)
                .build();
    }

    @Transactional
    public void submitFeedback(RouteFeedbackRequest req) {
        RouteEvaluationLog log = evaluationLogRepository.findById(req.getEvaluationLogId())
                .orElseThrow(() -> new IllegalArgumentException("Route evaluation log not found"));
        log.setUserRating(req.getRating());
        log.setFeedbackComment(req.getComment());
        evaluationLogRepository.save(log);
    }

    private Map<Long, List<DirectedEdge>> buildAdjacencyList(List<PathSegment> segments, EffectivePreferences prefs) {
        Map<Long, List<DirectedEdge>> adj = new HashMap<>();
        for (PathSegment seg : segments) {
            SegmentScoreBreakdown score = scoringService.scoreSegment(seg, prefs);
            Long u = seg.getStartNode().getId();
            Long v = seg.getEndNode().getId();

            adj.computeIfAbsent(u, k -> new ArrayList<>())
                    .add(new DirectedEdge(seg, seg.getStartNode(), seg.getEndNode(), score));

            if (seg.isBidirectional()) {
                adj.computeIfAbsent(v, k -> new ArrayList<>())
                        .add(new DirectedEdge(seg, seg.getEndNode(), seg.getStartNode(), score));
            }
        }
        return adj;
    }

    private RouteResultDto runSearch(CampusNode start,
                                     CampusNode goal,
                                     Map<Long, CampusNode> nodeMap,
                                     Map<Long, List<DirectedEdge>> graph,
                                     RoutingAlgorithm algorithm,
                                     EffectivePreferences prefs,
                                     boolean distanceOnlyBaseline,
                                     boolean imageMode,
                                     String lang) {
        Map<Long, Double> gScore = new HashMap<>();
        Map<Long, DirectedEdge> cameFromEdge = new HashMap<>();
        Set<Long> closed = new HashSet<>();

        PriorityQueue<QueueNode> open = new PriorityQueue<>(Comparator.comparingDouble(QueueNode::fScore));

        gScore.put(start.getId(), 0.0);
        double h0 = (algorithm == RoutingAlgorithm.ASTAR && !distanceOnlyBaseline)
                ? distanceMeters(start, goal, imageMode)
                : 0.0;
        open.add(new QueueNode(start.getId(), h0));

        while (!open.isEmpty()) {
            QueueNode current = open.poll();
            if (closed.contains(current.nodeId())) {
                continue;
            }
            if (current.nodeId().equals(goal.getId())) {
                return buildRouteResult(start, goal, cameFromEdge, algorithm, prefs, distanceOnlyBaseline, lang);
            }
            closed.add(current.nodeId());

            for (DirectedEdge edge : graph.getOrDefault(current.nodeId(), List.of())) {
                Long nextId = edge.to().getId();
                if (closed.contains(nextId)) {
                    continue;
                }
                double edgeWeight = distanceOnlyBaseline
                        ? Math.max(1.0, edge.segment().getDistanceMeters())
                        : edge.score().getTotalCost();

                double tentativeG = gScore.getOrDefault(current.nodeId(), Double.POSITIVE_INFINITY) + edgeWeight;
                if (tentativeG < gScore.getOrDefault(nextId, Double.POSITIVE_INFINITY)) {
                    cameFromEdge.put(nextId, edge);
                    gScore.put(nextId, tentativeG);
                    double heuristic = (algorithm == RoutingAlgorithm.ASTAR && !distanceOnlyBaseline)
                            ? distanceMeters(nodeMap.get(nextId), goal, imageMode)
                            : 0.0;
                    open.add(new QueueNode(nextId, tentativeG + heuristic));
                }
            }
        }

        return RouteResultDto.builder()
                .found(false)
                .language(lang)
                .message("No pedestrian path connects the selected campus nodes.")
                .algorithm(algorithm)
                .profileType(prefs.profile())
                .steps(List.of())
                .overallWarnings(List.of("No connected route available"))
                .disclaimer(DISCLAIMER)
                .build();
    }

    private RouteResultDto buildRouteResult(CampusNode start,
                                            CampusNode goal,
                                            Map<Long, DirectedEdge> cameFromEdge,
                                            RoutingAlgorithm algorithm,
                                            EffectivePreferences prefs,
                                            boolean distanceOnlyBaseline,
                                            String lang) {
        LinkedList<DirectedEdge> path = new LinkedList<>();
        Long cursor = goal.getId();
        while (!cursor.equals(start.getId())) {
            DirectedEdge edge = cameFromEdge.get(cursor);
            if (edge == null) {
                break;
            }
            path.addFirst(edge);
            cursor = edge.from().getId();
        }

        List<RouteStepDto> steps = new ArrayList<>();
        double totalDist = 0.0;
        double totalCost = 0.0;
        double totalAccessPenalty = 0.0;
        double totalUncertainty = 0.0;
        int unverifiedCount = 0;
        int barrierWarningsCount = 0;
        Set<String> overallWarnings = new LinkedHashSet<>();

        int stepNum = 1;
        List<double[]> prevPoints = null;
        int totalSteps = path.size();
        for (DirectedEdge edge : path) {
            PathSegment seg = edge.segment();
            SegmentScoreBreakdown sc = edge.score();
            totalDist += seg.getDistanceMeters();
            totalCost += sc.getTotalCost();
            totalAccessPenalty += sc.getAccessibilityPenalty();
            totalUncertainty += sc.getUncertaintyPenalty();

            if ("UNVERIFIED".equals(sc.getSuitability())) {
                unverifiedCount++;
            }
            if (!sc.getWarnings().isEmpty()) {
                barrierWarningsCount += sc.getWarnings().size();
                overallWarnings.addAll(sc.getWarnings());
            }

            List<double[]> stepPoints = new ArrayList<>(CampusService.parsePathPoints(seg));
            if (!Objects.equals(edge.from().getId(), seg.getStartNode().getId())) {
                Collections.reverse(stepPoints);
            }

            boolean isFirst = (stepNum == 1);
            boolean isLast = (stepNum == totalSteps);
            String turnDir = computeTurnDirection(prevPoints, stepPoints, isFirst);
            String internalCurve = detectInternalCurve(stepPoints);
            String instruction = buildStepInstruction(stepNum, edge, sc, turnDir, internalCurve, isFirst, isLast, lang);

            steps.add(RouteStepDto.builder()
                    .stepNumber(stepNum++)
                    .segmentId(seg.getId())
                    .segmentName(seg.getName())
                    .fromNodeId(edge.from().getId())
                    .fromNodeName(edge.from().getName())
                    .fromLat(edge.from().getLatitude())
                    .fromLng(edge.from().getLongitude())
                    .toNodeId(edge.to().getId())
                    .toNodeName(edge.to().getName())
                    .toLat(edge.to().getLatitude())
                    .toLng(edge.to().getLongitude())
                    .distanceMeters(round1(seg.getDistanceMeters()))
                    .segmentCost(sc.getTotalCost())
                    .accessibilityPenalty(sc.getAccessibilityPenalty())
                    .uncertaintyPenalty(sc.getUncertaintyPenalty())
                    .hasStairs(seg.getHasStairs())
                    .hasRamp(seg.getHasRamp())
                    .hasObstacle(seg.getHasObstacle())
                    .isBlocked(seg.getIsBlocked())
                    .surfaceQuality(seg.getSurfaceQuality())
                    .verificationStatus(seg.getVerificationStatus())
                    .confidenceScore(seg.getConfidenceScore())
                    .suitability(sc.getSuitability())
                    .turnDirection(turnDir)
                    .warnings(sc.getWarnings())
                    .pathPoints(stepPoints)
                    .instruction(instruction)
                    .build());

            prevPoints = stepPoints;
        }

        // Average accessible pedestrian pace ~60 m/min (3.6 km/h)
        double minutes = round1(totalDist / 60.0);
        List<String> simpleVoice = buildSimpleVoiceDirections(start, goal, steps, lang);

        String message = distanceOnlyBaseline
                ? "Traditional shortest-distance baseline route"
                : String.format("Accessibility-aware route computed using %s for %s profile",
                algorithm.name(), prefs.profile().name());

        return RouteResultDto.builder()
                .found(true)
                .language(lang)
                .message(message)
                .algorithm(algorithm)
                .profileType(prefs.profile())
                .totalDistanceMeters(round1(totalDist))
                .totalCost(round1(totalCost))
                .totalAccessibilityPenalty(round1(totalAccessPenalty))
                .totalUncertaintyPenalty(round1(totalUncertainty))
                .estimatedWalkMinutes(minutes)
                .unverifiedSegmentsCount(unverifiedCount)
                .barrierWarningsCount(barrierWarningsCount)
                .steps(steps)
                .simpleVoiceDirections(simpleVoice)
                .overallWarnings(new ArrayList<>(overallWarnings))
                .disclaimer(DISCLAIMER)
                .build();
    }

    private String computeTurnDirection(List<double[]> prevPoints, List<double[]> currPoints, boolean isFirst) {
        if (isFirst || prevPoints == null || prevPoints.size() < 2 || currPoints == null || currPoints.size() < 2) {
            return "START";
        }
        double[] p1 = prevPoints.get(prevPoints.size() - 2);
        double[] p2 = prevPoints.get(prevPoints.size() - 1);
        double[] c1 = currPoints.get(0);
        double[] c2 = currPoints.get(1);

        // Vector in (East=lng, North=lat) coordinates
        double dx1 = p2[1] - p1[1];
        double dy1 = p2[0] - p1[0];
        double dx2 = c2[1] - c1[1];
        double dy2 = c2[0] - c1[0];

        if ((dx1 == 0 && dy1 == 0) || (dx2 == 0 && dy2 == 0)) {
            return "STRAIGHT";
        }

        double dot = dx1 * dx2 + dy1 * dy2;
        double cross = dx1 * dy2 - dy1 * dx2;
        double angleDeg = Math.toDegrees(Math.atan2(cross, dot));

        if (angleDeg >= 135.0) return "SHARP_LEFT";
        if (angleDeg >= 50.0) return "TURN_LEFT";
        if (angleDeg >= 22.0) return "SLIGHT_LEFT";
        if (angleDeg <= -135.0) return "SHARP_RIGHT";
        if (angleDeg <= -50.0) return "TURN_RIGHT";
        if (angleDeg <= -22.0) return "SLIGHT_RIGHT";
        return "STRAIGHT";
    }

    private String detectInternalCurve(List<double[]> pts) {
        if (pts == null || pts.size() < 3) return null;
        double maxAbs = 0;
        String curveDir = null;
        for (int i = 0; i < pts.size() - 2; i++) {
            double dx1 = pts.get(i + 1)[1] - pts.get(i)[1];
            double dy1 = pts.get(i + 1)[0] - pts.get(i)[0];
            double dx2 = pts.get(i + 2)[1] - pts.get(i + 1)[1];
            double dy2 = pts.get(i + 2)[0] - pts.get(i + 1)[0];
            if ((dx1 == 0 && dy1 == 0) || (dx2 == 0 && dy2 == 0)) continue;
            double deg = Math.toDegrees(Math.atan2(dx1 * dy2 - dy1 * dx2, dx1 * dx2 + dy1 * dy2));
            if (Math.abs(deg) > maxAbs && Math.abs(deg) >= 40.0) {
                maxAbs = Math.abs(deg);
                curveDir = deg > 0 ? "left" : "right";
            }
        }
        return curveDir;
    }

    private String buildStepInstruction(int stepNum,
                                        DirectedEdge edge,
                                        SegmentScoreBreakdown sc,
                                        String turnDir,
                                        String internalCurve,
                                        boolean isFirst,
                                        boolean isLast,
                                        String lang) {
        long meters = Math.round(edge.segment().getDistanceMeters());
        String toName = cleanPlaceName(edge.to().getName());
        String fromName = cleanPlaceName(edge.from().getName());

        StringBuilder sb = new StringBuilder();
        if ("START".equals(turnDir)) {
            sb.append(startPhrase(fromName, lang)).append(" ").append(turnPhrase("STRAIGHT", meters, lang));
        } else {
            sb.append(turnPhrase(turnDir, meters, lang));
        }
        if (internalCurve != null) {
            sb.append(" ").append(curvePhrase(internalCurve, lang));
        }
        if (isLast) {
            sb.append(" ").append(arrivePhrase(toName, lang));
        }
        if (Boolean.TRUE.equals(edge.segment().getHasRamp())) {
            sb.append(" ").append(rampPhrase(lang));
        }
        if (!sc.getWarnings().isEmpty()) {
            sb.append(" ").append(warningPhrase(sc.getWarnings().get(0), lang));
        }
        return sb.toString().trim();
    }

    /**
     * Merges consecutive straight steps into short spoken sentences.
     */
    private List<String> buildSimpleVoiceDirections(CampusNode start, CampusNode goal, List<RouteStepDto> steps, String lang) {
        if (steps == null || steps.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        lines.add(startPhrase(cleanPlaceName(start.getName()), lang));

        int i = 0;
        while (i < steps.size()) {
            RouteStepDto curr = steps.get(i);
            String turn = curr.getTurnDirection();
            double mergedMeters = curr.getDistanceMeters();
            boolean anyRamp = Boolean.TRUE.equals(curr.getHasRamp());
            String firstWarning = (curr.getWarnings() != null && !curr.getWarnings().isEmpty())
                    ? curr.getWarnings().get(0) : null;

            while (i + 1 < steps.size() && "STRAIGHT".equals(steps.get(i + 1).getTurnDirection())) {
                i++;
                RouteStepDto next = steps.get(i);
                mergedMeters += next.getDistanceMeters();
                if (Boolean.TRUE.equals(next.getHasRamp())) anyRamp = true;
                if (firstWarning == null && next.getWarnings() != null && !next.getWarnings().isEmpty()) {
                    firstWarning = next.getWarnings().get(0);
                }
            }

            long m = Math.round(mergedMeters);
            lines.add(turnPhrase(turn, m, lang));

            if (anyRamp) {
                lines.add(rampPhrase(lang));
            }
            if (firstWarning != null) {
                lines.add(warningPhrase(firstWarning, lang));
            }
            i++;
        }

        lines.add(arrivePhrase(cleanPlaceName(goal.getName()), lang));
        return lines;
    }

    private static String normalizeLang(String language) {
        if (language == null) return "EN";
        String up = language.trim().toUpperCase(Locale.ROOT);
        if (up.startsWith("TA")) return "TA";
        if (up.startsWith("HI")) return "HI";
        if (up.startsWith("KN")) return "KN";
        return "EN";
    }

    private static String startPhrase(String place, String lang) {
        return switch (lang) {
            case "TA" -> place + " இடத்தில் தொடங்குங்கள்.";
            case "HI" -> place + " से शुरू करें।";
            case "KN" -> place + " ಸ್ಥಳದಿಂದ ಪ್ರಾರಂಭಿಸಿ.";
            default -> "Start at " + place + ".";
        };
    }

    private static String turnPhrase(String turn, long meters, String lang) {
        return switch (lang) {
            case "TA" -> switch (turn) {
                case "TURN_LEFT" -> String.format("இடதுபுறம் திரும்பி %d மீட்டர் நடந்து செல்லுங்கள்.", meters);
                case "SLIGHT_LEFT" -> String.format("சற்றே இடதுபுறம் சென்று %d மீட்டர் நடக்கவும்.", meters);
                case "SHARP_LEFT" -> String.format("தீவிரமாக இடதுபுறம் திரும்பி %d மீட்டர் நடந்து செல்லுங்கள்.", meters);
                case "TURN_RIGHT" -> String.format("வலதுபுறம் திரும்பி %d மீட்டர் நடந்து செல்லுங்கள்.", meters);
                case "SLIGHT_RIGHT" -> String.format("சற்றே வலதுபுறம் சென்று %d மீட்டர் நடக்கவும்.", meters);
                case "SHARP_RIGHT" -> String.format("தீவிரமாக வலதுபுறம் திரும்பி %d மீட்டர் நடந்து செல்லுங்கள்.", meters);
                default -> String.format("நேராக %d மீட்டர் செல்லுங்கள்.", meters);
            };
            case "KN" -> switch (turn) {
                case "TURN_LEFT" -> String.format("ಎಡಕ್ಕೆ ತಿರುಗಿ, %d ಮೀಟರ್ ನಡೆಯಿರಿ.", meters);
                case "SLIGHT_LEFT" -> String.format("ಸ್ವಲ್ಪ ಎಡಕ್ಕೆ ಹೋಗಿ, %d ಮೀಟರ್ ಮುಂದೆ ಸಾಗಿರಿ.", meters);
                case "SHARP_LEFT" -> String.format("ತೀವ್ರವಾಗಿ ಎಡಕ್ಕೆ ತಿರುಗಿ, %d ಮೀಟರ್ ನಡೆಯಿರಿ.", meters);
                case "TURN_RIGHT" -> String.format("ಬಲಕ್ಕೆ ತಿರುಗಿ, %d ಮೀಟರ್ ನಡೆಯಿರಿ.", meters);
                case "SLIGHT_RIGHT" -> String.format("ಸ್ವಲ್ಪ ಬಲಕ್ಕೆ ಹೋಗಿ, %d ಮೀಟರ್ ಮುಂದೆ ಸಾಗಿರಿ.", meters);
                case "SHARP_RIGHT" -> String.format("ತೀವ್ರವಾಗಿ ಬಲಕ್ಕೆ ತಿರುಗಿ, %d ಮೀಟರ್ ನಡೆಯಿರಿ.", meters);
                default -> String.format("ನೇರವಾಗಿ %d ಮೀಟರ್ ಮುಂದೆ ಸಾಗಿರಿ.", meters);
            };
            case "HI" -> switch (turn) {
                case "TURN_LEFT" -> String.format("बाएँ मुड़ें। %d मीटर चलें।", meters);
                case "SLIGHT_LEFT" -> String.format("हल्का बाएँ रहें। %d मीटर चलें।", meters);
                case "SHARP_LEFT" -> String.format("तेज़ बाएँ मुड़ें। %d मीटर चलें।", meters);
                case "TURN_RIGHT" -> String.format("दाएँ मुड़ें। %d मीटर चलें।", meters);
                case "SLIGHT_RIGHT" -> String.format("हल्का दाएँ रहें। %d मीटर चलें।", meters);
                case "SHARP_RIGHT" -> String.format("तेज़ दाएँ मुड़ें। %d मीटर चलें।", meters);
                default -> String.format("सीधे %d मीटर चलें।", meters);
            };
            default -> switch (turn) {
                case "TURN_LEFT" -> String.format("Turn left. Walk %d meters.", meters);
                case "SLIGHT_LEFT" -> String.format("Keep left. Walk %d meters.", meters);
                case "SHARP_LEFT" -> String.format("Turn sharp left. Walk %d meters.", meters);
                case "TURN_RIGHT" -> String.format("Turn right. Walk %d meters.", meters);
                case "SLIGHT_RIGHT" -> String.format("Keep right. Walk %d meters.", meters);
                case "SHARP_RIGHT" -> String.format("Turn sharp right. Walk %d meters.", meters);
                default -> String.format("Go straight %d meters.", meters);
            };
        };
    }

    private static String curvePhrase(String curveDir, String lang) {
        boolean isLeft = "left".equalsIgnoreCase(curveDir);
        return switch (lang) {
            case "TA" -> isLeft ? "பாதை வளைவில் இடது பக்கம் செல்லுங்கள்." : "பாதை வளைவில் வலது பக்கம் செல்லுங்கள்.";
            case "HI" -> isLeft ? "रास्ते के मोड़ पर बाएँ चलें।" : "रास्ते के मोड़ पर दाएँ चलें।";
            case "KN" -> isLeft ? "ಮಾರ್ಗದ ತಿರುವಿನಲ್ಲಿ ಎಡಕ್ಕೆ ಹೋಗಿ." : "ಮಾರ್ಗದ ತಿರುವಿನಲ್ಲಿ ಬಲಕ್ಕೆ ಹೋಗಿ.";
            default -> isLeft ? "Follow road left." : "Follow road right.";
        };
    }

    private static String rampPhrase(String lang) {
        return switch (lang) {
            case "TA" -> "சாய்வுப் பாதையை பயன்படுத்தவும்.";
            case "HI" -> "रैंप का उपयोग करें।";
            case "KN" -> "ದಯವಿಟ್ಟು ರಾಂಪ್ ಬಳಸಿ.";
            default -> "Use the ramp.";
        };
    }

    private static String arrivePhrase(String place, String lang) {
        return switch (lang) {
            case "TA" -> "நீங்கள் " + place + " அடைந்துவிட்டீர்கள்.";
            case "HI" -> "आप " + place + " पहुँच गए हैं।";
            case "KN" -> "ನೀವು " + place + " ಅನ್ನು ತಲುಪಿದ್ದೀರಿ.";
            default -> "You reached " + place + ".";
        };
    }

    private static String warningPhrase(String warning, String lang) {
        String simple = simplifyWarning(warning, lang);
        return switch (lang) {
            case "TA" -> "கவனம். " + simple + ".";
            case "HI" -> "सावधान। " + simple + "।";
            case "KN" -> "ಎಚ್ಚರಿಕೆ. " + simple + ".";
            default -> "Be careful. " + simple + ".";
        };
    }

    private static String cleanPlaceName(String name) {
        if (name == null) return "";
        return name.replaceFirst("^\\d+[A-Za-z]*\\.\\s*", "").trim();
    }

    private static String simplifyWarning(String warning, String lang) {
        if (warning == null) return switch (lang) {
            case "TA" -> "முன்னால் உள்ள பாதையை சரிபார்க்கவும்";
            case "HI" -> "आगे का रास्ता देखकर चलें";
            case "KN" -> "ಮುಂದಿನ ಮಾರ್ಗವನ್ನು ಪರಿಶೀಲಿಸಿ";
            default -> "Check the path ahead";
        };
        String lower = warning.toLowerCase(Locale.ROOT);
        if (lower.contains("stairs")) return switch (lang) {
            case "TA" -> "முன்னால் படிக்கட்டுகள் உள்ளன";
            case "HI" -> "आगे सीढ़ियाँ हैं";
            case "KN" -> "ಮುಂದೆ ಮೆಟ್ಟಿಲುಗಳಿವೆ";
            default -> "Stairs ahead";
        };
        if (lower.contains("pothole")) return switch (lang) {
            case "TA" -> "முன்னால் குழிகள் உள்ளன";
            case "HI" -> "आगे गड्ढे हैं";
            case "KN" -> "ಮುಂದೆ ಗುಂಡಿಗಳಿವೆ";
            default -> "Potholes ahead";
        };
        if (lower.contains("blocked")) return switch (lang) {
            case "TA" -> "பாதை அடைக்கப்பட்டுள்ளது";
            case "HI" -> "रास्ता बंद है";
            case "KN" -> "ಮಾರ್ಗವನ್ನು ಮುಚ್ಚಲಾಗಿದೆ";
            default -> "Path is blocked";
        };
        if (lower.contains("obstacle")) return switch (lang) {
            case "TA" -> "பாதையில் தடை உள்ளது";
            case "HI" -> "रास्ते में रुकावट है";
            case "KN" -> "ಮಾರ್ಗದಲ್ಲಿ ಅಡಚಣೆಯಿದೆ";
            default -> "Obstacle on path";
        };
        if (lower.contains("uneven")) return switch (lang) {
            case "TA" -> "முன்னால் சமமற்ற தரை உள்ளது";
            case "HI" -> "आगे ऊबड़-खाबड़ रास्ता है";
            case "KN" -> "ಮುಂದೆ ಸಮತಟ್ಟಿಲ್ಲದ ನೆಲವಿದೆ";
            default -> "Uneven ground ahead";
        };
        if (lower.contains("unknown") || lower.contains("unverified")) return switch (lang) {
            case "TA" -> "பாதை இன்னும் சரிபார்க்கப்படவில்லை";
            case "HI" -> "रास्ते की जाँच अभी नहीं हुई है";
            case "KN" -> "ಮಾರ್ಗವನ್ನು ಇನ್ನೂ ಪರಿಶೀಲಿಸಲಾಗಿಲ್ಲ";
            default -> "Path is not checked yet";
        };
        if (lower.contains("crossing")) return switch (lang) {
            case "TA" -> "முன்னால் சாலை கடக்கும் இடம் உள்ளது";
            case "HI" -> "आगे सड़क पार करने की जगह है";
            default -> "Road crossing ahead";
        };
        return warning;
    }

    private String buildComparisonSummary(RouteResultDto accessible, RouteResultDto shortest) {
        if (!accessible.isFound() || !shortest.isFound()) {
            return "Unable to compare routes because no complete path was found.";
        }
        boolean samePath = Objects.equals(
                accessible.getSteps().stream().map(RouteStepDto::getSegmentId).toList(),
                shortest.getSteps().stream().map(RouteStepDto::getSegmentId).toList()
        );
        if (samePath) {
            return String.format("The shortest path (%.0f m) is already the best accessibility match for your profile.",
                    accessible.getTotalDistanceMeters());
        }
        double extraMeters = accessible.getTotalDistanceMeters() - shortest.getTotalDistanceMeters();
        double avoidedPenalty = shortest.getTotalAccessibilityPenalty() - accessible.getTotalAccessibilityPenalty();
        return String.format(
                "Accessible route adds %.0f m compared to the shortest path (%.0f m vs %.0f m), " +
                "avoiding %.0f points of barrier/accessibility penalty.",
                extraMeters, accessible.getTotalDistanceMeters(), shortest.getTotalDistanceMeters(),
                Math.max(0.0, avoidedPenalty));
    }

    public static boolean isImageCoordinateSpace(List<CampusNode> nodes) {
        return nodes.stream().anyMatch(n -> Math.abs(n.getLatitude()) > 90.0 || Math.abs(n.getLongitude()) > 180.0);
    }

    public static double distanceMeters(CampusNode a, CampusNode b, boolean imageMode) {
        if (a == null || b == null) return 0.0;
        if (imageMode) {
            double dx = b.getLongitude() - a.getLongitude();
            double dy = b.getLatitude() - a.getLatitude();
            return Math.hypot(dx, dy) * 0.5; // 1 pixel = 0.5 meters on 1248x832 campus master plan
        }
        return haversineMeters(a, b);
    }

    public static double haversineMeters(CampusNode a, CampusNode b) {
        if (a == null || b == null) return 0.0;
        final double R = 6371000.0;
        double dLat = Math.toRadians(b.getLatitude() - a.getLatitude());
        double dLng = Math.toRadians(b.getLongitude() - a.getLongitude());
        double sinLat = Math.sin(dLat / 2.0);
        double sinLng = Math.sin(dLng / 2.0);
        double h = sinLat * sinLat
                + Math.cos(Math.toRadians(a.getLatitude())) * Math.cos(Math.toRadians(b.getLatitude()))
                * sinLng * sinLng;
        return 2.0 * R * Math.atan2(Math.sqrt(h), Math.sqrt(1.0 - h));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private record DirectedEdge(PathSegment segment, CampusNode from, CampusNode to, SegmentScoreBreakdown score) {}

    private record QueueNode(Long nodeId, double fScore) {}
}
