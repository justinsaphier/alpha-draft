package com.alphadraft.skeleton.league;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LeagueTransactionRepository extends JpaRepository<LeagueTransaction, Long> {

    // The log a viewer may see, newest first: a veto shows only to the two teams and the league's managers.
    @Query("select t from LeagueTransaction t where t.leagueId = :leagueId and (t.type <> 'VETO' or :seesVetoes = true "
            + "or t.teamId = :teamId or t.otherTeamId = :teamId) order by t.at desc, t.id desc")
    Page<LeagueTransaction> visibleLog(int leagueId, long teamId, boolean seesVetoes, Pageable page);

    // Recent pickups, oldest first: the stocks they dropped are on waivers.
    List<LeagueTransaction> findByLeagueIdAndTypeAndAtAfterOrderByAtAscIdAsc(int leagueId, String type, Instant after);

    int countByLeagueIdAndTeamIdAndTypeAndEffectiveMonth(int leagueId, long teamId, String type, int effectiveMonth);

    void deleteByLeagueId(int leagueId);
}
