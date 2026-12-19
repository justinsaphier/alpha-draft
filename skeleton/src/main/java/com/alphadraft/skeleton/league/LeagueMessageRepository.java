package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueMessageRepository extends JpaRepository<LeagueMessage, Long> {

    List<LeagueMessage> findByLeagueIdAndIdLessThanOrderByIdDesc(int leagueId, long before, Limit limit);

    List<LeagueMessage> findByLeagueIdAndIdGreaterThanOrderByIdAsc(int leagueId, long after, Limit limit);

    boolean existsByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);

    void deleteByTeamId(long teamId);
}
