package com.alphadraft.skeleton.notification;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationMuteRepository extends JpaRepository<NotificationMute, Long> {

    List<NotificationMute> findByUserId(long userId);

    boolean existsByUserIdAndKind(long userId, String kind);

    void deleteByUserIdAndKind(long userId, String kind);
}
