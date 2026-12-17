package com.pathaccessibility.repository;

import com.pathaccessibility.entity.PathwayReport;
import com.pathaccessibility.enums.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PathwayReportRepository extends JpaRepository<PathwayReport, Long> {
    List<PathwayReport> findAllByOrderByCreatedAtDesc();
    List<PathwayReport> findByStatusOrderByCreatedAtDesc(ReportStatus status);
}
