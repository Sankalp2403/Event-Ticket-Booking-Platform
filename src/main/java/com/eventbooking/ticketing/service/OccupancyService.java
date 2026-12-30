package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.OccupancyReport;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.enums.SeatStatus;
import com.eventbooking.ticketing.repository.ShowRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin report: how full is every show, and how much have the booked seats earned. Two queries in total. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OccupancyService {

    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;

    private static final class Counts {
        long available, held, booked;
        BigDecimal revenue = BigDecimal.ZERO;
    }

    public OccupancyReport report() {
        Map<Long, Counts> byShow = new HashMap<>();
        for (Object[] row : showSeatRepository.countByShowAndStatus()) {
            Counts c = byShow.computeIfAbsent((Long) row[0], k -> new Counts());
            long n = ((Number) row[2]).longValue();
            switch ((SeatStatus) row[1]) {
                case AVAILABLE -> c.available += n;
                case HELD -> c.held += n;
                case BOOKED -> {
                    c.booked += n;
                    if (row[3] != null) c.revenue = c.revenue.add((BigDecimal) row[3]);
                }
            }
        }
        List<OccupancyReport.Row> rows = new ArrayList<>();
        long totalSeats = 0, booked = 0, held = 0, available = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        for (Show s : showRepository.findAllWithEventAndVenue()) {
            Counts c = byShow.getOrDefault(s.getId(), new Counts());
            long total = c.available + c.held + c.booked;
            rows.add(new OccupancyReport.Row(s.getId(), s.getEvent().getTitle(), s.getVenue().getName(), s.getVenue().getCity(),
                    s.getStartTime(), s.getStatus().name(), total, c.booked, c.held, c.available, percent(c.booked, total), c.revenue));
            totalSeats += total; booked += c.booked; held += c.held; available += c.available;
            revenue = revenue.add(c.revenue);
        }
        return new OccupancyReport(new OccupancyReport.Totals(rows.size(), totalSeats, booked, held, available,
                percent(booked, totalSeats), revenue), rows);
    }

    private static double percent(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 1000.0 / whole) / 10.0;
    }
}
