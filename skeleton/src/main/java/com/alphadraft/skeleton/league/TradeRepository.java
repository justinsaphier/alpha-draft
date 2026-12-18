package com.alphadraft.skeleton.league;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByLeagueIdAndStatusInOrderByCreatedAtAscIdAsc(int leagueId, Collection<String> statuses);

    // A team's offers, made and received, newest first.
    @Query("select t from Trade t where t.leagueId = :leagueId and (t.fromTeamId = :teamId or t.toTeamId = :teamId) "
            + "order by t.createdAt desc, t.id desc")
    List<Trade> ofTeam(int leagueId, long teamId, Pageable page);

    List<Trade> findByLeagueIdAndStatusOrderByDecidedAtDescIdDesc(int leagueId, String status, Pageable page);

    boolean existsByLeagueIdAndFromTeamIdAndToTeamIdAndOfferedForMonth(int leagueId, long fromTeamId, long toTeamId,
                                                                     int offeredForMonth);

    boolean existsByLeagueId(int leagueId);

    // Leagues with an offer or review still open, for the scheduled check.
    @Query("select distinct t.leagueId from Trade t where t.status in ('PROPOSED', 'ACCEPTED')")
    List<Integer> leaguesWithOpenTrades();

    void deleteByLeagueId(int leagueId);
}
