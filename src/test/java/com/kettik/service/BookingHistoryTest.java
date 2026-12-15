package com.kettik.service;

import com.kettik.entity.Staff;
import com.kettik.entity.StaffRole;
import com.kettik.repository.BookingEventRepository;
import com.kettik.repository.StaffRepository;
import com.kettik.security.CustomerAuthentication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

/** Кто записывается в историю брони: сотрудник по имени, клиент или «Система». */
@ExtendWith(MockitoExtension.class)
class BookingHistoryTest {

    @Mock private BookingEventRepository eventRepository;
    @Mock private StaffRepository staffRepository;
    private BookingHistory history;

    @BeforeEach
    void setUp() {
        history = new BookingHistory(eventRepository, staffRepository,
                Clock.fixed(Instant.parse("2026-12-15T04:00:00Z"), ZoneOffset.UTC));
        lenient().when(staffRepository.findByEmail("aigerim@gmail.com"))
                .thenReturn(Optional.of(new Staff("Айгерим", "aigerim@gmail.com", "hash", StaffRole.MANAGER)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(String login) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                login, null, List.of(new SimpleGrantedAuthority("ROLE_MANAGER"))));
    }

    @Test
    void staffMember_isShownByName() {
        signIn("Aigerim@gmail.com");
        assertThat(history.currentActor()).isEqualTo("Айгерим");
    }

    @Test
    void builtInLogin_isShownAsLogin() {
        signIn("admin");
        assertThat(history.currentActor()).isEqualTo("admin");
    }

    @Test
    void customer_isShownAsClient() {
        SecurityContextHolder.getContext().setAuthentication(new CustomerAuthentication(7L));
        assertThat(history.currentActor()).isEqualTo("Клиент");
    }

    @Test
    void scheduledJob_isShownAsSystem() {
        assertThat(history.currentActor()).isEqualTo("Система");
    }
}
