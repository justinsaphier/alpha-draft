package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AutodraftTeamRepository extends JpaRepository<AutodraftTeam, Long> {

    List<AutodraftTeam> findByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);
}
