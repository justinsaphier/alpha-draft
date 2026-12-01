package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueAuditRepository extends JpaRepository<LeagueAudit, Long> {

    List<LeagueAudit> findTop50ByLeagueIdOrderByAtDesc(int leagueId);

    void deleteByLeagueId(int leagueId);
}
