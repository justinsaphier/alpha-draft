package com.alphadraft.skeleton.league;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByLeagueIdAndOwnerEmailIgnoreCase(int leagueId, String ownerEmail);

    // Every team a player has, across all leagues.
    List<Team> findByOwnerEmailIgnoreCaseOrderByRequestedAtDesc(String ownerEmail);

    List<Team> findByLeagueIdAndStatusIn(int leagueId, Collection<TeamStatus> statuses);

    // The teams with these statuses in every league, for the league list.
    List<Team> findByStatusIn(Collection<TeamStatus> statuses);

    List<Team> findByLeagueIdAndStatusOrderByRequestedAtAsc(int leagueId, TeamStatus status);

    List<Team> findByLeagueId(int leagueId);

    long countByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);
}
