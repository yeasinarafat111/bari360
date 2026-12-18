package com.southpawn.bari360.sms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsKind;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SmsCommandServiceTest {

    static final String PHONE = "8801712345678";
    /** Applink masks numbers: the sender is an opaque address and is matched on it, never on the phone. */
    static final String ADDRESS = "tel:Zm9vYmFy+/=:banglalink";

    UserRepository users = mock(UserRepository.class);
    SmsSender sms = mock(SmsSender.class);
    SmsCommand code = command("code", "CODE-REPLY");
    SmsCommand rent = command("rent", "RENT-REPLY");
    SmsCommand help = command("help", "HELP-REPLY");
    SmsCommandService service = new SmsCommandService(users, List.of(code, rent, help), sms, new RecentRequests(),
            "https://bari360.example");

    static SmsCommand command(String name, String reply) {
        SmsCommand c = mock(SmsCommand.class);
        when(c.name()).thenReturn(name);
        when(c.names()).thenReturn(List.of(name));
        when(c.reply(org.mockito.ArgumentMatchers.any())).thenReturn(reply);
        return c;
    }

    User known() {
        var u = new User();
        u.setId(1L);
        u.setPhone(PHONE);
        u.setSubscriberId(ADDRESS);
        u.setRole(Role.LANDLORD);
        when(users.findBySubscriberId(ADDRESS)).thenReturn(Optional.of(u));
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);
        return u;
    }

    SmsReceive mo(String text, String requestId) {
        return new SmsReceive("APP_TEST", ADDRESS, text, requestId);
    }

    @Test
    void commandsRunByNameIgnoringCaseSpacesAndAnOptionalKeyword() {
        known();
        service.handle(mo("bari360 code", "1"));
        service.handle(mo("  BARI360    Rent  ", "2"));
        service.handle(mo("Code", "3"));
        verify(sms, times(2)).send(ADDRESS, "CODE-REPLY", SmsKind.REPLY);
        verify(sms).send(ADDRESS, "RENT-REPLY", SmsKind.REPLY);
    }

    @Test
    void helpAndAnythingElseGetTheHelpReply() {
        known();
        service.handle(mo("bari360 help", "1"));
        service.handle(mo("bari360", "2"));
        service.handle(mo("what is my balance", "3"));
        service.handle(mo(null, "4"));
        verify(sms, times(4)).send(ADDRESS, "HELP-REPLY", SmsKind.REPLY);
    }

    @Test
    void anUnknownSenderIsToldToSignUpAndGetsNoData() {
        when(users.findBySubscriberId(ADDRESS)).thenReturn(Optional.empty());
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);
        service.handle(mo("bari360 code", "1"));
        verify(sms).send(ADDRESS, "Sign up at https://bari360.example to use Bari360.", SmsKind.REPLY);
        verify(code, never()).reply(org.mockito.ArgumentMatchers.any());
        verify(rent, never()).reply(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void aReplayedRequestIsAnsweredOnce() {
        known();
        service.handle(mo("bari360 code", "same"));
        service.handle(mo("bari360 code", "same"));
        verify(sms, times(1)).send(anyString(), anyString(), any());
    }

    @Test
    void aMissingOrBadSenderIsIgnored() {
        service.handle(new SmsReceive("APP_TEST", null, "bari360 code", "1"));
        service.handle(new SmsReceive("APP_TEST", "<bad address>", "bari360 code", "2"));
        verifyNoInteractions(sms, users);
    }

    @Test
    void neverEchoesWhatThePersonSent() {
        known();
        service.handle(mo("bari360 <script>alert(1)</script>", "1"));
        verify(sms).send(ADDRESS, "HELP-REPLY", SmsKind.REPLY);
    }

    @Test
    void aFailingSmsOrCommandNeverEscapes() {
        known();
        when(sms.send(anyString(), anyString(), any())).thenThrow(new IllegalStateException("boom"));
        service.handle(mo("bari360 code", "1"));
        when(code.reply(org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("boom"));
        service.handle(mo("bari360 code", "2"));
    }

    @Test
    void commandNameParsing() {
        assertEquals("code", SmsCommandService.commandName("bari360 code"));
        assertEquals("code", SmsCommandService.commandName("CODE"));
        assertEquals("", SmsCommandService.commandName("bari360"));
        assertEquals("", SmsCommandService.commandName("   "));
        assertEquals("rent", SmsCommandService.commandName("bari360 rent please"));
    }

    @Test
    void helpTextListsEveryCommand() {
        String text = MessageTemplates.helpText();
        for (String c : new String[]{"bari360 code", "bari360 rent", "bari360 help"}) assertEquals(true, text.contains(c));
    }

    @Test
    void stopAndStartWorkForANumberThatNeverSignedUp() {
        var stop = mock(SmsCommand.class);
        when(stop.name()).thenReturn("stop");
        when(stop.names()).thenReturn(List.of("stop", "off"));
        when(stop.openToUnknown()).thenReturn(true);
        when(stop.reply(org.mockito.ArgumentMatchers.any())).thenReturn("STOPPED");
        var svc = new SmsCommandService(users, List.of(stop, help), sms, new RecentRequests(), "https://bari360.example");
        when(users.findBySubscriberId(ADDRESS)).thenReturn(Optional.empty());
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);

        svc.handle(mo("bari360 stop", "1"));
        svc.handle(mo("OFF", "2"));
        verify(sms, times(2)).send(ADDRESS, "STOPPED", SmsKind.REPLY);
        var sender = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(stop, times(2)).reply(sender.capture());
        assertEquals(ADDRESS, sender.getValue().getSubscriberId());

        svc.handle(mo("bari360 help", "3")); // everything else still gets the sign-up prompt
        verify(sms).send(ADDRESS, "Sign up at https://bari360.example to use Bari360.", SmsKind.REPLY);
    }
}
