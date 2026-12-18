package com.alphadraft.skeleton.league;

import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// A player's own draft preparation: their queue and autodraft. The board and making a pick are in
// LeagueController.
@RestController
@RequestMapping("/leagues/{leagueId}/draft")
public class DraftRoomController {

    public record QueueBody(List<String> tickers) {
    }

    public record AutodraftBody(Boolean enabled) {
    }

    public record AutodraftView(boolean enabled) {
    }

    private final DraftQueueService queues;
    private final DraftService draft;

    public DraftRoomController(DraftQueueService queues, DraftService draft) {
        this.queues = queues;
        this.draft = draft;
    }

    @GetMapping("/queue")
    public DraftQueueService.Queue queue(@PathVariable int leagueId, Principal principal) {
        return queues.view(leagueId, principal.getName());
    }

    @PutMapping("/queue")
    public DraftQueueService.Queue saveQueue(@PathVariable int leagueId, Principal principal, @RequestBody QueueBody body) {
        return queues.replace(leagueId, principal.getName(), body.tickers());
    }

    // Turning it on while on the clock makes the pick at once.
    @PutMapping("/autodraft")
    public AutodraftView autodraft(@PathVariable int leagueId, Principal principal, @RequestBody AutodraftBody body) {
        if (body.enabled() == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Say whether autodraft should be on.");
        }
        return new AutodraftView(draft.setAutodraft(leagueId, principal.getName(), body.enabled()));
    }
}
