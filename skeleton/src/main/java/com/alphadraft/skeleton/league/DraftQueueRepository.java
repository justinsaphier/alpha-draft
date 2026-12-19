package com.alphadraft.skeleton.league;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DraftQueueRepository extends JpaRepository<DraftQueueEntry, Long> {

    List<DraftQueueEntry> findByTeamIdOrderByPositionAsc(long teamId);

    @Modifying
    @Query("delete from DraftQueueEntry e where e.teamId = :teamId")
    void clear(@Param("teamId") long teamId);

    @Modifying
    @Query("delete from DraftQueueEntry e where e.teamId = :teamId and e.stockId in :stockIds")
    void removeFromTeam(@Param("teamId") long teamId, @Param("stockIds") Collection<Integer> stockIds);

    @Modifying
    @Query("delete from DraftQueueEntry e where e.leagueId = :leagueId and e.stockId = :stockId")
    void removeFromLeague(@Param("leagueId") int leagueId, @Param("stockId") int stockId);

    void deleteByLeagueId(int leagueId);
}
