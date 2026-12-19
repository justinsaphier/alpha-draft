package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.auth.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The league's message board. Players of the league write on it; they can delete their own messages, and
// whoever manages the league can delete any.
@Service
public class LeagueChatService {

    static final int PAGE = 50;
    static final int PER_MINUTE = 10;

    // canDelete: the caller wrote it or manages the league.
    public record Message(long id, long teamId, String teamName, String teamColor, String body, Instant at,
                          boolean mine, boolean canDelete) {
    }

    // Oldest first. hasMore: there are more in the direction asked for (newer ones with "after", earlier
    // ones otherwise). canPost is false for a manager who has no team in the league.
    public record Messages(List<Message> messages, boolean hasMore, boolean canPost) {
    }

    private final LeagueMembers members;
    private final LeagueMessageRepository messages;
    private final LeagueService league;
    private final Clock clock;
    private final RateLimiter posts;

    public LeagueChatService(LeagueMembers members, LeagueMessageRepository messages, LeagueService league, Clock clock) {
        this.members = members;
        this.messages = messages;
        this.league = league;
        this.clock = clock;
        this.posts = new RateLimiter(PER_MINUTE, Duration.ofMinutes(1), clock);
    }

    // The latest messages; with after, the ones written since that id; with before, the page before it.
    @Transactional(readOnly = true)
    public Messages list(int leagueId, Authentication caller, Long after, Long before) {
        LeagueMembers.Member member = members.require(leagueId, caller);
        Limit limit = Limit.of(PAGE + 1);
        List<LeagueMessage> rows = new ArrayList<>(after != null
                ? messages.findByLeagueIdAndIdGreaterThanOrderByIdAsc(leagueId, after, limit)
                : messages.findByLeagueIdAndIdLessThanOrderByIdDesc(leagueId, before == null ? Long.MAX_VALUE : before, limit));
        boolean hasMore = rows.size() > PAGE;
        if (hasMore) {
            rows.remove(PAGE);
        }
        if (after == null) {
            Collections.reverse(rows);
        }
        Map<Long, Team> teams = new HashMap<>();
        league.seatedTeams(leagueId).forEach(team -> teams.put(team.getId(), team));
        List<Message> out = rows.stream().filter(row -> teams.containsKey(row.getTeamId()))
                .map(row -> view(row, teams.get(row.getTeamId()), member)).toList();
        return new Messages(out, hasMore, member.team() != null);
    }

    @Transactional
    public Message post(int leagueId, Authentication caller, String body) {
        LeagueMembers.Member member = members.require(leagueId, caller);
        if (member.team() == null) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "Only teams in this league can post messages.");
        }
        String text = clean(body);
        if (text.isEmpty()) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Write a message first.");
        }
        if (text.length() > LeagueMessage.MAX_BODY) {
            throw new LeagueException(HttpStatus.BAD_REQUEST, "Messages are " + LeagueMessage.MAX_BODY + " characters or fewer.");
        }
        if (!posts.tryAcquire(caller.getName().toLowerCase(Locale.ROOT))) {
            throw new LeagueException(HttpStatus.TOO_MANY_REQUESTS, "That's a lot of messages. Wait a minute and try again.");
        }
        return view(messages.save(new LeagueMessage(leagueId, member.team().getId(), text, clock.instant())), member.team(), member);
    }

    @Transactional
    public void delete(int leagueId, Authentication caller, long messageId) {
        LeagueMembers.Member member = members.require(leagueId, caller);
        LeagueMessage message = messages.findById(messageId).filter(row -> row.getLeagueId() == leagueId)
                .orElseThrow(() -> new LeagueException(HttpStatus.NOT_FOUND, "That message is already gone."));
        if (!member.manager() && !member.isTeam(message.getTeamId())) {
            throw new LeagueException(HttpStatus.FORBIDDEN, "You can only delete your own messages.");
        }
        messages.delete(message);
    }

    private static Message view(LeagueMessage row, Team team, LeagueMembers.Member member) {
        boolean mine = member.isTeam(row.getTeamId());
        return new Message(row.getId(), row.getTeamId(), team.getName(), team.getColor(), row.getBody(), row.getCreatedAt(),
                mine, mine || member.manager());
    }

    // Line breaks stay, at most one blank line in a row. Other control characters go: PostgreSQL refuses
    // some of them, and the ones that reorder text could disguise what a message says.
    private static String clean(String body) {
        return body == null ? "" : body.replaceAll("\\r\\n?", "\n")
                .replaceAll("[\\x00-\\x08\\x0B-\\x1F\\x7F-\\x9F\\u202A-\\u202E\\u2066-\\u2069]", "")
                .replaceAll("\\n{3,}", "\n\n").strip();
    }
}
