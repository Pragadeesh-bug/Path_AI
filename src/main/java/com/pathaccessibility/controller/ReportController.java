package com.pathaccessibility.controller;

import com.pathaccessibility.dto.ReportDtos.*;
import com.pathaccessibility.service.CampusService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReportController {

    private final CampusService campusService;

    @GetMapping("/reports")
    public ResponseEntity<List<ReportDto>> getReports() {
        return ResponseEntity.ok(campusService.getReports());
    }

    @PostMapping("/reports")
    public ResponseEntity<ReportDto> createReport(@Valid @RequestBody CreateReportRequest request) {
        return ResponseEntity.ok(campusService.createReport(request));
    }

    @PatchMapping("/reports/{reportId}/status")
    public ResponseEntity<ReportDto> updateStatus(@PathVariable Long reportId,
                                                  @Valid @RequestBody UpdateReportStatusRequest request) {
        return ResponseEntity.ok(campusService.updateReportStatus(reportId, request));
    }

    @GetMapping("/evaluation/dashboard")
    public ResponseEntity<EvaluationDashboardDto> dashboard() {
        return ResponseEntity.ok(campusService.getEvaluationDashboard());
    }
}
