package com.southpawn.bari360.payment;

import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.Job;
import com.southpawn.bari360.technician.JobRepository;
import com.southpawn.bari360.technician.LandlordApproval;
import com.southpawn.bari360.technician.Technician;
import com.southpawn.bari360.technician.TechnicianRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Looks up who is who for a job. Read only. */
@Component
@Transactional(readOnly = true)
public class PartyDirectory {

    private final JobRepository jobs;
    private final TechnicianRepository technicians;
    private final UserRepository users;

    public PartyDirectory(JobRepository jobs, TechnicianRepository technicians, UserRepository users) {
        this.jobs = jobs;
        this.technicians = technicians;
        this.users = users;
    }

    public Optional<JobParties> forJob(Long jobId) {
        return jobs.findById(jobId).flatMap(this::forJob);
    }

    /** For a payment, the technician is the current payee (it changes on a redo), not the job's technician. */
    public Optional<JobParties> forPayment(Payment p) {
        return jobs.findById(p.getJobId()).flatMap(j -> build(j, p.getTechnicianId(), p.getPayerId()));
    }

    public Optional<JobParties> forJob(Job j) {
        return build(j, j.getTechnicianId(), payerOf(j));
    }

    /** Who pays: the landlord when they agreed to pay for a tenant's repair, otherwise whoever booked the job. */
    public static Long payerOf(Job j) {
        return j.getLandlordApproval() == LandlordApproval.LANDLORD_PAYS && j.getLandlordId() != null
                ? j.getLandlordId() : j.getRequesterId();
    }

    private Optional<JobParties> build(Job j, Long technicianId, Long payerId) {
        Technician t = technicianId == null ? null : technicians.findById(technicianId).orElse(null);
        if (t == null) return Optional.empty();
        User customer = users.findById(payerId).orElse(null);
        User tech = users.findById(t.getUserId()).orElse(null);
        return Optional.of(new JobParties(j.getId(), payerId,
                customer != null ? customer.getName() : null, customer != null ? customer.getPhone() : null,
                t.getId(), t.getUserId(), tech != null ? tech.getName() : null, tech != null ? tech.getPhone() : null,
                t.getTrade()));
    }
}
