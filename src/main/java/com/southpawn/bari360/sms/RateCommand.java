package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.technician.JobWorkflowService;
import org.springframework.stereotype.Component;

/** Handles "bari360 rate <jobId> <1-5>" to rate a closed job by SMS. */
@Component
public class RateCommand implements ParameterizedSmsCommand {
    public static final String NAME = "rate";

    private final JobWorkflowService workflow;

    public RateCommand(JobWorkflowService workflow) {
        this.workflow = workflow;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String reply(User sender, String[] args) {
        if (args == null || args.length < 2) {
            return MessageTemplates.ratingInvalid();
        }
        try {
            long jobId = Long.parseLong(args[0].trim());
            int stars = Integer.parseInt(args[1].trim());
            workflow.rateJob(sender.getId(), jobId, stars, null);
            return MessageTemplates.ratingSaved(jobId, stars);
        } catch (RuntimeException e) {
            return MessageTemplates.ratingInvalid();
        }
    }
}
