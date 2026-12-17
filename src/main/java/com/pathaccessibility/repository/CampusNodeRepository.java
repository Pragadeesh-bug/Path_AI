package com.pathaccessibility.repository;

import com.pathaccessibility.entity.CampusNode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CampusNodeRepository extends JpaRepository<CampusNode, Long> {
    Optional<CampusNode> findByCode(String code);
    List<CampusNode> findAllByOrderByNameAsc();
}
