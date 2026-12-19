package com.alphadraft.skeleton.league.insights;

import java.util.Collection;
import java.util.Map;

// A team's record if it had played every other team: each month, one win for every team it outscored.
public record AllPlay(int wins, int losses, int ties) {

    static final AllPlay NONE = new AllPlay(0, 0, 0);
    // Scores closer than this are the same score, apart from rounding.
    static final double SAME = 1e-9;

    // One score against the others.
    static AllPlay against(double points, Collection<Double> others) {
        int wins = 0;
        int losses = 0;
        int ties = 0;
        for (double other : others) {
            if (Math.abs(points - other) < SAME) {
                ties++;
            } else if (points > other) {
                wins++;
            } else {
                losses++;
            }
        }
        return new AllPlay(wins, losses, ties);
    }

    // A team's month against the rest of the league.
    static AllPlay of(long teamId, Map<Long, Double> month) {
        return against(month.get(teamId), month.entrySet().stream()
                .filter(entry -> entry.getKey() != teamId).map(Map.Entry::getValue).toList());
    }

    AllPlay plus(AllPlay more) {
        return new AllPlay(wins + more.wins, losses + more.losses, ties + more.ties);
    }

    // The share of games won, from 0 to 1, with a tie as half a win.
    double share() {
        int games = wins + losses + ties;
        return games == 0 ? 0 : (wins + ties / 2.0) / games;
    }
}
