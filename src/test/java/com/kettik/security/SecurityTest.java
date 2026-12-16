package com.kettik.security;

import com.kettik.config.AppConfig;
import com.kettik.controller.AdminController;
import com.kettik.controller.AuthController;
import com.kettik.controller.BookingController;
import com.kettik.controller.CertificateController;
import com.kettik.controller.ManagerController;
import com.kettik.controller.TourController;
import com.kettik.dto.BookingResponse;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Country;
import com.kettik.entity.PaymentPlan;
import com.kettik.entity.TripStatus;
import com.kettik.service.AdminTourService;
import com.kettik.service.TripReminderService;
import com.kettik.service.BookingService;
import com.kettik.service.CertificateService;
import com.kettik.service.TourService;
import com.kettik.service.TripService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Проверяем, что защита действительно работает: поднимаем только веб-слой
 * (контроллеры + Spring Security), сервисы подменяем — база не нужна.
 */
@WebMvcTest(controllers = {ManagerController.class, TourController.class, BookingController.class, AuthController.class,
        AdminController.class, CertificateController.class})
@Import({SecurityConfig.class, AppConfig.class, LoginAttemptLimiter.class})
@TestPropertySource(properties = {"kettik.manager.username=manager", "kettik.manager.password=secret-pass",
        "kettik.admin.username=admin", "kettik.admin.password=admin-pass"})
class SecurityTest {

    private static final String LOGIN_JSON = "{\"username\":\"manager\",\"password\":\"secret-pass\"}";
    private static final String WRONG_JSON = "{\"username\":\"manager\",\"password\":\"wrong\"}";
    private static final String UPDATE_JSON = "{\"status\":\"CONFIRMED\",\"managerNote\":\"Созвонились\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BookingService bookingService;
    @MockitoBean
    private TourService tourService;
    @MockitoBean
    private TripService tripService;
    @MockitoBean
    private AdminTourService adminTourService;
    @MockitoBean
    private TripReminderService tripReminderService;
    @MockitoBean
    private CertificateService certificateService;

    private static BookingResponse booking(BookingStatus status) {
        return new BookingResponse(1L, 1L, "Ала-Арча", LocalDate.of(2027, 3, 6), "Алия", "+996 555 123 456",
                2, 1100, 2200, status, null, Instant.parse("2027-03-01T10:00:00Z"),
                TripStatus.CONFIRMED, null, null, false,
                0, PaymentPlan.FULL, 2200, null, false, false, false, null, null,
                1L, Country.KG, 1, 15, 2, 1, true);
    }

    // ---------- Предпросмотр тура – только для админа ----------

    @Test
    void preview_forClient_isForbidden() throws Exception {
        mvc.perform(get("/api/admin/tours/1/preview").with(user("manager").roles("MANAGER")))
                .andExpect(status().isForbidden());
    }

    // ---------- Кабинет менеджера закрыт ----------

    @Test
    void managerApi_withoutLogin_returns401() throws Exception {
        mvc.perform(get("/api/manager/bookings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Войдите в кабинет менеджера"));
    }

