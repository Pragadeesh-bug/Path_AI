package com.pathaccessibility.controller;

import com.pathaccessibility.dto.RouteDtos.RouteComparisonResponse;
import com.pathaccessibility.dto.RouteDtos.RouteFeedbackRequest;
import com.pathaccessibility.dto.RouteDtos.RouteRequest;
import com.pathaccessibility.service.RoutePlanningService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RoutePlanningService routePlanningService;

    @PostMapping("/recommend")
    public ResponseEntity<RouteComparisonResponse> recommendRoute(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(routePlanningService.findAndCompareRoutes(request));
    }

    @PostMapping("/feedback")
    public ResponseEntity<Map<String, String>> submitFeedback(@Valid @RequestBody RouteFeedbackRequest request) {
        routePlanningService.submitFeedback(request);
        return ResponseEntity.ok(Map.of("message", "Thank you! Route evaluation feedback saved."));
    }
}
