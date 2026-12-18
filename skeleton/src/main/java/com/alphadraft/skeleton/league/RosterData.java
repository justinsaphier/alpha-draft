package com.alphadraft.skeleton.league;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Clears everything trades and roster moves stored for a league that is being deleted.
@Component
public class RosterData {

    private final RosterSlotRepository slots;
    private final TradeRepository trades;
    private final LeagueTransactionRepository transactions;
    private final WaiverClaimRepository claims;
    private final TradeSettingsRepository settings;

    public RosterData(RosterSlotRepository slots, TradeRepository trades, LeagueTransactionRepository transactions,
                      WaiverClaimRepository claims, TradeSettingsRepository settings) {
        this.slots = slots;
        this.trades = trades;
        this.transactions = transactions;
        this.claims = claims;
        this.settings = settings;
    }

    @Transactional
    public void deleteLeague(int leagueId) {
        slots.deleteByLeagueId(leagueId);
        trades.deleteByLeagueId(leagueId);
        transactions.deleteByLeagueId(leagueId);
        claims.deleteByLeagueId(leagueId);
        settings.findById(leagueId).ifPresent(settings::delete);
    }
}
