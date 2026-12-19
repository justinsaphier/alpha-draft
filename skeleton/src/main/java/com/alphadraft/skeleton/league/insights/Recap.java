package com.alphadraft.skeleton.league.insights;

import com.alphadraft.skeleton.league.WhatIf;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Call;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Drafted;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Member;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// One scored month as a story: who won, the calls that made and broke it, and what it did to the
// season. Every sentence comes from a template filled with real numbers. Pure arithmetic over a
// LeagueHistory, so the same month always reads the same.
record Recap(List<Headline> headlines, List<TeamMonth> table, List<Call> best, List<Call> worst, List<Award> awards,
             Market market, Matchup matchup, DraftWatch draft) {

    enum Kind { WINNER, TITLE, LEADER, MARKET, BEST_CALL, WORST_CALL, SWEEP, SHORTS, CLIMBER, REGRET }

    record Headline(Kind kind, Line line) {
    }

    // rank is for this month alone; seasonRank, seasonPoints and move are the table after it. right is
    // how many of the team's calls scored; best and worst are its own, null when it had no such call.
    record TeamMonth(int rank, long teamId, double points, Boolean beatMarket, int right, int calls, int seasonRank,
                     double seasonPoints, int move, Call best, Call worst) {
    }

    record Award(String title, long teamId, Line line) {
    }

    // The S&P 500 average played like a team: every spot long, with a 2x.
    record Market(double points, double averageReturnPct, int beatenBy, int teams) {
    }

    record Side(long teamId, double points, Call bestCall) {
    }

    record Matchup(Side winner, Side loser, double gap) {
    }

    // A drafted stock and the points its drafter's calls have made on it this season.
    record Value(long teamId, String ticker, String name, int round, int overall, double points) {
    }

    record DraftWatch(Value steal, Value bust) {
    }

    private static final int TOP = 3;
    private static final int MANY = 3;

    static Recap of(LeagueHistory history, int month, Double marketPoints) {
        Map<Long, Double> scores = history.points().get(month);
        List<Member> finish = history.finish(month);
        Map<Long, List<Call>> byTeam = history.callsByTeam(month);
        Map<Long, LeagueHistory.Place> after = history.table(month);
        Map<Long, LeagueHistory.Place> before = month == 0 ? after : history.table(month - 1);
        Market market = market(scores.values(), marketPoints);
        Comparator<Call> byPoints = Comparator.comparingDouble(Call::points).thenComparing(Call::ticker);
        List<Call> best = history.calls().get(month).stream().filter(call -> call.points() > 0)
                .sorted(byPoints.reversed()).limit(TOP).toList();
        List<Call> worst = history.calls().get(month).stream().filter(call -> call.points() < 0)
                .sorted(byPoints).limit(TOP).toList();

        List<TeamMonth> table = new ArrayList<>();
        for (Member team : finish) {
            double points = scores.get(team.id());
            int rank = 1 + (int) scores.values().stream().filter(other -> other > points + AllPlay.SAME).count();
            List<Call> calls = byTeam.get(team.id());
            LeagueHistory.Place place = after.get(team.id());
            table.add(new TeamMonth(rank, team.id(), points, market == null ? null : points > market.points(),
                    (int) calls.stream().filter(Call::right).count(), calls.size(), place.rank(), place.total(),
                    before.get(team.id()).rank() - place.rank(),
                    calls.stream().filter(call -> call.points() > 0).max(byPoints).orElse(null),
                    calls.stream().filter(call -> call.points() < 0).min(byPoints).orElse(null)));
        }
        Regret regret = regret(history, byTeam);
        return new Recap(headlines(history, month, table, market, best, worst, regret), table, best, worst,
                awards(history, month, table, regret), market, matchup(history, month, byTeam), draft(history, month));
    }

    // One sentence each, the month's story first.
    private static List<Headline> headlines(LeagueHistory history, int month, List<TeamMonth> table, Market market,
                                            List<Call> best, List<Call> worst, Regret regret) {
        Map<Long, Member> teams = history.byId();
        List<Headline> out = new ArrayList<>();
        out.add(new Headline(Kind.WINNER, winner(teams, table, history.labels().get(month))));
        if (month > 0) {
            out.add(new Headline(month == history.labels().size() - 1 ? Kind.TITLE : Kind.LEADER, race(history, month, teams)));
        }
        if (market != null) {
            String who = market.beatenBy() == 0 ? "Nobody" : market.beatenBy() == market.teams() ? "Every team"
                    : market.beatenBy() + " of " + market.teams() + " teams";
            out.add(new Headline(Kind.MARKET, Line.of(who + " beat the market, which scored "
                    + Line.points(market.points()) + " by holding everything long.")));
        }
        if (!best.isEmpty()) {
            Call call = best.get(0);
            out.add(new Headline(Kind.BEST_CALL, Line.of("Call of the month: ", Line.team(teams.get(call.teamId())),
                    call.isShort() ? " went short on " : " went long on ", Line.stock(call.ticker()),
                    (call.levered() ? " with the 2x" : "") + " (" + Line.percent(call.returnPct()) + ") for "
                            + Line.points(call.points()) + ".")));
        }
        if (!worst.isEmpty()) {
            Call call = worst.get(0);
            Member team = teams.get(call.teamId());
            out.add(new Headline(Kind.WORST_CALL, Line.of("Ouch: ", Line.team(team), Line.possessive(team)
                    + (call.isShort() ? " short on " : " long on "), Line.stock(call.ticker()),
                    (call.levered() ? ", with the 2x," : "") + " cost " + Line.gap(call.points()) + " points.")));
        }
        List<TeamMonth> sweeps = table.stream().filter(Recap::sweep).toList();
        if (sweeps.size() >= MANY) {
            out.add(new Headline(Kind.SWEEP, Line.of(sweeps.size() + " teams got every call right.")));
        } else {
            sweeps.forEach(row -> out.add(new Headline(Kind.SWEEP, Line.of(Line.team(teams.get(row.teamId())),
                    " got all " + row.calls() + " calls right."))));
        }
        List<Call> shorts = history.calls().get(month).stream().filter(Call::isShort).toList();
        if (shorts.size() >= 2) {
            long won = shorts.stream().filter(Call::right).count();
            out.add(new Headline(Kind.SHORTS, Line.of(won + " of the league's " + shorts.size() + " shorts paid off.")));
        }
        TeamMonth climber = climber(table);
        if (climber != null) {
            out.add(new Headline(Kind.CLIMBER, Line.of(Line.team(teams.get(climber.teamId())), " climbed "
                    + climber.move() + " places to " + Line.ordinal(climber.seasonRank()) + ".")));
        }
        if (regret != null) {
            out.add(new Headline(Kind.REGRET, Line.of(Line.team(teams.get(regret.teamId())), " would have scored "
                    + Line.points(regret.card().allLong()) + " by going long on everything, and scored "
                    + Line.points(regret.card().actual()) + " instead.")));
        }
        return out;
    }

    private static Line winner(Map<Long, Member> teams, List<TeamMonth> table, String label) {
        List<TeamMonth> first = table.stream().filter(row -> row.rank() == 1).toList();
        TeamMonth top = first.get(0);
        String points = Line.points(top.points());
        if (first.size() == table.size()) {
            return Line.of("Nobody could be separated in " + label + ": every team scored " + points + ".");
        }
        if (first.size() > 2) {
            return Line.of(first.size() + " teams shared " + label + " on " + points + ".");
        }
        if (first.size() == 2) {
            return Line.of(Line.team(teams.get(top.teamId())), " and ", Line.team(teams.get(first.get(1).teamId())),
                    " shared " + label + " on " + points + ".");
        }
        if (top.points() < 0) {
            return Line.of("Nobody made points in " + label + ". ", Line.team(teams.get(top.teamId())),
                    " lost the least, at " + points + ".");
        }
        TeamMonth second = table.get(1);
        return Line.of(Line.team(teams.get(top.teamId())), " won " + label + " with " + points + ", "
                + Line.gap(top.points() - second.points()) + " ahead of ", Line.team(teams.get(second.teamId())), ".");
    }

    // Who leads the season now, or who won it.
    private static Line race(LeagueHistory history, int month, Map<Long, Member> teams) {
        List<LeagueHistory.Place> now = List.copyOf(history.table(month).values());
        LeagueHistory.Place old = history.table(month - 1).values().iterator().next();
        LeagueHistory.Place first = now.get(0);
        LeagueHistory.Place second = now.get(1);
        Line.Part leader = Line.team(teams.get(first.teamId()));
        Line.Part chaser = Line.team(teams.get(second.teamId()));
        String lead = Line.gap(first.total() - second.total());
        int left = history.labels().size() - 1 - month;
        if (left == 0) {
            return Line.of(leader, " won the league on " + Line.points(first.total()) + ", " + lead + " ahead of ", chaser, ".");
        }
        String rest = " with " + Line.count(left, "month") + " left.";
        if (old.teamId() != first.teamId()) {
            return Line.of(leader, " took over first place from ", Line.team(teams.get(old.teamId())),
                    " on " + Line.points(first.total()) + "," + rest);
        }
        return Line.of(leader, " still leads the season, " + lead + " ahead of ", chaser, rest);
    }

    private static Market market(Collection<Double> scores, Double points) {
        return points == null ? null : new Market(points, points / MarketBenchmark.SHARES,
                (int) scores.stream().filter(score -> score > points).count(), scores.size());
    }

    private static boolean sweep(TeamMonth row) {
        return row.calls() > 1 && row.right() == row.calls();
    }

    // The biggest rise in the table, if any team rose at least two places.
    private static TeamMonth climber(List<TeamMonth> table) {
        TeamMonth best = null;
        for (TeamMonth row : table) {
            if (row.move() >= 2 && (best == null || row.move() > best.move())) {
                best = row;
            }
        }
        return best;
    }

    private record Regret(long teamId, WhatIf card) {
    }

    // The one team whose long and short calls cost it the most, if they cost at least 10 points. Only
    // ever one: naming everybody reads like a wall of shame.
    private static Regret regret(LeagueHistory history, Map<Long, List<Call>> byTeam) {
        Regret worst = null;
        for (Member team : history.teams()) {
            WhatIf card = WhatIf.of(byTeam.get(team.id()).stream()
                    .map(c -> new WhatIf.Called(c.ticker(), c.direction(), c.levered(), c.returnPct())).toList());
            if (card.callSkill() <= -10 && (worst == null || card.callSkill() < worst.card().callSkill())) {
                worst = new Regret(team.id(), card);
            }
        }
        return worst;
    }

    private static List<Award> awards(LeagueHistory history, int month, List<TeamMonth> table, Regret regret) {
        List<Award> out = new ArrayList<>();
        List<TeamMonth> sweeps = table.stream().filter(Recap::sweep).toList();
        sweeps.forEach(row -> out.add(new Award("Clean sweep", row.teamId(),
                Line.of("All " + row.calls() + " calls right."))));
        if (sweeps.isEmpty()) {
            int most = table.stream().mapToInt(TeamMonth::right).max().orElse(0);
            List<TeamMonth> sharp = table.stream().filter(row -> row.right() == most && most * 2 > row.calls()).toList();
            if (sharp.size() < MANY) {
                sharp.forEach(row -> out.add(new Award("Sharpest eye", row.teamId(),
                        Line.of(row.right() + " of " + row.calls() + " calls right."))));
            }
        }
        history.calls().get(month).stream().filter(call -> call.isShort() && call.right())
                .max(Comparator.comparingDouble(Call::points).thenComparing(Call::ticker))
                .ifPresent(call -> out.add(new Award("Best short", call.teamId(), Line.of(Line.stock(call.ticker()),
                        " fell " + Line.gap(call.returnPct()) + "%" + (call.levered() ? " with the 2x" : "") + ", worth " + Line.points(call.points()) + "."))));
        TeamMonth climber = climber(table);
        if (climber != null) {
            out.add(new Award("Biggest climber", climber.teamId(),
                    Line.of("Up " + climber.move() + " places to " + Line.ordinal(climber.seasonRank()) + ".")));
        }
        if (regret != null) {
            out.add(new Award("Overthinker", regret.teamId(), Line.of("Going long on everything would have scored "
                    + Line.points(regret.card().allLong()) + ".")));
        }
        return out;
    }

    // The closest two teams of the month: two players if any pair was within 5 points, else anyone.
    private static Matchup matchup(LeagueHistory history, int month, Map<Long, List<Call>> byTeam) {
        List<Member> finish = history.finish(month);
        Matchup people = closest(finish.stream().filter(team -> !team.bot()).toList(), history, month, byTeam);
        return people != null && people.gap() <= 5 ? people : closest(finish, history, month, byTeam);
    }

    private static Matchup closest(List<Member> finish, LeagueHistory history, int month, Map<Long, List<Call>> byTeam) {
        Matchup best = null;
        for (int i = 0; i + 1 < finish.size(); i++) {
            Side a = side(finish.get(i), history, month, byTeam);
            Side b = side(finish.get(i + 1), history, month, byTeam);
            double gap = a.points() - b.points();
            if (best == null || gap < best.gap()) {
                best = new Matchup(a, b, gap);
            }
        }
        return best;
    }

    private static Side side(Member team, LeagueHistory history, int month, Map<Long, List<Call>> byTeam) {
        Call best = byTeam.get(team.id()).stream().max(Comparator.comparingDouble(Call::points)).orElse(null);
        return new Side(team.id(), history.points().get(month).get(team.id()), best);
    }

    // Season so far: the late pick (rounds 4 to 6) that has made its drafter the most, and the early
    // pick (rounds 1 to 3) that has cost it the most. Only months the drafter held it count.
    private static DraftWatch draft(LeagueHistory history, int month) {
        Map<String, Double> earned = new HashMap<>();
        for (List<Call> calls : history.calls().subList(0, month + 1)) {
            calls.forEach(call -> earned.merge(call.teamId() + "|" + call.ticker(), call.points(), Double::sum));
        }
        Value steal = null;
        Value bust = null;
        for (Drafted pick : history.draft()) {
            double points = earned.getOrDefault(pick.teamId() + "|" + pick.ticker(), 0.0);
            Value value = new Value(pick.teamId(), pick.ticker(), pick.name(), pick.round(), pick.overall(), points);
            if (pick.round() > 3 && points > (steal == null ? 0 : steal.points())) {
                steal = value;
            }
            if (pick.round() <= 3 && points < (bust == null ? 0 : bust.points())) {
                bust = value;
            }
        }
        return new DraftWatch(steal, bust);
    }
}
