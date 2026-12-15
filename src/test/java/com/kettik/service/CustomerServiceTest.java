package com.kettik.service;

import com.kettik.dto.UpdateAccountRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.Country;
import com.kettik.entity.Customer;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.CustomerRepository;
import com.kettik.repository.TourRepository;
import com.kettik.service.CustomerService.TelegramContact;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private TourRepository tourRepository;

    private CustomerService service;
    private TripDate date;

    @BeforeEach
    void setUp() {
        service = new CustomerService(customerRepository, bookingRepository, tourRepository);
        Tour tour = new Tour(new Organizer("Kettik", null, null), "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100,
                null, null, null, List.of());
        date = new TripDate(tour, LocalDate.of(2027, 3, 6), 18);
        lenient().when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            if (c.getId() == null) ReflectionTestUtils.setField(c, "id", 5L);
            return c;
        });
    }

    private static Customer customer(long id, String name) {
        Customer c = new Customer(name);
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    @Test
    void telegramLogin_newCustomer_getsVerifiedPhone_andOldBookingsByPhone() {
        when(customerRepository.findByTelegramChatId(111L)).thenReturn(Optional.empty());
        when(customerRepository.findByPhone("+996555123456")).thenReturn(Optional.empty());
        Booking mine = new Booking(date, "Алия", "+996 555 123 456", 2, 1100);   // записан с пробелами
        Booking other = new Booking(date, "Бакыт", "+996 700 000 000", 1, 1100);
        when(bookingRepository.findByCustomerIsNull()).thenReturn(List.of(mine, other));

        Customer c = service.loginWithTelegram(new TelegramContact(111L, "996555123456", "Алия", "aliya"));

        assertThat(c.getPhone()).isEqualTo("+996555123456");
        assertThat(c.isPhoneVerified()).isTrue();
        assertThat(c.getTelegramChatId()).isEqualTo(111L);
        assertThat(c.getName()).isEqualTo("Алия");
        assertThat(mine.getCustomer()).isSameAs(c);
        assertThat(other.getCustomer()).isNull();
    }

    @Test
    void telegramLogin_existingChat_reusesAccount() {
        Customer existing = customer(7L, "Алия");
        when(customerRepository.findByTelegramChatId(111L)).thenReturn(Optional.of(existing));
        when(customerRepository.findByPhone("+996555123456")).thenReturn(Optional.of(existing));

        Customer c = service.loginWithTelegram(new TelegramContact(111L, "+996 555 123 456", "Алия", null));

        assertThat(c).isSameAs(existing);
    }

    @Test
    void linkTelegram_fromGoogleAccount_mergesOldTelegramAccount() {
        Customer google = customer(7L, null);
        google.linkGoogle("g-123", "aliya@gmail.com");
        Customer telegram = customer(8L, "Алия");
        telegram.linkTelegram(111L, "aliya");
        telegram.setVerifiedPhone("+996555123456");
        telegram.replaceFavorites(new java.util.LinkedHashSet<>(List.of(3L)));
        Booking oldBooking = new Booking(date, "Алия", "+996555123456", 1, 1100);
        oldBooking.attachTo(telegram);
        when(customerRepository.findById(7L)).thenReturn(Optional.of(google));
        when(customerRepository.findByTelegramChatId(111L)).thenReturn(Optional.of(telegram));
        when(customerRepository.findByPhone("+996555123456")).thenReturn(Optional.empty()); // старый аккаунт уже удалён
        when(bookingRepository.findByCustomerIdOrderByCreatedAtDesc(8L)).thenReturn(List.of(oldBooking));

        Customer merged = service.linkTelegram(7L, new TelegramContact(111L, "996555123456", "Алия", "aliya"));

        assertThat(merged).isSameAs(google);
        assertThat(merged.getTelegramChatId()).isEqualTo(111L);
        assertThat(merged.getGoogleSub()).isEqualTo("g-123");
        assertThat(merged.getPhone()).isEqualTo("+996555123456");
        assertThat(merged.getName()).isEqualTo("Алия");
        assertThat(merged.getFavorites()).containsExactly(3L);
        assertThat(oldBooking.getCustomer()).isSameAs(google);
        verify(customerRepository).delete(telegram);
    }

    @Test
    void linkTelegram_phoneTypedByAnotherAccount_isRemovedThere_notMerged() {
        Customer me = customer(7L, "Алия");
        Customer stranger = customer(9L, "Ошибся номером");
        stranger.setUnverifiedPhone("+996555123456");
        when(customerRepository.findById(7L)).thenReturn(Optional.of(me));
        when(customerRepository.findByTelegramChatId(111L)).thenReturn(Optional.empty());
        when(customerRepository.findByPhone("+996555123456")).thenReturn(Optional.of(stranger));

        service.linkTelegram(7L, new TelegramContact(111L, "996555123456", "Алия", null));

        assertThat(stranger.getPhone()).isNull();
        assertThat(me.getPhone()).isEqualTo("+996555123456");
        verify(customerRepository, never()).delete(any());
    }

    @Test
    void linkGoogle_usedByAnotherAccount_mergesIt() {
        Customer telegram = customer(7L, "Алия");
        Customer google = customer(8L, "Aliya");
        google.linkGoogle("g-123", "aliya@gmail.com");
        when(customerRepository.findById(7L)).thenReturn(Optional.of(telegram));
        when(customerRepository.findByGoogleSub("g-123")).thenReturn(Optional.of(google));
        when(customerRepository.findByEmailIgnoreCase("aliya@gmail.com")).thenReturn(Optional.empty());

        Customer merged = service.linkGoogle(7L, "g-123", "aliya@gmail.com");

        assertThat(merged.getGoogleSub()).isEqualTo("g-123");
        assertThat(merged.getEmail()).isEqualTo("aliya@gmail.com");
        verify(customerRepository).delete(google);
    }

    @Test
    void googleLogin_findsByEmail_andLinksGoogle() {
        Customer existing = customer(7L, "Алия");
        when(customerRepository.findByGoogleSub("g-123")).thenReturn(Optional.empty());
        when(customerRepository.findByEmailIgnoreCase("aliya@gmail.com")).thenReturn(Optional.of(existing));

        Customer c = service.loginWithGoogle("g-123", "aliya@gmail.com", "Aliya T");

        assertThat(c).isSameAs(existing);
        assertThat(c.getGoogleSub()).isEqualTo("g-123");
        assertThat(c.getName()).isEqualTo("Алия"); // имя из профиля не перезаписываем
    }

    @Test
    void verifiedPhone_cannotBeChangedByHand() {
        Customer c = customer(7L, "Алия");
        c.setVerifiedPhone("+996555123456");
        when(customerRepository.findById(7L)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.update(7L, new UpdateAccountRequest(null, "+996 700 000 000", null)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void phoneFromBooking_isRemembered_onlyIfProfileHasNone() {
        Customer c = customer(7L, "Алия");
        when(customerRepository.findByPhone("+996555123456")).thenReturn(Optional.empty());

        service.rememberPhoneFromBooking(c, "+996 555 123 456");

        assertThat(c.getPhone()).isEqualTo("+996555123456");
        assertThat(c.isPhoneVerified()).isFalse();
    }

    @Test
    void favorites_mergeSkipsDeletedTours() {
        Customer c = customer(7L, "Алия");
        c.replaceFavorites(new java.util.LinkedHashSet<>(List.of(1L)));
        when(customerRepository.findById(7L)).thenReturn(Optional.of(c));
        when(tourRepository.existsById(1L)).thenReturn(true);
        when(tourRepository.existsById(2L)).thenReturn(true);
        when(tourRepository.existsById(99L)).thenReturn(false);

        assertThat(service.mergeFavorites(7L, List.of(2L, 99L))).containsExactly(1L, 2L);
    }

    // ---------- Регистрация и вход по почте ----------

    @Test
    void register_savesHashedPasswordAndUnverifiedPhone() {
        Customer c = service.register(" Садыкова Айгерим ", "+996 555 12 34 56", " Aigerim@Gmail.com ", "secret123");

        assertThat(c.getName()).isEqualTo("Садыкова Айгерим");
        assertThat(c.getEmail()).isEqualTo("aigerim@gmail.com");
        assertThat(c.getPhone()).isEqualTo("+996555123456");
        assertThat(c.isPhoneVerified()).isFalse();
        assertThat(c.getPasswordHash()).isNotEqualTo("secret123").startsWith("$2");
        assertThat(c.isProfileComplete()).isTrue();
    }

    @Test
    void register_requiresSurnameAndName() {
        assertThatThrownBy(() -> service.register("Айгерим", "+996555123456", "a@gmail.com", "secret123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ФИО");
    }

    @Test
    void register_takenEmail_isRejected() {
        when(customerRepository.findByEmailIgnoreCase("a@gmail.com")).thenReturn(Optional.of(customer(9, "Кто-то")));

        assertThatThrownBy(() -> service.register("Садыкова Айгерим", "+996555123456", "A@gmail.com", "secret123"))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("уже зарегистрирована");
    }

    @Test
    void loginWithPassword_checksPassword() {
        Customer c = service.register("Садыкова Айгерим", "+996555123456", "a@gmail.com", "secret123");
        when(customerRepository.findByEmailIgnoreCase("a@gmail.com")).thenReturn(Optional.of(c));

        assertThat(service.loginWithPassword(" a@gmail.com ", "secret123")).isSameAs(c);
        assertThatThrownBy(() -> service.loginWithPassword("a@gmail.com", "wrong-pass"))
                .isInstanceOf(org.springframework.security.authentication.BadCredentialsException.class);
    }

    @Test
    void googleLogin_foundByEmail_removesPasswordSetBySomeoneElse() {
        Customer c = service.register("Садыкова Айгерим", "+996555123456", "a@gmail.com", "secret123");
        when(customerRepository.findByGoogleSub("g-1")).thenReturn(Optional.empty());
        when(customerRepository.findByEmailIgnoreCase("a@gmail.com")).thenReturn(Optional.of(c));

        service.loginWithGoogle("g-1", "a@gmail.com", "Айгерим");

        assertThat(c.getPasswordHash()).isNull();
        assertThat(c.getGoogleSub()).isEqualTo("g-1");
    }

    @Test
    void profileComplete_needsSurnameNameAndPhone() {
        Customer c = customer(3, "Айгерим");
        assertThat(c.isProfileComplete()).isFalse();
        c.setName("Садыкова Айгерим");
        assertThat(c.isProfileComplete()).isFalse(); // нет телефона
        c.setUnverifiedPhone("+996555123456");
        assertThat(c.isProfileComplete()).isTrue();
    }
}
