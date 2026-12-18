package com.alphadraft.skeleton.league;

// Published just before a league's open month locks (the season starting, or the live month closing),
// inside the same transaction, so roster moves that are due are settled on the right side of the lock.
public record MonthClosing(int leagueId) {
}
