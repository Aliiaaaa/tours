package com.kettik.service;

import com.kettik.dto.AccountResponse;
import com.kettik.dto.UpdateAccountRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.Customer;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.CustomerRepository;
import com.kettik.repository.TourRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Аккаунты клиентов: вход через Telegram, Google или по почте с паролем, профиль, избранное, «мои брони».
 *
 * Главное правило: брони привязаны к номеру телефона. Когда номер подтверждён через Telegram,
 * все брони на этот номер, сделанные раньше без аккаунта, переходят в аккаунт — история не теряется.
 */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BookingRepository bookingRepository;
    private final TourRepository tourRepository;
    /** Тот же шифровальщик паролей, что у сотрудников (BCrypt). В unit-тестах – свой. */
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public CustomerService(CustomerRepository customerRepository, BookingRepository bookingRepository,
                           TourRepository tourRepository) {
        this.customerRepository = customerRepository;
        this.bookingRepository = bookingRepository;
        this.tourRepository = tourRepository;
    }

    @Autowired(required = false)
    public void setPasswordEncoder(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Регистрация по почте. ФИО и номер WhatsApp обязательны – по ним менеджер оформляет бронь.
     * Номер не подтверждён (его никто не проверял), поэтому старые брони на этот номер в аккаунт не переходят.
     */
    @Transactional
    public Customer register(String fullName, String rawPhone, String rawEmail, String password) {
        String name = blankToNull(fullName);
        if (name == null || name.split("\\s+").length < 2) {
            throw new IllegalArgumentException("Укажите ФИО: хотя бы фамилию и имя");
        }
        String phone = PhoneNumbers.normalize(rawPhone);
        if (phone == null || phone.length() < 10) {
            throw new IllegalArgumentException("Укажите номер WhatsApp полностью");
        }
        String email = normalizeEmail(rawEmail);
        if (customerRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new BookingException("Эта почта уже зарегистрирована – войдите");
        }
        if (customerRepository.findByPhone(phone).isPresent()) {
            throw new BookingException("Этот номер уже привязан к другому аккаунту – войдите в него");
        }
        Customer customer = new Customer(name);
        customer.setEmailLogin(email, passwordEncoder.encode(password));
        customer.setUnverifiedPhone(phone);
        return customerRepository.save(customer);
    }

    /** Вход по почте и паролю. Неверно – одна и та же ошибка, чтобы не подсказывать, есть ли такая почта. */
    public Customer loginWithPassword(String rawEmail, String password) {
        String email = rawEmail == null ? "" : rawEmail.trim();
        return customerRepository.findByEmailIgnoreCase(email)
                .filter(c -> c.getPasswordHash() != null && passwordEncoder.matches(password, c.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Неверная почта или пароль"));
    }

    static String normalizeEmail(String raw) {
        String email = raw == null ? "" : raw.trim().toLowerCase();
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Проверьте почту");
        }
        return email;
    }

    /** Данные, которые прислал Telegram после «Поделиться номером». */
    public record TelegramContact(long chatId, String phone, String firstName, String username) {
    }

    /** Вход через Telegram: находим аккаунт по чату или по номеру, иначе создаём новый. */
    @Transactional
    public Customer loginWithTelegram(TelegramContact contact) {
        String phone = requirePhone(contact.phone());
        Customer customer = customerRepository.findByTelegramChatId(contact.chatId())
                .or(() -> customerRepository.findByPhone(phone))
                .orElseGet(() -> new Customer(blankToNull(contact.firstName())));
        if (customer.getId() != null) {
            ensurePhoneFree(customer.getId(), phone); // в Telegram сменили номер на номер другого аккаунта
        }
        applyTelegram(customer, contact, phone);
        return customer;
    }

    /**
     * Привязать Telegram к уже открытому аккаунту (например, вошли через Google).
     * Если этот Telegram уже у другого аккаунта (человек раньше входил через Telegram) — объединяем аккаунты:
     * он вошёл в один и подтвердил второй в боте, значит, оба его.
     */
    @Transactional
    public Customer linkTelegram(Long customerId, TelegramContact contact) {
        Customer customer = find(customerId);
        String phone = requirePhone(contact.phone());
        customerRepository.findByTelegramChatId(contact.chatId())
                .filter(other -> !other.getId().equals(customerId))
                .ifPresent(other -> mergeInto(customer, other));
        customerRepository.findByPhone(phone)
                .filter(other -> !other.getId().equals(customerId))
                .ifPresent(other -> {
                    if (other.isPhoneVerified()) {
                        // Номер подтверждён Telegram и сейчас снова подтверждён — это тот же человек
                        mergeInto(customer, other);
                    } else {
                        // Номер кто-то просто вписал в свой профиль. Хозяин номера — тот, кто подтвердил его в Telegram,
                        // поэтому номер у того аккаунта убираем, но сам аккаунт и его брони не трогаем.
                        other.forgetUnverifiedPhone();
                        customerRepository.saveAndFlush(other);
                    }
                });
        applyTelegram(customer, contact, phone);
        return customer;
    }

    /** Вход через Google: по постоянному id Google, потом по почте, иначе новый аккаунт. */
    @Transactional
    public Customer loginWithGoogle(String sub, String email, String name) {
        Optional<Customer> bySub = customerRepository.findByGoogleSub(sub);
        Customer customer = bySub
                .or(() -> email == null ? Optional.empty() : customerRepository.findByEmailIgnoreCase(email))
                .orElseGet(() -> new Customer(blankToNull(name)));
        if (bySub.isEmpty() && customer.getId() != null) {
            // Нашли аккаунт только по почте: пароль к нему мог задать кто угодно, знавший адрес.
            // Google подтвердил хозяина почты – чужой пароль убираем
            customer.clearPassword();
        }
        customer.linkGoogle(sub, email);
        if (customer.getName() == null) customer.setName(blankToNull(name));
        return customerRepository.save(customer);
    }

    /**
     * Привязать Google к уже открытому аккаунту (например, вошли через Telegram).
     * Если этот Google (или его подтверждённая почта) уже у другого аккаунта — объединяем: Google подтвердил, что он ваш.
     */
    @Transactional
    public Customer linkGoogle(Long customerId, String sub, String email) {
        Customer customer = find(customerId);
        customerRepository.findByGoogleSub(sub)
                .filter(other -> !other.getId().equals(customerId))
                .ifPresent(other -> mergeInto(customer, other));
        if (email != null) {
            customerRepository.findByEmailIgnoreCase(email)
                    .filter(other -> !other.getId().equals(customerId))
                    .ifPresent(other -> mergeInto(customer, other));
        }
        customer.linkGoogle(sub, email);
        return customer;
    }

    /**
     * Перенести всё из аккаунта source в target и удалить source: брони, избранное, способы входа, телефон.
     * Сначала удаляем source и сразу сохраняем это в базе — иначе база не даст записать тот же Telegram или Google
     * второму аккаунту (у этих полей уникальные значения).
     */
    void mergeInto(Customer target, Customer source) {
        for (Booking booking : bookingRepository.findByCustomerIdOrderByCreatedAtDesc(source.getId())) {
            booking.attachTo(target);
        }
        bookingRepository.flush();

        Long chatId = source.getTelegramChatId();
        String telegramUsername = source.getTelegramUsername();
        String googleSub = source.getGoogleSub();
        String email = source.getEmail();
        String phone = source.getPhone();
        boolean phoneVerified = source.isPhoneVerified();
        Set<Long> favorites = new LinkedHashSet<>(target.getFavorites());
        favorites.addAll(source.getFavorites());
        if (target.getName() == null) target.setName(source.getName());

        customerRepository.delete(source);
        customerRepository.flush();

        if (target.getTelegramChatId() == null && chatId != null) target.linkTelegram(chatId, telegramUsername);
        if (target.getGoogleSub() == null && googleSub != null) target.linkGoogle(googleSub, email);
        if (phone != null) {
            if (phoneVerified && !target.isPhoneVerified()) target.setVerifiedPhone(phone);
            else if (target.getPhone() == null) target.setUnverifiedPhone(phone);
        }
        target.replaceFavorites(favorites);
    }

    public AccountResponse account(Long customerId) {
        return toResponse(find(customerId));
    }

    @Transactional
    public AccountResponse update(Long customerId, UpdateAccountRequest request) {
        Customer customer = find(customerId);
        if (request.name() != null) {
            customer.setName(blankToNull(request.name()));
        }
        if (request.phone() != null && !request.phone().isBlank()) {
            String phone = PhoneNumbers.normalize(request.phone());
            if (customer.isPhoneVerified() && !phone.equals(customer.getPhone())) {
                throw new BookingException("Номер подтверждён через Telegram — его нельзя поменять вручную");
            }
            ensurePhoneFree(customerId, phone);
            customer.setUnverifiedPhone(phone);
        }
        if (request.notificationsEnabled() != null) {
            customer.setNotificationsEnabled(request.notificationsEnabled());
        }
        return toResponse(customer);
    }

    /** При покупке человек вводит телефон. Если в профиле телефона ещё нет — запоминаем его. */
    @Transactional
    public void rememberPhoneFromBooking(Customer customer, String rawPhone) {
        String phone = PhoneNumbers.normalize(rawPhone);
        if (phone == null || customer.getPhone() != null) return;
        if (customerRepository.findByPhone(phone).isPresent()) return; // номер чужого аккаунта — не трогаем
        customer.setUnverifiedPhone(phone);
    }

    /** Объединить избранное из браузера с избранным в аккаунте (при входе). Несуществующие туры отбрасываем. */
    @Transactional
    public List<Long> mergeFavorites(Long customerId, List<Long> fromBrowser) {
        Customer customer = find(customerId);
        Set<Long> merged = new LinkedHashSet<>(customer.getFavorites());
        if (fromBrowser != null) merged.addAll(fromBrowser);
        customer.replaceFavorites(existingTours(merged));
        return new ArrayList<>(customer.getFavorites());
    }

    @Transactional
    public List<Long> replaceFavorites(Long customerId, List<Long> tourIds) {
        Customer customer = find(customerId);
        customer.replaceFavorites(existingTours(tourIds == null ? Set.of() : new LinkedHashSet<>(tourIds)));
        return new ArrayList<>(customer.getFavorites());
    }

    public Customer find(Long customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Аккаунт не найден"));
    }

    // ---------- Вспомогательное ----------

    private void applyTelegram(Customer customer, TelegramContact contact, String phone) {
        customer.linkTelegram(contact.chatId(), blankToNull(contact.username()));
        customer.setVerifiedPhone(phone);
        if (customer.getName() == null) customer.setName(blankToNull(contact.firstName()));
        customerRepository.save(customer);
        attachGuestBookings(customer);
    }

    /**
     * Брони без аккаунта с тем же номером переходят в аккаунт. Только для подтверждённого номера —
     * иначе можно было бы вписать чужой номер в профиль и увидеть чужие брони.
     * Телефон в брони записан как ввёл человек, поэтому сравниваем по цифрам.
     */
    void attachGuestBookings(Customer customer) {
        if (!customer.isPhoneVerified() || customer.getPhone() == null) return;
        for (Booking booking : bookingRepository.findByCustomerIsNull()) {
            if (PhoneNumbers.same(booking.getPhone(), customer.getPhone())) {
                booking.attachTo(customer);
            }
        }
    }

    private void ensurePhoneFree(Long customerId, String phone) {
        customerRepository.findByPhone(phone)
                .filter(other -> !other.getId().equals(customerId))
                .ifPresent(other -> {
                    throw new BookingException("Этот номер уже привязан к другому аккаунту");
                });
    }

    private Set<Long> existingTours(Set<Long> ids) {
        Set<Long> result = new LinkedHashSet<>();
        ids.stream().filter(id -> id != null && tourRepository.existsById(id)).forEach(result::add);
        return result;
    }

    private static String requirePhone(String raw) {
        String phone = PhoneNumbers.normalize(raw);
        if (phone == null) throw new IllegalArgumentException("Telegram не прислал номер телефона");
        return phone;
    }

    static AccountResponse toResponse(Customer c) {
        return new AccountResponse(c.getId(), c.getName(), c.getPhone(), c.isPhoneVerified(), c.getEmail(),
                c.getTelegramChatId() != null, c.getTelegramUsername(), c.getGoogleSub() != null,
                c.isNotificationsEnabled(), new ArrayList<>(c.getFavorites()),
                c.getPasswordHash() != null, c.isProfileComplete());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
