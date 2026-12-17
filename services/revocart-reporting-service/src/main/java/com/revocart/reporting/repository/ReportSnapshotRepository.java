package com.revocart.reporting.repository;

import com.revocart.reporting.entity.ReportSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReportSnapshotRepository extends JpaRepository<ReportSnapshot, UUID> {
    List<ReportSnapshot> findByReportTypeOrderByGeneratedAtDesc(String reportType, Pageable pageable);

    List<ReportSnapshot> findAllByOrderByGeneratedAtDesc(Pageable pageable);
}