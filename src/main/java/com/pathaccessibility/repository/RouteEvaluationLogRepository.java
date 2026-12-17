package com.pathaccessibility.repository;

import com.pathaccessibility.entity.RouteEvaluationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RouteEvaluationLogRepository extends JpaRepository<RouteEvaluationLog, Long> {
    List<RouteEvaluationLog> findTop50ByOrderByCreatedAtDesc();
}
