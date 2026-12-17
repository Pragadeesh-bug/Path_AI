package com.pathaccessibility.repository;

import com.pathaccessibility.entity.PathSegment;
import com.pathaccessibility.enums.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PathSegmentRepository extends JpaRepository<PathSegment, Long> {
    List<PathSegment> findByVerificationStatus(VerificationStatus status);
    List<PathSegment> findByStartNodeIdOrEndNodeId(Long startNodeId, Long endNodeId);
}
