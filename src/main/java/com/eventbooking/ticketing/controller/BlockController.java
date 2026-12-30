package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.BlockedUser;
import com.eventbooking.ticketing.service.BlockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/blocks")
@RequiredArgsConstructor
public class BlockController {

    private final BlockService blockService;

    @GetMapping
    public List<BlockedUser> mine(Principal principal) {
        return blockService.mine(principal.getName());
    }

    @PostMapping("/{userId}")
    public Map<String, String> block(Principal principal, @PathVariable("userId") Long userId) {
        blockService.block(principal.getName(), userId);
        return Map.of("message", "User blocked");
    }

    @DeleteMapping("/{userId}")
    public Map<String, String> unblock(Principal principal, @PathVariable("userId") Long userId) {
        blockService.unblock(principal.getName(), userId);
        return Map.of("message", "User unblocked");
    }
}
