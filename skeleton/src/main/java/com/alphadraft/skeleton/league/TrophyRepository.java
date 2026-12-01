package com.alphadraft.skeleton.league;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrophyRepository extends JpaRepository<Trophy, Long> {

    List<Trophy> findByOwnerEmailIgnoreCaseOrderByAwardedAtDesc(String ownerEmail);

    long countByOwnerEmailIgnoreCase(String ownerEmail);

    Optional<Trophy> findByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);
}
