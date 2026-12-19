package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WaiverClaimRepository extends JpaRepository<WaiverClaim, Long> {

    List<WaiverClaim> findByLeagueIdAndStatusOrderBySettlesAtAscIdAsc(int leagueId, String status);

    // A team's latest claims, whatever became of them.
    List<WaiverClaim> findTop10ByLeagueIdAndTeamIdOrderByPlacedAtDescIdDesc(int leagueId, long teamId);

    @Query("select distinct c.leagueId from WaiverClaim c where c.status = 'PENDING'")
    List<Integer> leaguesWithPendingClaims();

    void deleteByLeagueId(int leagueId);
}
