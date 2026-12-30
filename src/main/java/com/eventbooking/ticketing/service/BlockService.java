package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.BlockedUser;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.entity.UserBlock;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.SquadMemberRepository;
import com.eventbooking.ticketing.repository.SquadRepository;
import com.eventbooking.ticketing.repository.UserBlockRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.HashSet;

@Service
@RequiredArgsConstructor
public class BlockService {

    private final UserBlockRepository blockRepository;
    private final UserRepository userRepository;
    private final SquadRepository squadRepository;
    private final SquadMemberRepository squadMemberRepository;

    /** Blocking twice is fine (it stays blocked). Pending join requests from that person to your squads are declined. */
    @Transactional
    public void block(String email, Long userId) {
        User me = loadUser(email);
        if (me.getId().equals(userId)) throw new BadRequestException("You cannot block yourself.");
        User other = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (!blockRepository.existsByBlockerIdAndBlockedId(me.getId(), other.getId())) {
            try {
                blockRepository.saveAndFlush(UserBlock.builder().blocker(me).blocked(other).build());
            } catch (DataIntegrityViolationException ignored) {
                // a simultaneous second block: already blocked, nothing to do
            }
        }
        for (Squad s : squadRepository.findByHostId(me.getId())) {
            squadMemberRepository.transition(s.getId(), other.getId(), SquadMemberStatus.PENDING, SquadMemberStatus.REJECTED);
        }
    }

    @Transactional
    public void unblock(String email, Long userId) {
        blockRepository.deleteBlock(loadUser(email).getId(), userId);
    }

    @Transactional(readOnly = true)
    public List<BlockedUser> mine(String email) {
        return blockRepository.findByBlockerWithBlocked(loadUser(email).getId()).stream()
                .map(b -> new BlockedUser(b.getBlocked().getId(), b.getBlocked().getName())).toList();
    }

    /** True if either person has blocked the other. Used to keep them out of each other's squads. */
    @Transactional(readOnly = true)
    public boolean blockedEitherWay(Long a, Long b) {
        return blockRepository.existsByBlockerIdAndBlockedId(a, b) || blockRepository.existsByBlockerIdAndBlockedId(b, a);
    }

    /** Ids of the people this user has blocked (their chat messages are hidden from this user). */
    @Transactional(readOnly = true)
    public Set<Long> blockedIds(Long blockerId) {
        return new HashSet<>(blockRepository.findBlockedIds(blockerId));
    }

    private User loadUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }
}
