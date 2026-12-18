package com.alphadraft.skeleton.notification;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationEmailRepository extends JpaRepository<NotificationEmail, Long> {

    List<NotificationEmail> findBySentAtIsNullOrderByIdAsc();

    List<NotificationEmail> findByUserIdAndKindAndSentAtIsNullOrderByIdAsc(long userId, String kind);

    boolean existsByUserIdAndKindAndSentAtAfter(long userId, String kind, Instant moment);

    boolean existsByUserIdAndOnceKey(long userId, String onceKey);

    void deleteByCreatedAtBefore(Instant moment);
}
