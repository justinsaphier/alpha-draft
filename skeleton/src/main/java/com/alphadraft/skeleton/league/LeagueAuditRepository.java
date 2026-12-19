package com.alphadraft.skeleton.league;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LeagueAuditRepository extends JpaRepository<LeagueAudit, Long> {

    List<LeagueAudit> findTop50ByLeagueIdOrderByAtDesc(int leagueId);

    Optional<LeagueAudit> findFirstByLeagueIdAndActionOrderByAtDesc(int leagueId, String action);

    // One page of the league's feed, newest first, starting after the row (at, id). Players save their
    // calls over and over while deciding, so "X saved Jan 2027 calls" is left out for everyone; the
    // underscores stand for exactly that month label.
    @Query("select a from LeagueAudit a where a.leagueId = :leagueId and a.action not in :hidden"
            + " and not (a.action = 'CALLS' and a.detail like '% saved ___ ____ calls')"
            + " and (a.at < :at or (a.at = :at and a.id < :id)) order by a.at desc, a.id desc")
    List<LeagueAudit> feed(int leagueId, Collection<String> hidden, Instant at, long id, Limit limit);

    void deleteByLeagueId(int leagueId);
}
