package com.eventbooking.ticketing.unit;

import com.eventbooking.ticketing.dto.SeatDTO;
import com.eventbooking.ticketing.service.SeatMatchingService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test: no Spring, no database. */
class SeatMatchingServiceTest {

    private final SeatMatchingService service = new SeatMatchingService();
    private long nextId = 1;

    private SeatDTO seat(String row, int no, String status) {
        return SeatDTO.builder().id(nextId++).rowLetter(row).seatNumber(no).status(status).build();
    }

    private List<SeatDTO> row(String row, int from, int to) {
        List<SeatDTO> seats = new ArrayList<>();
        for (int i = from; i <= to; i++) seats.add(seat(row, i, "AVAILABLE"));
        return seats;
    }

    @Test
    void picksSeatsSideBySideInTheFrontMostRowThatFits() {
        List<SeatDTO> all = new ArrayList<>();
        all.addAll(row("A", 1, 2));      // too small for 4
        all.addAll(row("B", 1, 10));     // first row that fits
        all.addAll(row("C", 1, 10));

        List<SeatDTO> picked = service.suggestAdjacentSeats(all, 4);

        assertThat(picked).hasSize(4);
        assertThat(picked).allMatch(s -> s.getRowLetter().equals("B"));
        for (int i = 0; i < 3; i++) assertThat(picked.get(i + 1).getSeatNumber() - picked.get(i).getSeatNumber()).isEqualTo(1);
    }

    @Test
    void prefersTheMiddleOfTheRow() {
        List<SeatDTO> picked = service.suggestAdjacentSeats(row("A", 1, 10), 2);
        assertThat(picked).extracting(SeatDTO::getSeatNumber).containsExactly(5, 6);
    }

    @Test
    void doesNotJumpOverABookedSeat() {
        List<SeatDTO> all = new ArrayList<>();
        all.addAll(row("A", 1, 2));
        all.add(seat("A", 3, "BOOKED"));
        all.addAll(row("A", 4, 5));
        assertThat(service.suggestAdjacentSeats(all, 3)).isEmpty();       // 1-2 and 4-5 are separated by a booked seat
    }

    @Test
    void ignoresSeatsThatAreNotAvailable() {
        List<SeatDTO> all = new ArrayList<>();
        all.add(seat("A", 1, "HELD"));
        all.addAll(row("A", 2, 3));
        assertThat(service.suggestAdjacentSeats(all, 3)).isEmpty();
    }

    @Test
    void rowsAreOrderedAThroughZThenAA() {
        List<SeatDTO> all = new ArrayList<>();
        all.addAll(row("AA", 1, 5));
        all.addAll(row("Z", 1, 5));
        assertThat(service.suggestAdjacentSeats(all, 2)).allMatch(s -> s.getRowLetter().equals("Z"));
    }

    @Test
    void fallsBackToTheBiggestGroupsWhenNobodyHasRoomForEveryone() {
        List<SeatDTO> all = new ArrayList<>();
        all.addAll(row("A", 1, 2));
        all.addAll(row("B", 1, 3));
        SeatMatchingService.Suggestion s = service.suggest(all, 5);   // no row has 5 seats
        assertThat(s.together()).isFalse();
        assertThat(s.seats()).hasSize(5);
    }

    @Test
    void returnsNothingWhenThereAreNotEnoughFreeSeats() {
        SeatMatchingService.Suggestion s = service.suggest(row("A", 1, 3), 4);
        assertThat(s.seats()).isEmpty();
    }

    @Test
    void togetherIsTrueWhenOneRowHasRoom() {
        SeatMatchingService.Suggestion s = service.suggest(row("A", 1, 6), 4);
        assertThat(s.together()).isTrue();
        assertThat(s.seats()).hasSize(4);
    }

    @Test
    void zeroOrNegativeGroupGetsNothing() {
        assertThat(service.suggestAdjacentSeats(row("A", 1, 5), 0)).isEmpty();
        assertThat(service.suggest(row("A", 1, 5), -1).seats()).isEmpty();
    }
}
