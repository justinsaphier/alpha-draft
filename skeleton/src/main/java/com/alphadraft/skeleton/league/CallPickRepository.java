package com.alphadraft.skeleton.league;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CallPickRepository extends JpaRepository<CallPick, Long> {

    List<CallPick> findByTeamIdAndMonthIndex(long teamId, int monthIndex);

    // Every call of several teams at once, for the standings.
    List<CallPick> findByTeamIdInOrderByTickerAsc(Collection<Long> teamIds);

    void deleteByTeamIdIn(Collection<Long> teamIds);
}
