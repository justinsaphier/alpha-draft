package com.alphadraft.skeleton.league;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Trades, free-agent pickups, waiver claims and the league's transaction log. Members only; vetoes
// and the trade settings are for whoever manages the league. Each request first settles anything that
// has come due (see MoveSettler), so nobody acts on an offer or a waiver that is already over.
@RestController
@RequestMapping("/leagues/{leagueId}")
public class TradeController {

    private static final int MAX_PAGE = 100;

    public record OfferBody(Long toTeamId, List<String> give, List<String> get, String message, Long counterTo) {
    }

    public record VetoBody(String reason) {
    }

    // claim asks for a stock that is on waivers instead of adding it at once.
    public record MoveBody(String add, String drop, Boolean claim) {
    }

    // Either the pickup that happened (added is true) or the claim that is now waiting.
    public record MoveResult(boolean added, String add, String drop, String effectiveLabel, MoveViews.ClaimView claim) {
    }

    public record SettingsBody(Boolean reviewEnabled, Boolean botsTrade, Integer addsPerMonth) {
    }

    private final MoveAccess access;
    private final MoveSettler settler;
    private final MoveViews views;
    private final TradeService trades;
    private final FreeAgentService freeAgents;
    private final TradeSettingsService settings;
    private final LeagueService league;

    public TradeController(MoveAccess access, MoveSettler settler, MoveViews views, TradeService trades,
                           FreeAgentService freeAgents, TradeSettingsService settings, LeagueService league) {
        this.access = access;
        this.settler = settler;
        this.views = views;
        this.trades = trades;
        this.freeAgents = freeAgents;
        this.settings = settings;
        this.league = league;
    }

    @GetMapping("/trades")
    public MoveViews.Center center(@PathVariable int leagueId, Authentication caller) {
        Team mine = viewer(leagueId, caller);
        return views.center(leagueId, mine, access.canManage(leagueId, caller));
    }

    // For the badge on the Trades tab, so anyone signed in may ask: someone without a team has none.
    @GetMapping("/trades/pending-count")
    public Map<String, Integer> pendingCount(@PathVariable int leagueId, Authentication caller) {
        Team mine = access.teamOf(leagueId, caller).orElse(null);
        if (mine == null) {
            return Map.of("incoming", 0);
        }
        settler.settleIfDue(leagueId);
        return Map.of("incoming", views.waiting(leagueId, mine));
    }

    @GetMapping("/trades/rosters")
    public MoveViews.TradeDesk desk(@PathVariable int leagueId, Authentication caller) {
        return views.desk(leagueId, viewer(leagueId, caller));
    }

