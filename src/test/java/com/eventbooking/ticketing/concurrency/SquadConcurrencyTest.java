package com.eventbooking.ticketing.concurrency;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.service.SquadService;
import com.eventbooking.ticketing.support.AbstractDbTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A squad can never be over-filled, a person is never counted twice, and leaving frees exactly one place. */
class SquadConcurrencyTest extends AbstractDbTest {

    @Autowired SquadService squadService;

    /** Squad of 3 (the host counts as 1), ten pending requests, the host accepts all ten at the same instant. */
    @Test
    void squadOfThreeAcceptsExactlyTwoOfTenRequests() throws Exception {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 3);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            User applicant = user("Applicant");
            membership(squad, applicant, SquadMemberStatus.PENDING);
            tasks.add(() -> { squadService.acceptMember(host.getEmail(), squad.getId(), applicant.getId()); return null; });
        }

        List<Throwable> results = race(tasks);

        assertThat(successes(results)).as("accepted").isEqualTo(2);
        assertThat(failuresOf(results, ConflictException.class)).as("told the squad is full").isEqualTo(8);
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM squad_members WHERE squad_id = ? AND status = 'ACCEPTED'", squad.getId())).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM squad_members WHERE squad_id = ? AND status = 'PENDING'", squad.getId())).isEqualTo(8);
    }

    /** The host double-clicks Accept on the same person: the person is counted once. */
    @Test
    void acceptingTheSamePersonSixTimesCountsOnce() throws Exception {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 10);
        User applicant = user("Applicant");
        membership(squad, applicant, SquadMemberStatus.PENDING);

        List<Throwable> results = race(repeat(6,
                () -> { squadService.acceptMember(host.getEmail(), squad.getId(), applicant.getId()); return null; }));

        assertThat(successes(results)).isEqualTo(1);
        assertThat(failuresOf(results, ConflictException.class)).isEqualTo(5);
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(2);
    }

    /** Five clicks on "Leave squad" from one member free exactly one place. */
    @Test
    void leavingFiveTimesFreesExactlyOnePlace() throws Exception {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 5);
        User member = user("Member");
        membership(squad, member, SquadMemberStatus.PENDING);
        squadService.acceptMember(host.getEmail(), squad.getId(), member.getId());
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(2);

        List<Throwable> results = race(repeat(5,
                () -> { squadService.leaveSquad(member.getEmail(), squad.getId()); return null; }));

        assertThat(successes(results)).isEqualTo(1);
        assertThat(failuresOf(results, ResourceNotFoundException.class)).isEqualTo(4);
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM squad_members WHERE squad_id = ?", squad.getId())).isZero();
    }

    @Test
    void hostCannotLeaveTheirOwnSquad() {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 4);
        assertThatThrownBy(() -> squadService.leaveSquad(host.getEmail(), squad.getId())).isInstanceOf(BadRequestException.class);
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(1);
    }

    @Test
    void pendingRequestCanBeWithdrawnWithoutChangingTheCount() {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 4);
        User applicant = user("Applicant");
        membership(squad, applicant, SquadMemberStatus.PENDING);

        squadService.leaveSquad(applicant.getEmail(), squad.getId());

        assertThat(count("SELECT COUNT(*) FROM squad_members WHERE squad_id = ?", squad.getId())).isZero();
        assertThat(count("SELECT current_member_count FROM squads WHERE id = ?", squad.getId())).isEqualTo(1);
    }
}
