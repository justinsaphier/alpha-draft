package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// What the league home shows besides the summary and the standings: the live scoreboard, the activity
// feed and the chat. Anyone signed in may see the scoreboard, like the standings; the feed and the chat
// are for the league's players and managers.
@RestController
@RequestMapping("/leagues")
public class LeagueHomeController {

    public record MessageBody(String body) {
    }

    private final ScoreboardService scoreboards;
    private final LeagueActivityService activity;
    private final LeagueChatService chat;

    public LeagueHomeController(ScoreboardService scoreboards, LeagueActivityService activity, LeagueChatService chat) {
        this.scoreboards = scoreboards;
        this.activity = activity;
        this.chat = chat;
    }

    @GetMapping("/{leagueId}/scoreboard")
    public ScoreboardService.Scoreboard scoreboard(@PathVariable int leagueId) {
        return scoreboards.of(leagueId);
    }

    @GetMapping("/{leagueId}/activity")
    public LeagueActivityService.Page activity(@PathVariable int leagueId, Authentication caller,
                                               @RequestParam(required = false) Long before,
                                               @RequestParam(defaultValue = "20") int limit) {
        return activity.page(leagueId, caller, before, limit);
    }

    // The latest from all the caller's leagues, for the notification bell.
    @GetMapping("/activity")
    public List<LeagueActivityService.Event> myActivity(Authentication caller) {
        return activity.acrossLeagues(caller);
    }

    @GetMapping("/{leagueId}/messages")
    public LeagueChatService.Messages messages(@PathVariable int leagueId, Authentication caller,
                                               @RequestParam(required = false) Long after,
                                               @RequestParam(required = false) Long before) {
        return chat.list(leagueId, caller, after, before);
    }

    @PostMapping("/{leagueId}/messages")
    public ResponseEntity<LeagueChatService.Message> post(@PathVariable int leagueId, Authentication caller,
                                                          @RequestBody MessageBody body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(chat.post(leagueId, caller, body.body()));
    }

    @DeleteMapping("/{leagueId}/messages/{messageId}")
    public ResponseEntity<Void> delete(@PathVariable int leagueId, @PathVariable long messageId, Authentication caller) {
        chat.delete(leagueId, caller, messageId);
        return ResponseEntity.noContent().build();
    }
}
