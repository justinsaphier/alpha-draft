package com.alphadraft.skeleton.controller;

import com.alphadraft.skeleton.league.LeagueRepository;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// GET /health, open to anyone. Runs one tiny query, so a ping proves the database answers. A
// scheduled ping (.github/workflows/keep-alive.yml) keeps the free Render instance awake for the
// end-of-day price job, and keeps the free Supabase project from pausing for inactivity.
@RestController
public class HealthController {

    private final LeagueRepository leagues;

    public HealthController(LeagueRepository leagues) {
        this.leagues = leagues;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        try {
            return ResponseEntity.ok(Map.of("status", "ok", "leagues", leagues.count()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(503).body(Map.of("status", "database unavailable"));
        }
    }
}
