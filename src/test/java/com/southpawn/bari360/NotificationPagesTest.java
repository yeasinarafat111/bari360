package com.southpawn.bari360;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.notify.Notifier;
import com.southpawn.bari360.notify.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationPagesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired Notifier notifier;
    @Autowired NotificationRepository notifications;

    User user(String phone, Role role) {
        var u = new User();
        u.setPhone(phone);
        u.setRole(role);
        return users.save(u);
    }

    MockHttpSession session(User u) {
        var s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    @Test
    void anUnsubscribedTenantStillGetsTheNotificationInApp() throws Exception {
        var tenant = user("8801744444441", Role.TENANT); // no Applink subscription at all
        assertTrue(notifier.notify(tenant.getPhone(), "Your rent is due.", "/me"));
        mvc.perform(get("/notifications").session(session(tenant)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your rent is due.")))
                .andExpect(content().string(containsString("aria-label=\"Notifications, 1 unread\"")));
    }

    @Test
    void markingReadClearsTheBellAndNobodyCanReadAnotherUsersMessage() throws Exception {
        var a = user("8801744444442", Role.TENANT);
        var b = user("8801744444443", Role.TENANT);
        notifier.notify(a.getPhone(), "For A only", "/me");
        long id = notifications.findAll().stream().filter(n -> n.getUserId().equals(a.getId())).findFirst().orElseThrow().getId();

        mvc.perform(post("/notifications/" + id + "/read").session(session(b))).andExpect(status().is3xxRedirection());
        assertFalse(notifications.findById(id).orElseThrow().isReadFlag()); // b cannot touch a's message
        mvc.perform(get("/notifications").session(session(b)))
                .andExpect(content().string(not(containsString("For A only"))))
                .andExpect(content().string(containsString("Nothing new yet")));

        mvc.perform(post("/notifications/" + id + "/read").session(session(a))).andExpect(status().is3xxRedirection());
        assertTrue(notifications.findById(id).orElseThrow().isReadFlag());
        mvc.perform(get("/notifications").session(session(a)))
                .andExpect(content().string(not(containsString("1 unread"))));
    }

    @Test
    void markAllRead() throws Exception {
        var a = user("8801744444444", Role.TENANT);
        notifier.notify(a.getPhone(), "One", null);
        notifier.notify(a.getPhone(), "Two", null);
        mvc.perform(post("/notifications/read-all").session(session(a))).andExpect(status().is3xxRedirection());
        assertEquals(0, notifications.countByUserIdAndReadFlagFalse(a.getId()));
    }

    @Test
    void theFreeAlertsOfferIsHiddenWhileTheSecondAppIsNotConfigured() throws Exception {
        var t = user("8801744444445", Role.TENANT);
        mvc.perform(get("/notifications").session(session(t)))
                .andExpect(content().string(not(containsString("Get free SMS alerts"))));
        mvc.perform(post("/alerts/start").param("consent", "true").session(session(t))).andExpect(status().is3xxRedirection());
    }
}
