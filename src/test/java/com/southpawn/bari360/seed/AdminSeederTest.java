package com.southpawn.bari360.seed;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AdminSeederTest {

    @Test
    void seedsAdminWhenEnvPhoneSetAndMissing() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByPhone("8801711223344")).thenReturn(Optional.empty());

        new AdminSeeder(users, "01711223344").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertEquals("8801711223344", saved.getValue().getPhone());
        assertEquals(Role.ADMIN, saved.getValue().getRole());
        assertTrue(saved.getValue().isVerified());
    }

    @Test
    void skipsWhenAlreadyPresentOrBlank() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByPhone("8801711223344")).thenReturn(Optional.of(new User()));

        new AdminSeeder(users, "8801711223344").run(null);
        new AdminSeeder(users, "").run(null);
        verify(users, never()).save(any());
    }
}
