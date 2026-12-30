package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.SeatDTO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Picks seats for a group. First choice: one block of seats side by side in a single row, in the front-most row
 * that has room, as close to the middle of the row as possible. If no row has room for everybody, it falls back
 * to the biggest side-by-side runs it can find (front rows first) and says the group is split.
 */
@Service
public class SeatMatchingService {

    public record Suggestion(List<SeatDTO> seats, boolean together) { }

    /** Only the AVAILABLE seats are used. Returns an empty list when there is no block of groupSize side by side. */
    public List<SeatDTO> suggestAdjacentSeats(List<SeatDTO> venueSeats, int groupSize) {
        if (groupSize <= 0) return List.of();
        for (List<SeatDTO> row : rowsFrontToBack(venueSeats).values()) {
            List<SeatDTO> best = null;
            double bestDistance = Double.MAX_VALUE;
            double middle = (row.get(0).getSeatNumber() + row.get(row.size() - 1).getSeatNumber()) / 2.0;
            for (int i = 0; i <= row.size() - groupSize; i++) {
                List<SeatDTO> window = row.subList(i, i + groupSize);
                if (!isContiguous(window)) continue;
                double centre = (window.get(0).getSeatNumber() + window.get(groupSize - 1).getSeatNumber()) / 2.0;
                double distance = Math.abs(centre - middle);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = new ArrayList<>(window);
                }
            }
            if (best != null) return best;          // front-most row that fits wins
        }
        return List.of();
    }

    /** Side by side if possible, otherwise the largest groups of neighbours, otherwise nothing (not enough free seats). */
    public Suggestion suggest(List<SeatDTO> venueSeats, int groupSize) {
        if (groupSize <= 0) return new Suggestion(List.of(), false);
        List<SeatDTO> together = suggestAdjacentSeats(venueSeats, groupSize);
        if (!together.isEmpty()) return new Suggestion(together, true);

        // runs of neighbouring free seats, longest first, then front-most
        List<List<SeatDTO>> runs = new ArrayList<>();
        int rowIndex = 0;
        Map<List<SeatDTO>, Integer> rowOf = new java.util.IdentityHashMap<>();
        for (List<SeatDTO> row : rowsFrontToBack(venueSeats).values()) {
            List<SeatDTO> run = new ArrayList<>();
            for (SeatDTO s : row) {
                if (!run.isEmpty() && s.getSeatNumber() - run.get(run.size() - 1).getSeatNumber() != 1) {
                    runs.add(run); rowOf.put(run, rowIndex); run = new ArrayList<>();
                }
                run.add(s);
            }
            if (!run.isEmpty()) { runs.add(run); rowOf.put(run, rowIndex); }
            rowIndex++;
        }
        runs.sort(Comparator.<List<SeatDTO>>comparingInt(List::size).reversed().thenComparingInt(rowOf::get));
        List<SeatDTO> picked = new ArrayList<>();
        for (List<SeatDTO> run : runs) {
            for (SeatDTO s : run) {
                if (picked.size() == groupSize) break;
                picked.add(s);
            }
            if (picked.size() == groupSize) break;
        }
        return picked.size() == groupSize ? new Suggestion(picked, false) : new Suggestion(List.of(), false);
    }

    /** AVAILABLE seats grouped by row (A, B, C ... front to back), each row sorted by seat number. */
    private Map<String, List<SeatDTO>> rowsFrontToBack(List<SeatDTO> venueSeats) {
        Map<String, List<SeatDTO>> rows = venueSeats.stream()
                .filter(s -> "AVAILABLE".equals(s.getStatus()))
                .collect(Collectors.groupingBy(SeatDTO::getRowLetter, () -> new TreeMap<>(
                        Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())), Collectors.toList()));
        rows.values().forEach(r -> r.sort(Comparator.comparingInt(SeatDTO::getSeatNumber)));
        return rows;
    }

    private boolean isContiguous(List<SeatDTO> seats) {
        for (int i = 0; i < seats.size() - 1; i++) {
            if (seats.get(i + 1).getSeatNumber() - seats.get(i).getSeatNumber() != 1) return false;
        }
        return true;
    }
}
