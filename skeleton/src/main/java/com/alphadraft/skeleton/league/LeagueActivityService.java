package com.alphadraft.skeleton.league;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The league's news feed, read from the audit log.
@Service
public class LeagueActivityService {

    static final int MAX_PAGE = 50;
    // How much of each league the "all my leagues" feed behind the bell looks at.
    private static final int PER_LEAGUE = 15;
    private static final int ACROSS_LEAGUES = 30;

    // Who asked to join and who was turned down is between them and the commissioner, and so are invites.
    private static final Set<String> MANAGERS_ONLY = Set.of("REQUEST", "REJECT", "INVITE");
    private static final Set<String> NOTHING = Set.of("");
    // One draft is dozens of picks, which would push everything else out of the bell.
    private static final Set<String> NOT_IN_BELL = Set.of("PICK");
    private static final Set<String> KNOWN = Set.of("CREATE", "REQUEST", "REJECT", "JOIN", "LEAVE", "REMOVE", "INVITE",
            "SETTINGS", "DRAFT", "PICK", "CALLS", "LOCK", "SEASON", "SCORE", "TROPHY", "OVERRIDE", "TRADE", "VETO", "ADD",
            "DROP", "WAIVER");

    // Comes after every real row, for the first page.
    private static final Instant NEWEST = Instant.parse("9999-01-01T00:00:00Z");

    // type is the audit action, or OTHER for one this version does not know. message is the whole
    // sentence; parts is the same sentence cut up so names can be linked. teamId is the team that did it.
    // month is the 0-based season month of a LOCK or SCORE event. mine: the caller's own team did it.
    public record Event(long id, int leagueId, String leagueName, Instant at, String type, String message,
                        List<ActivityLine.Part> parts, Long teamId, String teamColor, Integer month, boolean mine) {
    }

    public record Page(List<Event> events, boolean hasMore) {
    }

    private final LeagueService league;
    private final LeagueMembers members;
    private final LeagueAuditRepository audit;

    public LeagueActivityService(LeagueService league, LeagueMembers members, LeagueAuditRepository audit) {
        this.league = league;
        this.members = members;
        this.audit = audit;
    }

    // Newest first. before is the id of the last event already shown, or null for the first page.
    @Transactional(readOnly = true)
    public Page page(int leagueId, Authentication caller, Long before, int limit) {
        return page(members.require(leagueId, caller), before, Math.max(1, Math.min(MAX_PAGE, limit)), NOTHING);
    }

    // The latest from every league the caller plays in, newest first, without the draft picks.
    @Transactional(readOnly = true)
    public List<Event> acrossLeagues(Authentication caller) {
        List<Event> out = new ArrayList<>();
        for (Team mine : league.teamsOwnedBy(caller.getName())) {
            if (mine.getStatus() == TeamStatus.ACCEPTED) {
                out.addAll(page(members.require(mine.getLeagueId(), caller), null, PER_LEAGUE, NOT_IN_BELL).events());
            }
        }
        return out.stream().sorted(Comparator.comparing(Event::at).thenComparing(Event::id).reversed())
                .limit(ACROSS_LEAGUES).toList();
    }

    private Page page(LeagueMembers.Member member, Long before, int limit, Set<String> leftOut) {
        int leagueId = member.league().getId();
        Instant at = NEWEST;
        long id = Long.MAX_VALUE;
        if (before != null) {
            LeagueAudit last = audit.findById(before).filter(row -> row.getLeagueId() == leagueId).orElse(null);
            if (last == null) {
                return new Page(List.of(), false);
            }
            at = last.getAt();
            id = last.getId();
        }
        Set<String> hidden = new HashSet<>(leftOut);
        hidden.addAll(member.manager() ? NOTHING : MANAGERS_ONLY);
        List<LeagueAudit> rows = audit.feed(leagueId, hidden, at, id, Limit.of(limit + 1));
        List<Team> teams = league.seatedTeams(leagueId);
        List<String> months = CallService.labels(member.league());
        List<Event> events = rows.stream().limit(limit).map(row -> event(member, row, teams, months)).toList();
        return new Page(events, rows.size() > limit);
    }

    private static Event event(LeagueMembers.Member member, LeagueAudit row, List<Team> teams, List<String> months) {
        ActivityLine line = ActivityLine.of(row.getAction(), row.getDetail(), teams, member.manager());
        Team actor = line.actor();
        int month = line.month() == null ? -1 : months.indexOf(line.month());
        return new Event(row.getId(), row.getLeagueId(), member.league().getName(), row.getAt(),
                KNOWN.contains(row.getAction()) ? row.getAction() : "OTHER", line.message(), line.parts(),
                actor == null ? null : actor.getId(), actor == null ? null : actor.getColor(), month < 0 ? null : month,
                actor != null && member.isTeam(actor.getId()));
    }
}
