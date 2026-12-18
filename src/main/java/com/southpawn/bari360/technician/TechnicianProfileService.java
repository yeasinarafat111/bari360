package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.SignInService;
import com.southpawn.bari360.payment.Dates;
import com.southpawn.bari360.payment.Masking;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A technician's own payout details (write once, shown masked) plus their strikes and training. */
@Service
@Transactional
public class TechnicianProfileService {

    public enum Outcome { SAVED, NOT_FOUND, BAD_INPUT }

    public record TrainingView(String topic, String date, String notes) {}

    public record ProfileView(String trade, int strikes, boolean payoutSet, String method, String bankName,
                              String maskedAccount, List<TrainingView> training) {}

    private final TechnicianRepository technicians;
    private final TrainingRecordRepository training;

    public TechnicianProfileService(TechnicianRepository technicians, TrainingRecordRepository training) {
        this.technicians = technicians;
        this.training = training;
    }

    @Transactional(readOnly = true)
    public Optional<ProfileView> view(Long userId) {
        return technicians.findByUserId(userId).map(t -> {
            boolean set = t.getPayoutMethod() != null && t.getPayoutAccount() != null;
            return new ProfileView(t.getTrade(), t.getDisputeLosses(), set, set ? t.getPayoutMethod().label() : "",
                    t.getPayoutBankName(), set ? Masking.mask(t.getPayoutAccount()) : "",
                    training.findByTechnicianIdOrderByTrainingDateDesc(t.getId()).stream()
                            .map(r -> new TrainingView(r.getTopic(), r.getTrainingDate().toString(), r.getNotes())).toList());
        });
    }

    /** BANK needs a bank name and an account number (6-20 digits); BKASH needs a mobile number. */
    public Outcome savePayout(Long userId, PayoutMethod method, String bankName, String account) {
        Technician t = technicians.findByUserId(userId).orElse(null);
        if (t == null) return Outcome.NOT_FOUND;
        if (method == null || account == null) return Outcome.BAD_INPUT;
        String number = account.replaceAll("[\\s-]", "");
        if (method == PayoutMethod.BKASH) {
            String phone = SignInService.normalize(number);
            if (phone == null) return Outcome.BAD_INPUT;
            t.setPayoutBankName(null);
            t.setPayoutAccount(phone);
        } else {
            String bank = bankName == null ? "" : bankName.trim();
            if (bank.isEmpty() || bank.length() > 60 || !number.matches("\\d{6,20}")) return Outcome.BAD_INPUT;
            t.setPayoutBankName(bank);
            t.setPayoutAccount(number);
        }
        t.setPayoutMethod(method);
        technicians.save(t);
        return Outcome.SAVED;
    }
}
