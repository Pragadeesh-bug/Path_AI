package com.pathaccessibility.repository;

import com.pathaccessibility.entity.VisionObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VisionObservationRepository extends JpaRepository<VisionObservation, Long> {
    List<VisionObservation> findTop30ByOrderByCreatedAtDesc();
    List<VisionObservation> findBySegmentIdOrderByCreatedAtDesc(Long segmentId);
}
