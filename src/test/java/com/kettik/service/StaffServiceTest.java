package com.kettik.service;

import com.kettik.dto.CreateStaffRequest;
import com.kettik.dto.StaffResponse;
import com.kettik.dto.UpdateStaffRequest;
import com.kettik.entity.Staff;
import com.kettik.entity.StaffRole;
import com.kettik.exception.BookingException;
import com.kettik.repository.StaffRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    @Mock
    private StaffRepository staffRepository;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // 4 – быстро для тестов
    private StaffService service;

    @BeforeEach
    void setUp() {
        service = new StaffService(staffRepository, encoder);
    }

    private Staff staff(long id, String email, StaffRole role) {
        Staff staff = new Staff("Айгерим", email, encoder.encode("temp-pass-1"), role);
        ReflectionTestUtils.setField(staff, "id", id);
        return staff;
    }

    @Test
    void create_storesLowercaseEmail_hashedPassword_andAsksToChangeIt() {
        when(staffRepository.existsByEmail("aigerim@gmail.com")).thenReturn(false);
        when(staffRepository.save(any(Staff.class))).thenAnswer(inv -> inv.getArgument(0));

        StaffResponse created = service.create(
                new CreateStaffRequest(" Айгерим ", " Aigerim@Gmail.com ", StaffRole.MANAGER, "temp-pass-1"));

        assertThat(created.email()).isEqualTo("aigerim@gmail.com");
        assertThat(created.name()).isEqualTo("Айгерим");
        assertThat(created.mustChangePassword()).isTrue();
    }

    @Test
    void create_sameEmailTwice_isRejected() {
        when(staffRepository.existsByEmail("aigerim@gmail.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new CreateStaffRequest("Айгерим", "aigerim@gmail.com", StaffRole.MANAGER, "temp-pass-1")))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("уже есть");
    }

    @Test
    void changeOwnPassword_needsCorrectCurrentPassword() {
        Staff staff = staff(1, "aigerim@gmail.com", StaffRole.MANAGER);
        when(staffRepository.findByEmail("aigerim@gmail.com")).thenReturn(Optional.of(staff));

        assertThatThrownBy(() -> service.changeOwnPassword("aigerim@gmail.com", "wrong-pass", "my-new-pass"))
                .hasMessageContaining("неверно");

        service.changeOwnPassword("Aigerim@gmail.com", "temp-pass-1", "my-new-pass");
        assertThat(encoder.matches("my-new-pass", staff.getPasswordHash())).isTrue();
        assertThat(staff.isMustChangePassword()).isFalse();
    }

    @Test
    void resetPassword_setsTemporaryOne() {
        Staff staff = staff(1, "aigerim@gmail.com", StaffRole.MANAGER);
        staff.changePassword(encoder.encode("forgotten-pass"));
        when(staffRepository.findById(1L)).thenReturn(Optional.of(staff));

        StaffResponse response = service.resetPassword(1L, "new-temp-pass");

        assertThat(response.mustChangePassword()).isTrue();
        assertThat(encoder.matches("new-temp-pass", staff.getPasswordHash())).isTrue();
    }

    @Test
    void admin_cannotDisableOrDemoteHimself_butCanDisableOthers() {
        Staff me = staff(1, "admin@kettik.kg", StaffRole.ADMIN);
        Staff manager = staff(2, "aigerim@gmail.com", StaffRole.MANAGER);
        when(staffRepository.findById(1L)).thenReturn(Optional.of(me));
        when(staffRepository.findById(2L)).thenReturn(Optional.of(manager));

        assertThatThrownBy(() -> service.update(1L, new UpdateStaffRequest(null, null, false), "admin@kettik.kg"))
                .hasMessageContaining("самого себя");
        assertThatThrownBy(() -> service.update(1L, new UpdateStaffRequest(null, StaffRole.MANAGER, null), "admin@kettik.kg"))
                .hasMessageContaining("админа");

        assertThat(service.update(2L, new UpdateStaffRequest(null, null, false), "admin@kettik.kg").active()).isFalse();
    }
}
