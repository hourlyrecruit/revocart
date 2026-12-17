package com.revocart.reporting.repository;

import com.revocart.reporting.entity.ReportDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportDefinitionRepository extends JpaRepository<ReportDefinition, UUID> {

    Optional<ReportDefinition> findByReportCode(String reportCode);

    List<ReportDefinition> findByActiveTrueOrderByReportCodeAsc();
}