    @PostMapping("/trades")
    public ResponseEntity<MoveViews.TradeView> propose(@PathVariable int leagueId, Authentication caller,
                                                       @RequestBody OfferBody body) {
        Team mine = player(leagueId, caller);
        if (body.toTeamId() == null) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Pick a team to trade with.");
        }
        Trade trade = trades.propose(leagueId, mine, body.toTeamId(), body.give(), body.get(), body.message(), body.counterTo());
        return ResponseEntity.status(HttpStatus.CREATED).body(view(trade, mine, caller));
    }

    @PostMapping("/trades/{tradeId}/accept")
    public MoveViews.TradeView accept(@PathVariable int leagueId, @PathVariable long tradeId, Authentication caller) {
        Team mine = player(leagueId, caller);
        return view(trades.accept(leagueId, tradeId, mine), mine, caller);
    }

    @PostMapping("/trades/{tradeId}/reject")
    public MoveViews.TradeView reject(@PathVariable int leagueId, @PathVariable long tradeId, Authentication caller) {
        Team mine = player(leagueId, caller);
        return view(trades.reject(leagueId, tradeId, mine), mine, caller);
    }

    @PostMapping("/trades/{tradeId}/cancel")
    public MoveViews.TradeView cancel(@PathVariable int leagueId, @PathVariable long tradeId, Authentication caller) {
        Team mine = player(leagueId, caller);
        return view(trades.cancel(leagueId, tradeId, mine), mine, caller);
    }

    @PostMapping("/trades/{tradeId}/veto")
    public MoveViews.TradeView veto(@PathVariable int leagueId, @PathVariable long tradeId, Authentication caller,
                                    @RequestBody(required = false) VetoBody body) {
        access.requireManager(leagueId, caller);
        Team mine = viewer(leagueId, caller);
        return view(trades.veto(leagueId, tradeId, mine, body == null ? null : body.reason()), mine, caller);
    }

    @GetMapping("/trades/settings")
    public TradeSettingsService.View settings(@PathVariable int leagueId, Authentication caller) {
        access.requireViewer(leagueId, caller);
        return settings.view(leagueId, access.canManage(leagueId, caller));
    }

    @PutMapping("/trades/settings")
    public TradeSettingsService.View updateSettings(@PathVariable int leagueId, Authentication caller,
                                                    @RequestBody SettingsBody body) {
        access.requireManager(leagueId, caller);
        settings.update(leagueId, body.reviewEnabled(), body.botsTrade(), body.addsPerMonth());
        return settings.view(leagueId, true);
    }

    @GetMapping("/free-agents")
    public MoveViews.FreeAgents freeAgents(@PathVariable int leagueId, Authentication caller,
                                           @RequestParam(required = false) Integer spot) {
        return views.freeAgents(leagueId, spot, viewer(leagueId, caller));
    }

    @PostMapping("/moves")
    public ResponseEntity<MoveResult> move(@PathVariable int leagueId, Authentication caller, @RequestBody MoveBody body) {
        Team mine = player(leagueId, caller);
        if (Boolean.TRUE.equals(body.claim())) {
            WaiverClaim claim = freeAgents.claim(leagueId, mine, body.add(), body.drop());
            return ResponseEntity.status(HttpStatus.CREATED).body(new MoveResult(false, claim.getAddTicker(),
                    claim.getDropTicker(), null, views.claim(claim)));
        }
        LeagueTransaction done = freeAgents.add(leagueId, mine, body.add(), body.drop());
        return ResponseEntity.status(HttpStatus.CREATED).body(new MoveResult(true, done.getAddTicker(), done.getDropTicker(),
                CallService.label(league.league(leagueId), done.getEffectiveMonth()), null));
    }

    @PostMapping("/moves/claims/{claimId}/cancel")
    public ResponseEntity<Void> cancelClaim(@PathVariable int leagueId, @PathVariable long claimId, Authentication caller) {
        freeAgents.cancelClaim(leagueId, claimId, player(leagueId, caller));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/transactions")
    public MoveViews.Log transactions(@PathVariable int leagueId, Authentication caller,
                                      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        Team mine = viewer(leagueId, caller);
        return views.log(leagueId, mine, access.canManage(leagueId, caller), Math.max(0, page),
                Math.max(1, Math.min(MAX_PAGE, size)));
    }

    // Rule violations as { "message": ... }, as LeagueErrorHandler does for the other league endpoints.
    @ExceptionHandler(LeagueException.class)
    public ResponseEntity<Map<String, String>> refuse(LeagueException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }

    // The caller's team, or null for a manager who does not play. Refuses anyone else.
    private Team viewer(int leagueId, Authentication caller) {
        Team mine = access.requireViewer(leagueId, caller).orElse(null);
        settler.settleIfDue(leagueId);
        return mine;
    }

    private Team player(int leagueId, Authentication caller) {
        Team mine = access.requireTeam(leagueId, caller);
        settler.settleIfDue(leagueId);
        return mine;
    }

    private MoveViews.TradeView view(Trade trade, Team mine, Authentication caller) {
        return views.trade(trade.getLeagueId(), trade.getId(), mine, access.canManage(trade.getLeagueId(), caller));
    }
}
