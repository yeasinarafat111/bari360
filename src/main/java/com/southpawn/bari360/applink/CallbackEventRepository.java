package com.southpawn.bari360.applink;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface CallbackEventRepository extends JpaRepository<CallbackEvent, Long> {

    Optional<CallbackEvent> findByDedupeKey(String dedupeKey);

    @Transactional
    @Modifying
    @Query("delete from CallbackEvent e where e.receivedAt < :cutoff")
    int deleteOlderThan(Instant cutoff);
}
