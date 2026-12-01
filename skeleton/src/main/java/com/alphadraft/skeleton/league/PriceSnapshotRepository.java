package com.alphadraft.skeleton.league;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {

    Optional<PriceSnapshot> findByLeagueIdAndStockIdAndMonthIndex(int leagueId, int stockId, int monthIndex);

    List<PriceSnapshot> findByLeagueId(int leagueId);

    void deleteByLeagueId(int leagueId);
}
