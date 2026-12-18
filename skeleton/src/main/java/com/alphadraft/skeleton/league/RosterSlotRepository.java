package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RosterSlotRepository extends JpaRepository<RosterSlot, Long> {

    // In the order they were added: the draft's order first, then later moves.
    List<RosterSlot> findByLeagueIdOrderByIdAsc(int leagueId);

    boolean existsByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);
}