    @Test
    void managerApi_asManager_returns200() throws Exception {
        when(bookingService.list(null)).thenReturn(List.of(booking(BookingStatus.NEW)));

        mvc.perform(get("/api/manager/bookings").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerName").value("Алия"));
    }

    @Test
    void managerApi_withoutManagerRole_returns403() throws Exception {
        mvc.perform(get("/api/manager/bookings").with(user("client").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerChange_withoutCsrfToken_returns403() throws Exception {
        mvc.perform(patch("/api/manager/bookings/1").with(user("manager").roles("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerChange_withCsrfToken_returns200() throws Exception {
        when(bookingService.update(eq(1L), any(UpdateBookingRequest.class))).thenReturn(booking(BookingStatus.CONFIRMED));

        mvc.perform(patch("/api/manager/bookings/1").with(user("manager").roles("MANAGER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void cancelTrip_withoutLogin_returns401() throws Exception {
        mvc.perform(post("/api/manager/trips/5/cancel").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"WEATHER\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cancelTrip_asManager_isForbidden_onlyAdminCancels() throws Exception {
        mvc.perform(post("/api/manager/trips/5/cancel").with(user("manager").roles("MANAGER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"LOW_DEMAND\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cancelTrip_asAdmin_isAllowed() throws Exception {
        mvc.perform(post("/api/manager/trips/5/cancel").with(user("admin").roles("ADMIN", "MANAGER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"LOW_DEMAND\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void changePassword_withoutLogin_returns401() throws Exception {
        mvc.perform(post("/api/auth/password").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"a\",\"newPassword\":\"bbbbbbbb\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staffList_asManager_isForbidden() throws Exception {
        mvc.perform(get("/api/admin/staff").with(user("manager").roles("MANAGER")))
                .andExpect(status().isForbidden());
    }

    // ---------- Админка туров — только для роли ADMIN ----------

    @Test
    void adminApi_asManager_returns403() throws Exception {
        mvc.perform(get("/api/admin/tours").with(user("manager").roles("MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminApi_asAdmin_returns200() throws Exception {
        when(adminTourService.list()).thenReturn(List.of());

        mvc.perform(get("/api/admin/tours").with(user("admin").roles("ADMIN", "MANAGER")))
                .andExpect(status().isOk());
    }

    @Test
    void adminLogin_hasAdminAndManagerRoles() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.containsInAnyOrder("ROLE_ADMIN", "ROLE_MANAGER")));
    }

    // ---------- Сайт для клиентов открыт ----------

    @Test
    void publicCatalog_isOpenWithoutLogin() throws Exception {
        when(tourService.search(null, null)).thenReturn(List.of());

        mvc.perform(get("/api/tours")).andExpect(status().isOk());
    }

    @Test
    void publicBooking_withoutCsrfToken_isRejected() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripDateId\":1,\"customerName\":\"Алия\",\"phone\":\"+996555123456\",\"people\":1}"))
                .andExpect(status().isForbidden());
    }

    // ---------- Покупка только после входа клиента ----------

    private static final String BOOKING_JSON = "{\"tripDateId\":1,\"customerName\":\"Алия\",\"phone\":\"+996555123456\",\"people\":1}";

    @Test
    void booking_withoutCustomerLogin_returns401() throws Exception {
        mvc.perform(post("/api/bookings").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BOOKING_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Войдите через Telegram или Google, чтобы продолжить"));
    }

    @Test
    void booking_asCustomer_isCreatedForThisAccount() throws Exception {
        when(bookingService.create(any(), eq(5L))).thenReturn(booking(BookingStatus.NEW));

        mvc.perform(post("/api/bookings").with(authentication(new CustomerAuthentication(5L))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BOOKING_JSON))
                .andExpect(status().isCreated());
    }

    @Test
    void customer_cannotOpenManagerApi() throws Exception {
        mvc.perform(get("/api/manager/bookings").with(authentication(new CustomerAuthentication(5L))))
                .andExpect(status().isForbidden());
    }

    @Test
    void manager_cannotBookAsCustomer() throws Exception {
        mvc.perform(post("/api/bookings").with(user("manager").roles("MANAGER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BOOKING_JSON))
                .andExpect(status().isForbidden());
    }

    // ---------- Вход и выход ----------

    @Test
    void login_thenManagerApiWorksWithSameSession() throws Exception {
        when(bookingService.list(null)).thenReturn(List.of());

        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("manager"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_MANAGER"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("manager"));
        mvc.perform(get("/api/manager/bookings").session(session))
                .andExpect(status().isOk());
    }

    @Test
    void login_wrongPassword_returns401() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(WRONG_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Неверный логин или пароль"));
    }

    @Test
    void login_isBlockedAfterFiveWrongPasswords() throws Exception {
        String json = "{\"username\":\"blocked-user\",\"password\":\"wrong\"}";
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void emailLogin_staff_opensCabinetSession() throws Exception {
        when(bookingService.list(null)).thenReturn(List.of());

        MvcResult login = mvc.perform(post("/api/auth/email-login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\" admin \",\"password\":\"admin-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("STAFF"))
                .andExpect(jsonPath("$.user.username").value("admin"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/manager/bookings").session(session)).andExpect(status().isOk());
    }

    @Test
    void emailLogin_unknownEmail_returns401() throws Exception {
        // В тестах веб-слоя клиентов нет – значит, не подошло никому
        mvc.perform(post("/api/auth/email-login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody@gmail.com\",\"password\":\"whatever1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Неверный логин или пароль"));
    }

    @Test
    void me_withoutLogin_returns401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_closesSession() throws Exception {
        MvcResult login = mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOGIN_JSON))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        // После выхода сессия уничтожена — с ней больше никуда не пустят
        assertThat(session.isInvalid()).isTrue();
    }

    // ---------- Подарочные сертификаты ----------

    private static final String CERTIFICATE_JSON =
            "{\"buyerName\":\"Алия\",\"buyerPhone\":\"+996 555 123 456\",\"recipientName\":\"Мама\","
                    + "\"kind\":\"AMOUNT\",\"amount\":5000}";

    @Test
    void certificateForm_withoutLogin_isAccepted() throws Exception {
        mvc.perform(post("/api/certificates").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CERTIFICATE_JSON))
                .andExpect(status().isCreated());
    }

    @Test
    void certificateForm_withoutRecipient_returns400() throws Exception {
        mvc.perform(post("/api/certificates").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buyerName\":\"Алия\",\"buyerPhone\":\"+996555123456\",\"kind\":\"AMOUNT\",\"amount\":5000}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void certificateRequests_onlyForManagers() throws Exception {
        mvc.perform(get("/api/manager/certificates")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/manager/certificates").with(user("client").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/manager/certificates").with(user("manager").roles("MANAGER"))).andExpect(status().isOk());
    }
}
