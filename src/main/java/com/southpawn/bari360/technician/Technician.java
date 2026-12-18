package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "technicians")
@Getter
@Setter
@NoArgsConstructor
public class Technician {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    private String trade; // primary trade: Plumber, Electrician, AC, Lift, CCTV, Solar

    /** Comma-separated trades when a technician offers multiple trades. */
    private String trades;

    private String nidNumber;

    @Column(length = 4)
    private String nidLast4;

    private Long nidPhotoId;
    private Long selfiePhotoId;
    private Long certificatePhotoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus verificationStatus = VerificationStatus.APPLIED;

    @Column(length = 500)
    private String rejectionReason;

    private Instant appliedAt = Instant.now();
    private Instant verifiedAt;

    private String area; // e.g. Mirpur, Dhanmondi

    /** True for seeded demo rows, shown with a "Demo" badge. */
    private boolean demo;

    private double rating;
    private int ratingCount;
    private int completedJobs;
    private int redoCount;
    private int disputeLosses;
    private int evidenceCompleteJobs;
    private double trustScore = 5.0;

    /** BANK or BKASH. Where Bari360 pays this technician. Shown in full to admin only. */
    @Enumerated(EnumType.STRING)
    private PayoutMethod payoutMethod;

    private String payoutBankName;

    private String payoutAccount;

    public List<String> tradeList() {
        String source = (trades != null && !trades.isBlank()) ? trades : trade;
        if (source == null || source.isBlank()) return List.of();
        return Arrays.stream(source.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }

    public boolean offersTrade(String query) {
        if (query == null || query.isBlank()) return true;
        return tradeList().stream().anyMatch(t -> t.equalsIgnoreCase(query.trim()));
    }

    public String displayTrades() {
        List<String> list = tradeList();
        return list.isEmpty() ? "" : String.join(", ", list);
    }
}
