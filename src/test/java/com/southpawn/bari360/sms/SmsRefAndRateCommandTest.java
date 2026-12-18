package com.southpawn.bari360.sms;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsKind;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.JobWorkflowService;
import com.southpawn.bari360.technician.TechnicianOnboardingService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SmsRefAndRateCommandTest {

    @Test
    void refCommandWorksForUnregisteredReferencePhone() {
        UserRepository users = mock(UserRepository.class);
        SmsSender sms = mock(SmsSender.class);
        TechnicianOnboardingService onboarding = mock(TechnicianOnboardingService.class);
        when(onboarding.confirmReference("8801711111111", "XY1234")).thenReturn(true);
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);

        RefCommand ref = new RefCommand(onboarding);
        SmsCommand help = new HelpCommand();
        SmsCommandService service = new SmsCommandService(users, List.of(ref, help), sms,
                new RecentRequests(), "https://bari360.example");

        service.handle(new SmsReceive("APP", "tel:8801711111111", "bari360 ref xy1234 yes", "r1"));
        verify(onboarding).confirmReference("8801711111111", "XY1234");
        verify(sms).send(eq("tel:8801711111111"), contains("confirmed"), eq(SmsKind.REPLY));
    }

    @Test
    void rateCommandSavesRatingForClosedJob() {
        UserRepository users = mock(UserRepository.class);
        SmsSender sms = mock(SmsSender.class);
        JobWorkflowService workflow = mock(JobWorkflowService.class);

        User customer = new User();
        customer.setId(42L);
        customer.setPhone("8801722222222");
        customer.setSubscriberId("tel:8801722222222");
        customer.setRole(Role.LANDLORD);
        when(users.findBySubscriberId("tel:8801722222222")).thenReturn(Optional.of(customer));
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);

        RateCommand rate = new RateCommand(workflow);
        SmsCommandService service = new SmsCommandService(users, List.of(rate, new HelpCommand()), sms,
                new RecentRequests(), "https://bari360.example");

        service.handle(new SmsReceive("APP", "tel:8801722222222", "bari360 rate 7 5", "r2"));
        verify(workflow).rateJob(42L, 7L, 5, null);
        verify(sms).send(eq("tel:8801722222222"), contains("5/5"), eq(SmsKind.REPLY));
    }
}
