package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.SeatDTO;
import com.eventbooking.ticketing.dto.SeatSuggestion;
import com.eventbooking.ticketing.dto.SquadMessageResponse;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.SquadMember;
import com.eventbooking.ticketing.entity.SquadMessage;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.NotificationType;
import com.eventbooking.ticketing.enums.SeatStatus;
import com.eventbooking.ticketing.enums.ShowStatus;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ForbiddenException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.ShowRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import com.eventbooking.ticketing.repository.SquadMemberRepository;
import com.eventbooking.ticketing.repository.SquadMessageRepository;
import com.eventbooking.ticketing.repository.SquadRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SquadService {

    private static final LocalDateTime EPOCH = LocalDateTime.of(1970, 1, 1, 0, 0);

    /** The seat page lets a person pick at most this many seats in one booking. */
    private static final int MAX_SEATS_PER_BOOKING = 6;

    private final SquadRepository squadRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final SquadMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final RateLimiter rateLimiter;
    private final BlockService blockService;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final SeatMatchingService seatMatchingService;
    private final Clock clock;

    @Transactional
    public void requestToJoinSquad(String userEmail, Long squadId) {
        User user = loadUser(userEmail);
        Squad squad = loadSquad(squadId);

        rateLimiter.check("join:" + user.getId(), 10, 60, "You are sending join requests too quickly. Please wait a minute.");
        if (blockService.blockedEitherWay(user.getId(), squad.getHost().getId())) {
            throw new ForbiddenException("You can't join this squad.");      // does not say who blocked whom
        }
        if (squad.getHost().getId().equals(user.getId())) {
            throw new BadRequestException("You are the host of this squad.");
        }
        if (squadMemberRepository.findBySquadIdAndUserId(squadId, user.getId()).isPresent()) {
            throw new ConflictException("You have already requested to join this squad.");
        }
        squadMemberRepository.save(SquadMember.builder()
                .squad(squad)
                .user(user)
                .status(SquadMemberStatus.PENDING)
                .build());
        notificationService.send(squad.getHost().getId(), NotificationType.JOIN_REQUEST,
                user.getName() + " wants to join your squad \"" + squad.getName() + "\".", "/community#mine");
    }

    /**
     * Host accepts a pending request. Two gates in ONE transaction:
     *   1. PENDING to ACCEPTED, so the same person cannot be counted twice
     *   2. the capacity counter (conditional UPDATE), so the squad can never overfill
     * If the squad is full, the status change from step 1 is rolled back automatically.
     */
    @Transactional
    public void acceptMember(String hostEmail, Long squadId, Long memberUserId) {
        Squad squad = requireHost(hostEmail, squadId);
        String hostName = squad.getHost().getName();       // read now: the bulk updates below clear the persistence context
        String squadName = squad.getName();

        if (squadMemberRepository.transition(squadId, memberUserId,
                SquadMemberStatus.PENDING, SquadMemberStatus.ACCEPTED) != 1) {
            throw new ConflictException("There is no pending request from this user.");
        }
        if (squadRepository.incrementMemberCountIfSpaceAvailable(squadId) == 0) {
            throw new ConflictException("This squad is full.");
        }
        notificationService.send(memberUserId, NotificationType.REQUEST_ACCEPTED,
                hostName + " accepted you into \"" + squadName + "\".", "/community#mine");
    }

    @Transactional
    public void declineMember(String hostEmail, Long squadId, Long memberUserId) {
        Squad squad = requireHost(hostEmail, squadId);
        String squadName = squad.getName();
        if (squadMemberRepository.transition(squadId, memberUserId,
                SquadMemberStatus.PENDING, SquadMemberStatus.REJECTED) != 1) {
            throw new ConflictException("There is no pending request from this user.");
        }
        notificationService.send(memberUserId, NotificationType.REQUEST_DECLINED,
                "Your request to join \"" + squadName + "\" was not accepted.", "/community#squads");
    }

    /**
     * Leave a squad, or withdraw a pending request. The conditional DELETE is the gate: of two simultaneous clicks
     * only one removes the row, so only one place is freed. The host cannot leave their own squad.
     */
    @Transactional
    public void leaveSquad(String email, Long squadId) {
        User user = loadUser(email);
        Squad squad = loadSquad(squadId);
        Long hostId = squad.getHost().getId();             // read now: the bulk statements below clear the persistence context
        String squadName = squad.getName(), userName = user.getName();
        if (hostId.equals(user.getId())) {
            throw new BadRequestException("The host cannot leave their own squad.");
        }
        if (squadMemberRepository.deleteWithStatus(squadId, user.getId(), SquadMemberStatus.ACCEPTED) == 1) {
            squadRepository.decrementMemberCount(squadId);
            notificationService.send(hostId, NotificationType.MEMBER_LEFT,
                    userName + " left your squad \"" + squadName + "\".", "/community#mine");
            return;
        }
        if (squadMemberRepository.deleteWithStatus(squadId, user.getId(), SquadMemberStatus.PENDING) == 1) {
            return;                                         // request withdrawn, no place was taken
        }
        throw new ResourceNotFoundException("You are not in this squad.");
    }

    @Transactional
    public SquadMessageResponse postMessage(String email, Long squadId, String text) {
        User user = loadUser(email);
        Squad squad = loadSquad(squadId);
        requireMember(user, squad);
        rateLimiter.check("chat:" + user.getId(), 12, 30, "You are sending messages too fast. Wait a few seconds.");

        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty() || clean.length() > 500) {
            throw new BadRequestException("A message must be between 1 and 500 characters.");
        }
        SquadMessage saved = messageRepository.save(SquadMessage.builder()
                .squad(squad)
                .sender(user)
                .message(clean)
                .build());
        return SquadMessageResponse.of(saved);
    }

    /** Chat polling: pass the sentAt of the last message you have to get only the newer ones. */
    @Transactional(readOnly = true)
    public List<SquadMessageResponse> messages(String email, Long squadId, LocalDateTime after) {
        User user = loadUser(email);
        Squad squad = loadSquad(squadId);
        requireMember(user, squad);
        Set<Long> blocked = blockService.blockedIds(user.getId());   // people you blocked: their messages are hidden from you
        return messageRepository
                .findBySquadIdAndSentAtAfterOrderBySentAtAsc(squadId, after == null ? EPOCH : after)
                .stream()
                .filter(m -> !blocked.contains(m.getSender().getId()))
                .map(SquadMessageResponse::of)
                .toList();
    }

    /**
     * Suggests seats for the whole squad (host plus accepted members, up to 6) at a show: side by side when a row has
     * room, otherwise the biggest groups of neighbours. Only a suggestion: the person still holds the seats as usual.
     */
    @Transactional(readOnly = true)
    public SeatSuggestion suggestSeats(String email, Long squadId, Long showId) {
        User user = loadUser(email);
        Squad squad = loadSquad(squadId);
        requireMember(user, squad);
        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new ResourceNotFoundException("Show " + showId + " not found."));
        LocalDateTime now = LocalDateTime.now(clock);
        if (show.getStatus() == ShowStatus.CANCELLED || !show.getStartTime().isAfter(now)) {
            throw new BadRequestException("This show is not open for booking.");
        }
        int size = Math.min(squad.getCurrentMemberCount(), MAX_SEATS_PER_BOOKING);

        Map<Long, ShowSeat> byId = new HashMap<>();
        List<SeatDTO> free = new ArrayList<>();
        for (ShowSeat ss : showSeatRepository.findSeatMap(showId)) {
            boolean expiredHold = ss.getStatus() == SeatStatus.HELD && ss.getHeldUntil() != null && ss.getHeldUntil().isBefore(now);
            if (ss.getStatus() == SeatStatus.AVAILABLE || expiredHold) {
                byId.put(ss.getId(), ss);
                free.add(SeatDTO.builder().id(ss.getId()).rowLetter(ss.getSeat().getRowLabel())
                        .seatNumber(ss.getSeat().getSeatNo()).status("AVAILABLE").build());
            }
        }
        SeatMatchingService.Suggestion s = seatMatchingService.suggest(free, size);
        List<SeatSuggestion.Seat> seats = s.seats().stream().map(d -> {
            ShowSeat ss = byId.get(d.getId());
            return new SeatSuggestion.Seat(ss.getId(), d.getRowLetter(), d.getSeatNumber(), ss.getPrice());
        }).toList();
        String message = seats.isEmpty() ? "There are not enough free seats for " + size + " people."
                : s.together() ? "Found " + size + " seats side by side in row " + seats.get(0).row() + "."
                : "No row has " + size + " seats together, so these are the closest seats we could find.";
        return new SeatSuggestion(squadId, showId, size, s.together(), message, seats);
    }

    // ---------- helpers ----------

    private User loadUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private Squad loadSquad(Long squadId) {
        return squadRepository.findById(squadId)
                .orElseThrow(() -> new ResourceNotFoundException("Squad " + squadId + " not found."));
    }

    private Squad requireHost(String hostEmail, Long squadId) {
        User host = loadUser(hostEmail);
        Squad squad = loadSquad(squadId);
        if (!squad.getHost().getId().equals(host.getId())) {
            throw new ForbiddenException("Only the host can manage this squad.");
        }
        return squad;
    }

    private void requireMember(User user, Squad squad) {
        boolean isHost = squad.getHost().getId().equals(user.getId());
        boolean isAccepted = squadMemberRepository.existsBySquadIdAndUserIdAndStatus(
                squad.getId(), user.getId(), SquadMemberStatus.ACCEPTED);
        if (!isHost && !isAccepted) {
            throw new ForbiddenException("Only squad members can read or post messages.");
        }
    }
}
