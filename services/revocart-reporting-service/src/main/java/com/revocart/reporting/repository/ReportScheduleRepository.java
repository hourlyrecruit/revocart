package com.revocart.reporting.repository;

import com.revocart.reporting.entity.ReportSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReportScheduleRepository extends JpaRepository<ReportSchedule, UUID> {

    List<ReportSchedule> findByActiveTrue();
}