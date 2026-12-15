package com.kettik.security;

import com.kettik.entity.Staff;
import com.kettik.repository.StaffRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Проверки сотрудника при каждом запросе в кабинет:
 *  - отключённого сотрудника (уволился) выкидываем сразу, даже если он ещё не выходил из кабинета;
 *  - пока сотрудник не сменил временный пароль от админа, работать с заявками и турами нельзя.
 */
class StaffAccessFilter extends OncePerRequestFilter {

    interface ErrorWriter {
        void write(HttpServletResponse response, int status, String message) throws IOException;
    }

    private final ObjectProvider<StaffRepository> staffRepository;
    private final ErrorWriter errors;

    StaffAccessFilter(ObjectProvider<StaffRepository> staffRepository, ErrorWriter errors) {
        this.staffRepository = staffRepository;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.startsWith("/api/manager") || path.startsWith("/api/admin") || path.equals("/api/auth/me"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        StaffRepository repository = staffRepository.getIfAvailable();
        if (repository != null && auth instanceof UsernamePasswordAuthenticationToken && auth.isAuthenticated()) {
            Optional<Staff> staff = repository.findByEmail(Staff.normalizeEmail(auth.getName()));
            if (staff.isPresent() && !staff.get().isActive()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) session.invalidate();
                errors.write(response, 401, "Ваш доступ отключён – обратитесь к администратору");
                return;
            }
            if (staff.isPresent() && staff.get().isMustChangePassword() && !request.getRequestURI().equals("/api/auth/me")) {
                errors.write(response, 403, "Сначала придумайте свой пароль вместо временного");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
