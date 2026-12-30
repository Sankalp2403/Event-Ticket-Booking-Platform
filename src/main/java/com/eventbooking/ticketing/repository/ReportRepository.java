package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Report;
import com.eventbooking.ticketing.enums.ReportStatus;
import com.eventbooking.ticketing.enums.ReportTargetType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType type, Long targetId);

    @Query("SELECT r FROM Report r JOIN FETCH r.reporter WHERE r.status = :status ORDER BY r.createdAt DESC")
    List<Report> findByStatusWithReporter(@Param("status") ReportStatus status);
}
