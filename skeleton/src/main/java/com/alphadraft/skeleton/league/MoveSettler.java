package com.alphadraft.skeleton.league;

import java.util.LinkedHashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// Keeps trades and waivers on time: expires offers, completes trades whose review is over and
// settles waiver claims. The free Render instance is often asleep, so as well as on a timer this
// runs whenever someone opens or changes a league's moves, and just before a month locks.
@Component
public class MoveSettler {

    private static final Logger log = LoggerFactory.getLogger(MoveSettler.class);

    private final RosterService rosters;
    private final LeagueService league;
    private final TradeService trades;
    private final FreeAgentService freeAgents;
    private final TradeRepository tradeRepository;
    private final WaiverClaimRepository claims;
    private final TransactionTemplate transactions;

    public MoveSettler(RosterService rosters, LeagueService league, TradeService trades, FreeAgentService freeAgents,
                       TradeRepository tradeRepository, WaiverClaimRepository claims, TransactionTemplate transactions) {
        this.rosters = rosters;
        this.league = league;
        this.trades = trades;
        this.freeAgents = freeAgents;
        this.tradeRepository = tradeRepository;
        this.claims = claims;
        this.transactions = transactions;
    }

    // Settles the league if anything is due. The check is a cheap read, so it can run on every request.
    public void settleIfDue(int leagueId) {
        League current = league.league(leagueId);
        if (trades.hasDue(current) || freeAgents.hasDue(current)) {
            transactions.executeWithoutResult(status -> settle(leagueId, false));
        }
    }

    // Runs inside the transaction that locks the month, so both happen or neither does.
    @EventListener
    public void beforeMonthLocks(MonthClosing event) {
        settle(event.leagueId(), true);
    }

    @Scheduled(initialDelayString = "${app.league.moves-check-ms:60000}", fixedDelayString = "${app.league.moves-check-ms:60000}")
    public void settleEveryLeague() {
        Set<Integer> open = new LinkedHashSet<>(tradeRepository.leaguesWithOpenTrades());
        open.addAll(claims.leaguesWithPendingClaims());
        for (int leagueId : open) {
            try {
                settleIfDue(leagueId);
            } catch (RuntimeException e) {
                log.warn("League {}: trades and waivers not settled: {}", leagueId, e.getMessage());
            }
        }
    }

    private void settle(int leagueId, boolean closing) {
        League current = rosters.lock(leagueId);
        trades.settle(current, closing);
        freeAgents.settle(current);
    }
}
