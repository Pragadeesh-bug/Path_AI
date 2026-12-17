package com.pathaccessibility.controller;

import com.pathaccessibility.dto.CampusDtos.*;
import com.pathaccessibility.service.CampusService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/campus")
@RequiredArgsConstructor
public class CampusController {

    private final CampusService campusService;

    @GetMapping("/graph")
    public ResponseEntity<CampusGraphDto> getGraph() {
        return ResponseEntity.ok(campusService.getCampusGraph());
    }

    @PostMapping("/nodes")
    public ResponseEntity<CampusNodeDto> createNode(@Valid @RequestBody CreateNodeRequest request) {
        return ResponseEntity.ok(campusService.createNode(request));
    }

    @PostMapping("/segments")
    public ResponseEntity<PathSegmentDto> createSegment(@Valid @RequestBody CreateSegmentRequest request) {
        return ResponseEntity.ok(campusService.createSegment(request));
    }

    @PatchMapping("/segments/{segmentId}")
    public ResponseEntity<PathSegmentDto> updateSegment(@PathVariable Long segmentId,
                                                        @RequestBody UpdateSegmentRequest request) {
        return ResponseEntity.ok(campusService.updateSegment(segmentId, request));
    }

    @PostMapping("/import-osm")
    public ResponseEntity<OsmImportResponse> importFromOsm(@RequestBody OsmImportRequest request) {
        return ResponseEntity.ok(campusService.importFromOpenStreetMap(request));
    }
}
