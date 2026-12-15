package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.auth.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Answers inbound SMS to short code 21213 with keyword "bari360". Commands are looked up by name in a map
 * built from every SmsCommand bean (open for new commands, closed for changes here). Replies go out through
 * SmsSender. Commands only read the sender's own data; an MO SMS is not authenticated beyond the phone number.
 * The text the person sent is never logged or echoed back.
 */
@Service
public class SmsCommandService {

    static final String KEYWORD = "bari360";
    private static final Logger log = LoggerFactory.getLogger(SmsCommandService.class);

    private final UserRepository users;
    private final Map<String, SmsCommand> commands;
    private final SmsCommand fallback;
    private final SmsSender sms;
    private final RecentRequests recent;
    private final String appUrl;

    public SmsCommandService(UserRepository users, List<SmsCommand> commands, SmsSender sms, RecentRequests recent,
                             @Value("${bari360.app-url:http://localhost:8080}") String appUrl) {
        this.users = users;
        this.commands = commands.stream().collect(Collectors.toMap(SmsCommand::name, Function.identity()));
        this.fallback = this.commands.get(HelpCommand.NAME);
        this.sms = sms;
        this.recent = recent;
        this.appUrl = appUrl;
    }

    /** Never throws: the callback must always be acknowledged, and a failed reply is only logged. */
    public void handle(SmsReceive mo) {
        try {
            String phone = phoneOf(mo.sourceAddress());
            if (phone == null || !recent.firstTime(mo.requestId())) return;
            SmsSender.quietly(sms, phone, replyFor(phone, mo.message()));
        } catch (RuntimeException e) {
            log.warn("sms command failed: {}", e.getClass().getSimpleName());
        }
    }

    private String replyFor(String phone, String message) {
        var sender = users.findByPhone(phone);
        if (sender.isEmpty()) return MessageTemplates.signUpPrompt(appUrl);
        return commands.getOrDefault(commandName(message), fallback).reply(sender.get());
    }

    /** "  BARI360   Code " -> "code"; the keyword is optional, case never matters. */
    static String commandName(String message) {
        if (message == null) return "";
        String[] words = message.trim().toLowerCase(Locale.ROOT).split("\\s+");
        int i = words.length > 0 && words[0].equals(KEYWORD) ? 1 : 0;
        return i < words.length ? words[i] : "";
    }

    private static String phoneOf(String sourceAddress) {
        if (sourceAddress == null) return null;
        String phone = sourceAddress.trim().replaceFirst("^tel:", "");
        return phone.matches("\\d{10,15}") ? phone : null;
    }
}
