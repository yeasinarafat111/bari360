package com.southpawn.bari360.applink;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One handled callback. Rows older than the TTL are purged. Holds a key only, never a body. */
@Entity
@Table(name = "callback_events", indexes = @Index(name = "ix_callback_events_received", columnList = "receivedAt"))
@Getter
@Setter
@NoArgsConstructor
public class CallbackEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String dedupeKey; // "<type>:<key>"

    @Column(nullable = false, length = 32)
    private String type;

    @Column(nullable = false)
    private Instant receivedAt;

    public CallbackEvent(String type, String dedupeKey, Instant receivedAt) {
        this.type = type;
        this.dedupeKey = dedupeKey;
        this.receivedAt = receivedAt;
    }
}
