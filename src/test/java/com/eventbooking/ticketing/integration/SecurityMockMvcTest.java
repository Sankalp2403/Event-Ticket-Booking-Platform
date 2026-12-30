package com.eventbooking.ticketing.integration;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.service.BlockService;
import com.eventbooking.ticketing.service.RsvpService;
import com.eventbooking.ticketing.support.AbstractDbTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The HTTP contract, checked through the whole filter chain:
 *   401 no login, 403 logged in but not allowed, 409 the request clashes with what is already there, 429 slow down.
 * Runs on the test database (event_booking_test).
 *
 * @WithMockUser puts a logged-in user in place without a JWT. The username must be the email of a real row, because
 * the services look the user up by it.
 */
@AutoConfigureMockMvc
class SecurityMockMvcTest extends AbstractDbTest {

    @Autowired MockMvc mvc;
    @Autowired RsvpService rsvpService;
    @Autowired BlockService blockService;

    /** "Act as this user": logs in as the person with this email, without a JWT. */
    private static RequestPostProcessor as(String email) {
        return SecurityMockMvcRequestPostProcessors.user(email);
    }

    // ------------------------------------------------------------------ 401: not logged in

    @Test
    void profileNeedsLogin() throws Exception {
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
    }

    @Test
    void notificationsNeedLogin() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void rsvpNeedsLogin() throws Exception {
        mvc.perform(post("/api/v1/community/events/1/rsvp")).andExpect(status().isUnauthorized());
    }

    @Test
    void reportingNeedsLogin() throws Exception {
        mvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"EVENT\",\"targetId\":1,\"reason\":\"SPAM\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void publicEventListNeedsNoLogin() throws Exception {
        mvc.perform(get("/api/v1/public/events")).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ 403: logged in, not an admin

    @Test
    @WithMockUser(username = "plain@test.local", roles = "USER")
    void normalUserCannotReadTheOccupancyReport() throws Exception {
        mvc.perform(get("/api/v1/admin/occupancy")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "plain@test.local", roles = "USER")
    void normalUserCannotRejectAnEvent() throws Exception {
        mvc.perform(post("/api/v1/admin/community/events/1/reject")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "plain@test.local", roles = "USER")
    void normalUserCannotReadOrResolveReports() throws Exception {
        mvc.perform(get("/api/v1/admin/reports")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/reports/1/resolve")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@test.local", roles = "ADMIN")
    void adminCanReadTheOccupancyReport() throws Exception {
        mvc.perform(get("/api/v1/admin/occupancy")).andExpect(status().isOk()).andExpect(jsonPath("$.totals").exists());
    }

    // ------------------------------------------------------------------ 403: logged in, but not allowed for THIS thing

    @Test
    void onlyTheHostCanAcceptARequest() throws Exception {
        User host = user("Host"), applicant = user("Applicant"), stranger = user("Stranger");
        Squad squad = squad(host, approvedEvent(host, null), 5);
        membership(squad, applicant, SquadMemberStatus.PENDING);

        mvc.perform(post("/api/v1/squads/{s}/members/{m}/accept", squad.getId(), applicant.getId())
                        .with(as(stranger.getEmail())))
                .andExpect(status().isForbidden());
    }

    @Test
    void exactLocationIsPrivateUntilYouRsvp() throws Exception {
        User organizer = user("Organizer"), outsider = user("Outsider"), guest = user("Guest");
        CommunityEvent event = approvedEvent(organizer, 10);
        rsvpService.rsvp(guest.getEmail(), event.getId());

        mvc.perform(get("/api/v1/community/events/{id}/location", event.getId())
                        .with(as(outsider.getEmail())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/community/events/{id}/location", event.getId())
                        .with(as(guest.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.latitude").exists());
        mvc.perform(get("/api/v1/community/events/{id}/location", event.getId())
                        .with(as(organizer.getEmail())))
                .andExpect(status().isOk());
    }

    @Test
    void aBlockedPersonCannotJoinTheirBlockersSquad() throws Exception {
        User host = user("Host"), annoying = user("Annoying");
        Squad squad = squad(host, approvedEvent(host, null), 5);
        blockService.block(host.getEmail(), annoying.getId());

        mvc.perform(post("/api/v1/squads/{s}/join", squad.getId())
                        .with(as(annoying.getEmail())))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ 409: clashes with existing data

    @Test
    void secondRsvpToTheSameEventIs409() throws Exception {
        User organizer = user("Organizer"), guest = user("Guest");
        CommunityEvent event = approvedEvent(organizer, 10);
        var login = as(guest.getEmail());

        mvc.perform(post("/api/v1/community/events/{id}/rsvp", event.getId()).with(login)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/community/events/{id}/rsvp", event.getId()).with(login)).andExpect(status().isConflict());
    }

    @Test
    void rsvpToAFullEventIs409() throws Exception {
        User organizer = user("Organizer"), first = user("First"), second = user("Second");
        CommunityEvent event = approvedEvent(organizer, 1);
        rsvpService.rsvp(first.getEmail(), event.getId());

        mvc.perform(post("/api/v1/community/events/{id}/rsvp", event.getId())
                        .with(as(second.getEmail())))
                .andExpect(status().isConflict());
    }

    @Test
    void askingToJoinTheSameSquadTwiceIs409() throws Exception {
        User host = user("Host"), applicant = user("Applicant");
        Squad squad = squad(host, approvedEvent(host, null), 5);
        var login = as(applicant.getEmail());

        mvc.perform(post("/api/v1/squads/{s}/join", squad.getId()).with(login)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/squads/{s}/join", squad.getId()).with(login)).andExpect(status().isConflict());
    }

    @Test
    void acceptingIntoAFullSquadIs409() throws Exception {
        User host = user("Host"), a = user("A"), b = user("B");
        Squad squad = squad(host, approvedEvent(host, null), 2);        // host + one more
        membership(squad, a, SquadMemberStatus.PENDING);
        membership(squad, b, SquadMemberStatus.PENDING);
        var asHost = as(host.getEmail());

        mvc.perform(post("/api/v1/squads/{s}/members/{m}/accept", squad.getId(), a.getId()).with(asHost)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/squads/{s}/members/{m}/accept", squad.getId(), b.getId()).with(asHost)).andExpect(status().isConflict());
    }

    @Test
    void reportingTheSameEventTwiceIs409() throws Exception {
        User organizer = user("Organizer"), reporter = user("Reporter");
        CommunityEvent event = approvedEvent(organizer, 10);
        var login = as(reporter.getEmail());
        String body = "{\"targetType\":\"EVENT\",\"targetId\":" + event.getId() + ",\"reason\":\"SPAM\",\"details\":\"looks fake\"}";

        mvc.perform(post("/api/v1/reports").with(login).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/reports").with(login).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------ 400 and 429

    @Test
    void reportWithAnUnknownReasonIs400() throws Exception {
        User reporter = user("Reporter");
        mvc.perform(post("/api/v1/reports")
                        .with(as(reporter.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"EVENT\",\"targetId\":1,\"reason\":\"BORING\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void thirteenthChatMessageInHalfAMinuteIs429() throws Exception {
        User host = user("Host");
        Squad squad = squad(host, approvedEvent(host, null), 5);
        var login = as(host.getEmail());

        for (int i = 1; i <= 12; i++) {
            mvc.perform(post("/api/v1/squads/{s}/messages", squad.getId()).with(login)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hello " + i + "\"}")).andExpect(status().isCreated());
        }
        mvc.perform(post("/api/v1/squads/{s}/messages", squad.getId()).with(login)
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"one too many\"}")).andExpect(status().isTooManyRequests());
    }
}
