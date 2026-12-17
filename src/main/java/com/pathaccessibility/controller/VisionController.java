package com.pathaccessibility.controller;

import com.pathaccessibility.dto.VisionDtos.VisionAnalysisResponse;
import com.pathaccessibility.service.VisionAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/vision")
@RequiredArgsConstructor
public class VisionController {

    private final VisionAnalysisService visionAnalysisService;

    @GetMapping("/status")
    public ResponseEntity<Map<String, String>> status() {
        return ResponseEntity.ok(Map.of("engineStatus", visionAnalysisService.getEngineStatus()));
    }

    @GetMapping("/observations")
    public ResponseEntity<List<VisionAnalysisResponse>> recentObservations() {
        return ResponseEntity.ok(visionAnalysisService.getRecentObservations());
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VisionAnalysisResponse> analyzeImage(
            @RequestParam("image") MultipartFile image,
            @RequestParam(value = "segmentId", required = false) Long segmentId,
            @RequestParam(value = "latitude", required = false) Double latitude,
            @RequestParam(value = "longitude", required = false) Double longitude,
            @RequestParam(value = "applyToSegment", defaultValue = "true") boolean applyToSegment) throws IOException {
        return ResponseEntity.ok(
                visionAnalysisService.analyzeImage(image, segmentId, latitude, longitude, applyToSegment)
        );
    }
}
