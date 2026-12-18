package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsKind;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SubscriberIds;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.util.List;
import java.util.Optional;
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
        this.commands = commands.stream().flatMap(c -> c.names().stream().map(n -> Map.entry(n, c)))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        this.fallback = this.commands.get(HelpCommand.NAME);
        this.sms = sms;
        this.recent = recent;
        this.appUrl = appUrl;
    }

    /** Never throws: the callback must always be acknowledged, and a failed reply is only logged. */
    public void handle(SmsReceive mo) {
        try {
            String address = addressOf(mo.sourceAddress());
            if (address == null || !recent.firstTime(mo.requestId())) return;
            SmsSender.quietly(sms, address, replyFor(address, mo.message()), SmsKind.REPLY); // a reply to their own command
        } catch (RuntimeException e) {
            log.warn("sms command failed: {}", e.getClass().getSimpleName());
        }
    }

    /** The sender is found by subscriberId = sourceAddress (opaque when masking is on), never by phone number. */
    private String replyFor(String address, String message) {
        String name = commandName(message);
        String[] args = commandArgs(message);
        var sender = bySubscriberId(address);
        if (sender.isEmpty()) {
            var command = commands.get(name);
            if (command instanceof ParameterizedSmsCommand p && p.allowsUnregistered()) {
                return p.replyByPhone(address.replaceFirst("^tel:", ""), args);
            }
            if (command != null && command.openToUnknown()) return command.reply(unsaved(address));
            return MessageTemplates.signUpPrompt(appUrl);
        }
        SmsCommand chosen = commands.getOrDefault(name, fallback);
        if (chosen instanceof ParameterizedSmsCommand p) {
            return p.reply(sender.get(), args);
        }
        return chosen.reply(sender.get());
    }

    private Optional<User> bySubscriberId(String address) {
        for (String id : SubscriberIds.candidates(address)) {
            var found = users.findBySubscriberId(id);
            if (found.isEmpty()) found = users.findByAlertsSubscriberId(id);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    private static User unsaved(String address) {
        var u = new User();
        u.setSubscriberId(address);
        u.setRole(Role.TENANT); // never saved; only the phone matters
        return u;
    }

    /** "  BARI360   Code " -> "code"; the keyword is optional, case never matters. */
    static String commandName(String message) {
        if (message == null) return "";
        String[] words = message.trim().toLowerCase(Locale.ROOT).split("\\s+");
        int i = words.length > 0 && words[0].equals(KEYWORD) ? 1 : 0;
        return i < words.length ? words[i] : "";
    }

    /** Words after the command name, preserving order. */
    static String[] commandArgs(String message) {
        if (message == null) return new String[0];
        String trimmed = message.trim();
        if (trimmed.isEmpty()) return new String[0];
        String[] words = trimmed.split("\\s+");
        int cmdIdx = words.length > 0 && words[0].equalsIgnoreCase(KEYWORD) ? 1 : 0;
        int start = cmdIdx + 1;
        if (start >= words.length) return new String[0];
        String[] args = new String[words.length - start];
        System.arraycopy(words, start, args, 0, args.length);
        return args;
    }

    /** The address exactly as Applink gave it (a plain "tel:8801..." or a masked "tel:<base64>:operator"). */
    private static String addressOf(String sourceAddress) {
        return SubscriberIds.valid(sourceAddress) ? sourceAddress.trim() : null;
    }
}
