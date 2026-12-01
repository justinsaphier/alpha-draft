package com.alphadraft.skeleton.league;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CallPickRepository extends JpaRepository<CallPick, Long> {

    List<CallPick> findByTeamIdAndMonthIndex(long teamId, int monthIndex);

    void deleteByTeamIdIn(Collection<Long> teamIds);
}
