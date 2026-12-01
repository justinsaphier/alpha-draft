package com.alphadraft.skeleton.league;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueRepository extends JpaRepository<League, Integer> {

    List<League> findAllByOrderByIdAsc();
}
