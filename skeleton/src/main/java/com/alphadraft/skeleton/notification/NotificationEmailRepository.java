package com.alphadraft.skeleton.notification;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationEmailRepository extends JpaRepository<NotificationEmail, Long> {

    List<NotificationEmail> findBySentAtIsNullOrderByIdAsc();

    List<NotificationEmail> findByUserIdAndKindAndSentAtIsNullOrderByIdAsc(long userId, String kind);

    // Whether the player got an email of this kind after a moment, leaving out those sent every time.
    @Query("select count(e) > 0 from NotificationEmail e where e.userId = :userId and e.kind = :kind"
            + " and e.sentAt > :moment and (e.everyTime is null or e.everyTime = false)")
    boolean gotOneSince(@Param("userId") long userId, @Param("kind") String kind, @Param("moment") Instant moment);

    boolean existsByUserIdAndOnceKey(long userId, String onceKey);

    void deleteByCreatedAtBefore(Instant moment);
}
