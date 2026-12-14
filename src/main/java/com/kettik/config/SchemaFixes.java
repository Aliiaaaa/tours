package com.kettik.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate при создании таблицы записывает в PostgreSQL проверку «статус — один из списка».
 * Когда в программе появляются новые статусы (например, «Предоплата»), старая проверка их не пускает,
 * а ddl-auto=update её не обновляет. Поэтому при запуске убираем эти проверки — список статусов
 * и так проверяет Java (enum). Так не нужно пересоздавать базу.
 */
@Component
@Order(0) // раньше DataSeeder
public class SchemaFixes implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaFixes.class);

    private static final String[] CHECKS = {
            "alter table bookings drop constraint if exists bookings_status_check",
            "alter table bookings drop constraint if exists bookings_status_before_trip_cancel_check"
    };

    private final JdbcTemplate jdbc;

    public SchemaFixes(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String sql : CHECKS) {
            try {
                jdbc.execute(sql);
            } catch (Exception e) {
                // Другая база (не PostgreSQL) или нет прав — не критично
                log.debug("Не удалось выполнить «{}»: {}", sql, e.getMessage());
            }
        }
    }
}
