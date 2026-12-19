package com.alphadraft.skeleton.league;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Who holds what in one league, month by month, read once so a page can ask many questions of it.
public final class LeagueRosters {

    private final List<RosterSlot> slots;

    LeagueRosters(List<RosterSlot> slots) {
        this.slots = List.copyOf(slots);
    }

    // Every stock any team has held, history included.
    public List<RosterSlot> all() {
        return slots;
    }

    public List<RosterSlot> at(int month) {
        return slots.stream().filter(slot -> slot.isActiveIn(month)).toList();
    }

    // A team's roster in a month, in spot order.
    public List<RosterSlot> teamAt(long teamId, int month) {
        return slots.stream()
                .filter(slot -> slot.getTeamId() == teamId && slot.isActiveIn(month))
                .sorted(Comparator.comparingInt(RosterSlot::getSpotId))
                .toList();
    }

    // The same, as ticker to stock id, for scoring the month's calls.
    public Map<String, Integer> stockIdsAt(long teamId, int month) {
        Map<String, Integer> out = new HashMap<>();
        teamAt(teamId, month).forEach(slot -> out.put(slot.getTicker(), slot.getStockId()));
        return out;
    }

    // What a team holds once every agreed move has taken effect, in spot order. Moves build on this.
    public List<RosterSlot> held(long teamId) {
        return slots.stream()
                .filter(slot -> slot.getTeamId() == teamId && slot.isOpen())
                .sorted(Comparator.comparingInt(RosterSlot::getSpotId))
                .toList();
    }

    public List<RosterSlot> held() {
        return slots.stream().filter(RosterSlot::isOpen).toList();
    }

    public Optional<RosterSlot> holding(long teamId, String ticker) {
        return held(teamId).stream().filter(slot -> slot.getTicker().equalsIgnoreCase(ticker)).findFirst();
    }

    public Optional<RosterSlot> holderOf(int stockId) {
        return slots.stream().filter(slot -> slot.isOpen() && slot.getStockId() == stockId).findFirst();
    }
}
