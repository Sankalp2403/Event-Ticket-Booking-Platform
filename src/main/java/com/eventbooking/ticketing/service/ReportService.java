package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.ReportRequest;
import com.eventbooking.ticketing.dto.ReportResponse;
import com.eventbooking.ticketing.entity.Report;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.NotificationType;
import com.eventbooking.ticketing.enums.ReportStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.ReportRepository;
import com.eventbooking.ticketing.repository.SquadRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Users report community events, squads or people; admins review and resolve the reports. */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final CommunityEventRepository eventRepository;
    private final SquadRepository squadRepository;
    private final NotificationService notificationService;
    private final RateLimiter rateLimiter;

    @Transactional
    public ReportResponse create(String email, ReportRequest r) {
        User me = loadUser(email);
        rateLimiter.check("report:" + me.getId(), 5, 3600, "You have sent several reports in the last hour. Please try again later.");
        String label = labelOf(r.targetType().name(), r.targetId());       // also proves the target exists
        if (r.targetType() == com.eventbooking.ticketing.enums.ReportTargetType.USER && r.targetId().equals(me.getId())) {
            throw new BadRequestException("You cannot report yourself.");
        }
        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetId(me.getId(), r.targetType(), r.targetId())) {
            throw new ConflictException("You have already reported this.");
        }
        try {
            Report saved = reportRepository.saveAndFlush(Report.builder()
                    .reporter(me).targetType(r.targetType()).targetId(r.targetId())
                    .reason(r.reason()).details(blankToNull(r.details())).build());
            return toResponse(saved, label);
        } catch (DataIntegrityViolationException e) {         // two simultaneous reports: the unique key decides
            throw new ConflictException("You have already reported this.");
        }
    }

    @Transactional(readOnly = true)
    public List<ReportResponse> list(ReportStatus status) {
        return reportRepository.findByStatusWithReporter(status == null ? ReportStatus.OPEN : status).stream()
                .map(r -> toResponse(r, labelOf(r.getTargetType().name(), r.getTargetId()))).toList();
    }

    @Transactional
    public ReportResponse resolve(Long id, String note) {
        Report r = reportRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Report not found."));
        if (r.getStatus() == ReportStatus.RESOLVED) throw new ConflictException("This report is already resolved.");
        r.setStatus(ReportStatus.RESOLVED);
        r.setAdminNote(blankToNull(note));
        r.setResolvedAt(LocalDateTime.now());
        notificationService.send(r.getReporter().getId(), NotificationType.REPORT_RESOLVED,
                "Thanks for your report. Our team has reviewed it.", null);
        return toResponse(r, labelOf(r.getTargetType().name(), r.getTargetId()));
    }

    private String labelOf(String type, Long id) {
        return switch (type) {
            case "EVENT" -> eventRepository.findById(id).map(e -> e.getTitle()).orElseThrow(() -> new ResourceNotFoundException("That event no longer exists."));
            case "SQUAD" -> squadRepository.findById(id).map(s -> s.getName()).orElseThrow(() -> new ResourceNotFoundException("That squad no longer exists."));
            case "USER" -> userRepository.findById(id).map(User::getName).orElseThrow(() -> new ResourceNotFoundException("That user no longer exists."));
            default -> throw new BadRequestException("This kind of report is not supported.");
        };
    }

    private ReportResponse toResponse(Report r, String label) {
        return new ReportResponse(r.getId(), r.getTargetType().name(), r.getTargetId(), label, r.getReason(), r.getDetails(),
                r.getStatus().name(), r.getReporter().getName(), r.getAdminNote(), r.getCreatedAt());
    }

    private User loadUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
