package com.southpawn.bari360.notify;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** An in-app message for one user: shown under the bell and on /notifications. */
@Entity
@Table(name = "notifications", indexes = @Index(columnList = "userId, readFlag"))
@Getter
@Setter
@NoArgsConstructor
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false, length = 500)
    private String text;
    @Column(length = 200)
    private String link;
    @Column(nullable = false)
    private boolean readFlag;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
